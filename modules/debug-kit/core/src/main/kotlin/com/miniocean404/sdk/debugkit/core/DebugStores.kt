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
    ): T =
        withContext(Dispatchers.IO) {
            require(key.isNotBlank()) { "Missing debug setting key" }
            if (!multiProcess) requireMainProcess()
            synchronized(processLock) {
                val dir = File(application.noBackupFilesDir, "debug-kit")
                if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw IOException("Cannot create private DebugKit storage")
                // Serialize validation and opening too: MMKV may discard corrupt content when the instance opens.
                if (multiProcess) {
                    RandomAccessFile(File(dir, "handoff.lock"), "rw").use { file ->
                        file.channel.lock().use { accessInstance(dir, block) }
                    }
                } else {
                    accessInstance(dir, block)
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
        if (data.exists() != crc.exists() || (data.exists() && !namespace.isFileValid(id))) {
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
