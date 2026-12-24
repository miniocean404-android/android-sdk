package com.miniocean404.sdk.debugkit.environment

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.ResultReceiver
import android.view.Gravity
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.miniocean404.sdk.adaptive.HingeSafePane
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class RestartRelayActivity : ComponentActivity() {
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private var status by mutableStateOf("正在交接，请保持此页面在前台")
    private lateinit var operationId: String
    private var reply: ResultReceiver? = null
    private var job: Job? = null
    private val journal by lazy { RestartJournal(applicationContext) }
    private var ready = false
    private var backgrounded = false
    private var launched = false

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HingeSafePane(Modifier.fillMaxSize().safeDrawingPadding()) {
                AndroidView(
                    factory = { context ->
                        TextView(context).apply {
                            id = R.id.debugkit_restart_status
                            gravity = Gravity.CENTER
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    update = { it.text = status },
                )
            }
        }
        operationId = intent.getStringExtra(RestartRelay.ID).orEmpty()
        reply = intent.getParcelableExtra(RestartRelay.REPLY)
        if (savedInstanceState != null || operationId.isEmpty() || intent.getIntExtra(RestartRelay.TASK, -1) != taskId) {
            report("重启交接已中断，请手动打开应用")
            return
        }
        job =
            CoroutineScope(Dispatchers.Main.immediate).launch {
                try {
                    handoff()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (failure: Exception) {
                    report("重启交接失败：${failure.message ?: failure.javaClass.simpleName}。请手动打开应用")
                }
            }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        changes.trySend(Unit)
    }

    override fun onPause() {
        super.onPause()
        backgrounded = true
        changes.trySend(Unit)
    }

    override fun onDestroy() {
        if (!launched) {
            if (!ready) respond(RESULT_CANCELED, "中转页面已关闭")
            job?.cancel()
        }
        super.onDestroy()
    }

    @Suppress("UnspecifiedRegisterReceiverFlag")
    private suspend fun handoff() {
        val token = checkNotNull(intent.extras?.getBinder(RestartRelay.TOKEN)) { "缺少旧进程 Binder" }
        val context = applicationContext
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    if (intent.getStringExtra(RestartRelay.ID) == operationId) changes.trySend(Unit)
                }
            }
        val filter = IntentFilter(RestartRelay.action(context))
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        val death = IBinder.DeathRecipient { changes.trySend(Unit) }
        var linked = false
        try {
            check(
                withTimeoutOrNull(RestartRelay.TIMEOUT) {
                    while (!hasWindowFocus() && !backgrounded) changes.receive()
                    val prepared = phase() == RestartPhase.PREPARED
                    prepared && !backgrounded && hasWindowFocus()
                } == true,
            ) { "中转页未在前台就绪或准备记录已失效" }
            token.linkToDeath(death, 0)
            linked = true
            check(token.isBinderAlive) { "握手前旧进程已退出" }
            ready = true
            respond(RESULT_OK)
            val canLaunch =
                withTimeoutOrNull(RestartRelay.TIMEOUT) {
                    while (!backgrounded && token.isBinderAlive) {
                        val current = phase()
                        when (current) {
                            RestartPhase.PREPARED, RestartPhase.QUIESCING, RestartPhase.PENDING -> Unit
                            else -> return@withTimeoutOrNull false
                        }
                        if (token.isBinderAlive && !backgrounded) changes.receive()
                    }
                    !token.isBinderAlive && !backgrounded
                }
            if (canLaunch != true || phase() != RestartPhase.PENDING) {
                showCurrentState("未能从前台接续重启，请手动打开应用")
                return
            }
            val entry = RestartRelay.launcher(context)
            if (phase() != RestartPhase.PENDING || backgrounded || !hasWindowFocus() || isFinishing || isDestroyed) {
                showCurrentState("请手动打开应用以继续")
                return
            }
            startActivity(entry)
            launched = true
            val terminal =
                withTimeoutOrNull(RestartRelay.TIMEOUT) {
                    var current = phase()
                    while (current == RestartPhase.PENDING || current == RestartPhase.APPLYING) {
                        changes.receive()
                        current = phase()
                    }
                    true
                }
            showCurrentState(if (terminal == true) "交接状态已变更，请手动打开应用" else "未收到新进程确认，请手动打开应用")
        } finally {
            if (linked) token.unlinkToDeath(death, 0)
            context.unregisterReceiver(receiver)
        }
    }

    private suspend fun phase(): RestartPhase? =
        withContext(Dispatchers.IO) {
            journal.read()?.takeIf { it.operationId == operationId }?.phase
        }

    private suspend fun showCurrentState(message: String) {
        val current = phase()
        if (isDestroyed || isFinishing) return
        when (current) {
            RestartPhase.APPLIED, null -> finish()
            RestartPhase.FAILED -> report("重启失败，请手动打开应用查看恢复选项")
            else -> report(message)
        }
    }

    private fun report(message: String) {
        if (!ready && reply != null) {
            respond(RESULT_CANCELED, message)
            finish()
        } else if (!isDestroyed) {
            status = message
        }
    }

    private fun respond(
        result: Int,
        error: String? = null,
    ) {
        reply?.send(
            result,
            Bundle().apply {
                putString(RestartRelay.ID, operationId)
                putString(RestartRelay.ERROR, error)
            },
        )
        reply = null
    }
}
