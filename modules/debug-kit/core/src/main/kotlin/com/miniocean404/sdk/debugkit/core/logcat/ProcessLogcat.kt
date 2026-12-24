package com.miniocean404.sdk.debugkit.core.logcat

import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean

public data class LogSnapshot(
    public val lines: List<String>,
    public val status: String,
)

private val header = Regex("""^\s*\S+\s+\S+\s+(\d+)\s+\d+\s+([VDIWEFA])\s+([^:]+):""")

internal class LogWindow(
    private val serials: Set<String>,
    private val pid: Int,
) {
    private val lines = ArrayDeque<String>()
    private var chars = 0
    private var truncated = false

    fun add(
        raw: String,
        level: String,
        tag: String,
        keyword: String,
    ) {
        val match = header.find(raw) ?: return
        if (match.groupValues[1] != pid.toString()) return
        if (level.isNotBlank() && match.groupValues[2] != level) return
        if (!match.groupValues[3].contains(tag, true) || !raw.contains(keyword, true)) return
        var safe = raw
        for (serial in serials) {
            if (serial.isNotEmpty()) safe = safe.replace(serial, "●")
        }
        lines.addLast(safe)
        chars += safe.length
        while (chars > 262144 || lines.size > 4096) {
            chars -= lines.removeFirst().length
            truncated = true
        }
    }

    fun snapshot(reason: String): LogSnapshot =
        LogSnapshot(
            lines.toList(),
            listOfNotNull(
                reason.takeIf { it.isNotEmpty() },
                "达到内存上限，结果不完整".takeIf { truncated },
                "没有可读取的匹配日志".takeIf { lines.isEmpty() && reason.isEmpty() },
            ).joinToString("；"),
        )
}

public suspend fun readProcessLogs(
    limit: Int?,
    timeoutSeconds: Int,
    level: String,
    tag: String,
    keyword: String,
    serials: Set<String>,
): LogSnapshot =
    withContext(Dispatchers.IO) {
        require((limit == null || limit > 0) && timeoutSeconds > 0)
        val pid = Process.myPid()
        val window = LogWindow(serials, pid)
        val args = mutableListOf("logcat", "-d", "--pid=$pid", "-v", "threadtime")
        limit?.let { args.addAll(listOf("-t", it.toString())) }
        try {
            val process = ProcessBuilder(args).redirectErrorStream(true).start()
            coroutineScope {
                val expired = AtomicBoolean(false)
                // A separate job can terminate logcat even while a pipe read is blocked.
                val watchdog =
                    launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                        try {
                            delay(timeoutSeconds * 1000L)
                            expired.set(true)
                        } finally {
                            withContext(NonCancellable + Dispatchers.IO) { process.destroy() }
                        }
                    }
                try {
                    process.inputStream.bufferedReader().useLines { stream ->
                        stream.forEach { window.add(it, level, tag, keyword) }
                    }
                    val exit = process.waitFor()
                    window.snapshot(
                        when {
                            expired.get() -> "读取超时，结果不完整"
                            exit != 0 -> "读取受限或 logcat 执行失败（$exit）"
                            else -> ""
                        },
                    )
                } catch (failure: IOException) {
                    if (expired.get()) window.snapshot("读取超时，结果不完整") else throw failure
                } finally {
                    watchdog.cancel()
                    process.destroy()
                    process.waitFor()
                }
            }
        } catch (failure: IOException) {
            window.snapshot("日志读取失败（${failure.javaClass.simpleName}）")
        } catch (failure: SecurityException) {
            window.snapshot("系统限制读取日志")
        }
    }
