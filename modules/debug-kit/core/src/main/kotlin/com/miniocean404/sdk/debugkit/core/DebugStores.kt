package com.miniocean404.sdk.debugkit.core

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import com.tencent.mmkv.MMKV
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.CRC32

public class DebugPreferenceStore(
    context: Context,
) {
    private val store = DebugMmkv(context, "preferences")

    public suspend fun read(key: String): String? = store.read(key)

    public suspend fun write(
        key: String,
        value: String,
    ) {
        store.update(key) { value }
    }

    public suspend fun update(
        key: String,
        transform: (String?) -> String,
    ): String = store.update(key, transform)
}

public class DebugConfigVersions(
    context: Context,
) {
    private val store = DebugMmkv(context, "versions")

    public suspend fun read(version: Long): String {
        require(version > 0) { "Invalid configuration version" }
        return store.read(version.toString()) ?: throw IOException("Configuration version $version is missing")
    }

    public suspend fun save(
        version: Long,
        value: String,
    ) {
        require(version > 0) { "Invalid configuration version" }
        store.update(version.toString()) { previous ->
            if (previous != null &&
                previous != value
            ) {
                throw IOException("Configuration version $version already exists with different data")
            }
            value
        }
    }
}

public class DebugHandoffStore(
    context: Context,
) {
    private val store = DebugMmkv(context, "handoff", multiProcess = true)

    public suspend fun read(): String? = store.read("operation")

    public suspend fun update(transform: (String?) -> String): String = store.update("operation", transform)

    public class BackupFailure internal constructor(
        cause: Exception,
    ) : IOException("交接记录已经核验，离线备份写入失败", cause)

    /** The offline backup is only consulted for explicit recovery, never to select the active environment. */
    public suspend fun checkpoint(): Unit =
        store.withDirectory { directory ->
            check(validMmkvFiles(directory, "handoff")) { "交接记录损坏，无法备份" }
            val applied = MMKV.nameSpace(directory.path).mmkvWithID("handoff", MMKV.MULTI_PROCESS_MODE)
            val record = checkNotNull(applied.decodeString("operation")) { "交接记录缺失，无法备份" }
            try {
                val backup = File(directory, "recovery")
                if (!backup.isDirectory && !backup.mkdirs()) throw IOException("Cannot create the handoff recovery directory")
                writeRecord(backup, record)
                check(readBackup(directory) == record) { "写入交接备份后校验失败" }
            } catch (e: IOException) {
                throw BackupFailure(e)
            } catch (e: SecurityException) {
                throw BackupFailure(e)
            } catch (e: IllegalStateException) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                throw BackupFailure(e)
            }
        }

    private fun writeRecord(
        directory: File,
        text: String,
    ) {
        val kv = MMKV.nameSpace(directory.path).mmkvWithID("handoff", MMKV.MULTI_PROCESS_MODE)
        check(kv.encode("operation", text)) { "无法保存交接记录，请检查存储空间" }
        kv.sync()
    }

    public suspend fun recoveryRecord(): String = store.withDirectory(::readBackup)

    private fun readBackup(directory: File): String {
        val backup = File(directory, "recovery")
        val namespace = MMKV.nameSpace(backup.path)
        check(validMmkvFiles(backup, "handoff")) { "没有可校验的交接备份" }
        val saved = namespace.mmkvWithID("handoff", MMKV.MULTI_PROCESS_MODE)
        return try {
            checkNotNull(saved.decodeString("operation")) { "交接备份不完整" }
        } finally {
            saved.close()
        }
    }

    public suspend fun restore(
        expected: String,
        isValid: (String) -> Boolean,
    ): Unit =
        store.withDirectory { directory ->
            val namespace = MMKV.nameSpace(directory.path)
            if (validMmkvFiles(directory, "handoff")) {
                val previous = namespace.mmkvWithID("handoff", MMKV.MULTI_PROCESS_MODE).decodeString("operation")
                check(previous == null || !isValid(previous)) { "交接记录已恢复，请重新打开应用" }
            }
            check(readBackup(directory) == expected) { "交接备份已变化，请重新确认" }
            if (!validMmkvFiles(directory, "handoff") && File(directory, "handoff").exists()) {
                check(namespace.removeStorage("handoff")) { "无法替换损坏的交接记录" }
            }
            writeRecord(directory, expected)
            check(namespace.mmkvWithID("handoff", MMKV.MULTI_PROCESS_MODE).decodeString("operation") == expected) {
                "恢复后的交接记录与备份不符"
            }
        }
}

