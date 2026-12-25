package com.miniocean404.sdk.debugkit.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.adaptive.HingeSafePane
import com.miniocean404.sdk.debugkit.core.DebugPreferenceStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.IOException

internal object DebugUiPreferences : UiPreferenceAccess()

internal open class UiPreferenceAccess {
    private lateinit var store: DebugPreferenceStore

    private data class Failure(
        val message: String,
        val cause: Throwable,
        val retry: suspend () -> Unit,
        val reset: (suspend () -> Unit)? = null,
    )

    private val failures = mutableStateMapOf<String, Failure>()
    private val current get() = failures.minByOrNull { it.key }?.value
    val problem: String? get() = current?.let { "${it.message}（${it.cause.javaClass.simpleName}）" }
    val canReset: Boolean get() = current?.reset != null
    var recovering: Boolean by mutableStateOf(false)
        private set

    fun initialize(context: Context) {
        store = DebugPreferenceStore(context)
    }

    internal suspend fun <T> access(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            Result.failure(error)
        } catch (error: SecurityException) {
            Result.failure(error)
        } catch (error: IllegalStateException) {
            Result.failure(error)
        }

    suspend fun <T> load(
        key: String,
        default: String,
        decode: (String) -> T,
        apply: (T) -> Unit,
    ) {
        val retry: suspend () -> Unit = { load(key, default, decode, apply) }
        val raw =
            access { store.read("ui.$key") }.getOrElse { error ->
                failures[key] = Failure("无法读取调试偏好 $key，请检查存储后重试", error, retry)
                return
            }
        val value =
            try {
                decode(raw ?: default)
            } catch (error: IllegalArgumentException) {
                failures[key] =
                    Failure("调试偏好 $key 格式无效", error, retry) reset@{
                        access {
                            // A different writer may already have repaired this preference.
                            store.update("ui.$key") { latest -> if (latest == raw || latest == null) default else latest }
                        }.onFailure { writeError ->
                            failures[key] = Failure("无法恢复调试偏好 $key，请检查存储后重试", writeError, retry)
                            return@reset
                        }
                        retry()
                    }
                return
            }
        failures.remove(key)
        apply(value)
    }

    suspend fun write(
        key: String,
        value: String,
    ): Boolean {
        access { store.write("ui.$key", value) }.onFailure { error ->
            failures[key] = Failure("无法保存调试偏好 $key，请检查存储后重试", error, { write(key, value) })
            return false
        }
        failures.remove(key)
        return true
    }

    suspend fun recover(reset: Boolean) {
        if (recovering) return
        val failure = current ?: return
        val action = if (reset) failure.reset ?: return else failure.retry
        recovering = true
        try {
            action()
        } finally {
            recovering = false
        }
    }
}

@Composable
internal fun PreferenceRecovery() {
    val message = DebugUiPreferences.problem ?: return
    val scope = rememberCoroutineScope()
    var expanded by rememberSaveable { mutableStateOf(true) }
    if (!expanded) {
        Button({ expanded = true }, Modifier.safeDrawingPadding().testTag("debugkit.preferences.open")) { Text("调试偏好异常") }
        return
    }
    Surface(Modifier.fillMaxSize().testTag("debugkit.preferences.recovery")) {
        HingeSafePane(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Text(message)
                Button({ expanded = false }, Modifier.testTag("debugkit.preferences.close")) { Text("返回业务页面") }
                Button(
                    { scope.launch { DebugUiPreferences.recover(reset = false) } },
                    Modifier.testTag("debugkit.preferences.retry"),
                    enabled = !DebugUiPreferences.recovering,
                ) { Text("重试") }
                if (DebugUiPreferences.canReset) {
                    Button(
                        { scope.launch { DebugUiPreferences.recover(reset = true) } },
                        Modifier.testTag("debugkit.preferences.reset"),
                        enabled = !DebugUiPreferences.recovering,
                    ) { Text("将此项恢复为默认值") }
                }
            }
        }
    }
}