private class DebugMmkv(
    context: Context,
    private val id: String,
    private val multiProcess: Boolean = false,
) {
    private val application = context.applicationContext ?: context

    suspend fun read(key: String): String? = access(key) { it.readString(key) }

    suspend fun update(
        key: String,
        transform: (String?) -> String,
    ): String =
        access(key) { kv ->
            val previous = kv.readString(key)
            val value = transform(previous)
            if (previous != value) {
                if (!kv.encode(key, value)) throw IOException("MMKV could not write $id")
                kv.sync()
                if (kv.readString(key) != value) throw IOException("MMKV read-back failed for $id")
            }
            value
        }

    private suspend fun <T> access(
        key: String,
        block: (MMKV) -> T,
    ): T {
        require(key.isNotBlank()) { "Missing debug setting key" }
        return withDirectory { dir -> accessInstance(dir, block) }
    }

    suspend fun <T> withDirectory(block: (File) -> T): T =
        withContext(Dispatchers.IO) {
            if (!multiProcess) requireMainProcess()
            synchronized(processLock) {
                val dir = File(application.noBackupFilesDir, "debug-kit")
                if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw IOException("Cannot create private DebugKit storage")
                // Serialize validation and opening too: MMKV may discard corrupt content when the instance opens.
                if (multiProcess) {
                    RandomAccessFile(File(dir, "handoff.lock"), "rw").use { file ->
                        file.channel.lock().use { block(dir) }
                    }
                } else {
                    block(dir)
                }
            }
        }

    private fun <T> accessInstance(
        dir: File,
        block: (MMKV) -> T,
    ): T {
        val namespace = MMKV.nameSpace(dir.absolutePath)
        val data = File(dir, id)
        val crc = File(dir, "$id.crc")
        if (multiProcess && !data.exists() && File(dir, "recovery/handoff").exists()) {
            throw IOException("Missing handoff, explicit recovery is required")
        }
        if ((data.exists() || crc.exists()) && !validMmkvFiles(dir, id)) {
            throw IOException("MMKV integrity check failed for $id; recovery is required")
        }
        val mode = if (multiProcess) MMKV.MULTI_PROCESS_MODE else MMKV.SINGLE_PROCESS_MODE
        val kv = namespace.mmkvWithID(id, mode)
        return block(kv)
    }

    private fun MMKV.readString(key: String): String? {
        if (!containsKey(key)) return null
        return decodeString(key) ?: throw IOException("Unreadable MMKV entry in $id")
    }

    private fun requireMainProcess() {
        val name =
            if (Build.VERSION.SDK_INT >= 28) {
                Application.getProcessName()
            } else {
                val manager = application.getSystemService(ActivityManager::class.java)
                manager?.runningAppProcesses?.firstOrNull { it.pid == Process.myPid() }?.processName
            }
        check(name != null && name == application.applicationInfo.processName) { "Only the business main process may access $id" }
    }

    private companion object {
        val processLock = Any()
    }
}

// MMKV 2.4.2's static isFileValid reads the legacy size in the data header even for v3+ metadata.
private fun validMmkvFiles(
    directory: File,
    id: String,
): Boolean {
    val data = File(directory, id)
    val crc = File(directory, "$id.crc")
    if (!data.isFile || !crc.isFile || data.length() < 4 || crc.length() < 112) return false
    RandomAccessFile(crc, "r").use { meta ->
        val expected = meta.readUInt32LE()
        val version = meta.readUInt32LE()
        if (version > 6) return false
        RandomAccessFile(data, "r").use { input ->
            val legacySize = input.readUInt32LE()
            // MMKVMetaInfo::m_actualSize follows three uint32 fields and the 16-byte IV.
            meta.seek(28)
            var remaining = if (version >= 3) meta.readUInt32LE() else legacySize
            if (remaining > input.length() - 4) return false
            val checksum = CRC32()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (remaining > 0) {
                val count = minOf(remaining, buffer.size.toLong()).toInt()
                input.readFully(buffer, 0, count)
                checksum.update(buffer, 0, count)
                remaining -= count
            }
            return checksum.value == expected
        }
    }
}

private fun RandomAccessFile.readUInt32LE(): Long = Integer.reverseBytes(readInt()).toLong() and 0xffff_ffffL
