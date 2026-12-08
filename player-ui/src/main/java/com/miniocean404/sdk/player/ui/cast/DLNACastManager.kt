package com.miniocean404.sdk.player.ui.cast

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.miniocean404.sdk.player.PlayerEnv
import com.miniocean404.sdk.player.PlayerLog
import com.miniocean404.sdk.player.PlayerText
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import com.miniocean404.sdk.player.ui.model.CastDevice
import com.miniocean404.sdk.player.ui.model.CastVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.fourthline.cling.android.AndroidUpnpService
import org.fourthline.cling.controlpoint.ActionCallback
import org.fourthline.cling.controlpoint.ControlPoint
import org.fourthline.cling.model.action.ActionInvocation
import org.fourthline.cling.model.message.UpnpResponse
import org.fourthline.cling.model.message.header.STAllHeader
import org.fourthline.cling.model.meta.RemoteDevice
import org.fourthline.cling.model.meta.RemoteService
import org.fourthline.cling.model.types.UDADeviceType
import org.fourthline.cling.model.types.UDAServiceType
import org.fourthline.cling.registry.DefaultRegistryListener
import org.fourthline.cling.registry.Registry
import org.fourthline.cling.support.avtransport.callback.Play
import org.fourthline.cling.support.avtransport.callback.Seek
import org.fourthline.cling.support.avtransport.callback.SetAVTransportURI
import org.fourthline.cling.support.model.SeekMode
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.util.ArrayList
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

public class DLNACastManager private constructor() :
    DefaultRegistryListener(),
    ServiceConnection {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val deviceMap = ConcurrentHashMap<String, CastDevice>()

    private val _devices = MutableStateFlow<List<CastDevice>>(emptyList())

    public val devices: StateFlow<List<CastDevice>> = _devices.asStateFlow()

    private var upnpService: AndroidUpnpService? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var bound = false
    private var discoveryClients = 0
    internal val playback = CastPlayback()
    private val commandScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mediaSessions = CastMediaSessions()
    private var receiverSession: Job? = null

    internal fun init(context: Context) {
        check(hasCastLocalNetworkPermission(context)) { "发现投屏设备前需要局域网权限" }
        discoveryClients++
        if (bound) {
            search()
            return
        }
        val appContext = context.applicationContext
        acquireMulticastLock(appContext)
        bound = appContext.bindService(Intent(context, DLNACastService::class.java), this, Context.BIND_AUTO_CREATE)
        if (!bound) releaseMulticastLock()
    }

    internal fun release(context: Context) {
        check(discoveryClients > 0) { "投屏发现会话已关闭" }
        if (--discoveryClients > 0) return
        try {
            upnpService?.registry?.removeListener(this)
            if (bound) context.applicationContext.unbindService(this)
        } catch (ignored: Exception) {
            PlayerLog.d("DLNACastManager", "unbind service failed")
        }
        upnpService = null
        bound = false
        deviceMap.clear()
        publishDevices()
        releaseMulticastLock()
    }

    private fun acquireMulticastLock(context: Context) {
        try {
            if (multicastLock?.isHeld == true) return
            val wifiManager = context.getSystemService(Context.WIFI_SERVICE) as WifiManager?
            if (wifiManager == null) return
            val lock = wifiManager.createMulticastLock("tvbox_dlna_cast")
            multicastLock = lock
            lock.setReferenceCounted(false)
            lock.acquire()
        } catch (ignored: Exception) {
            PlayerLog.d("DLNACastManager", "acquire multicast lock failed")
        }
    }

    private fun releaseMulticastLock() {
        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        } catch (ignored: Exception) {
            PlayerLog.d("DLNACastManager", "release multicast lock failed")
        }
        multicastLock = null
    }

    internal fun search() {
        val service = upnpService ?: return
        service.controlPoint.search(STAllHeader())
        loadRegisteredDevices()
    }

    private fun getDevices(): List<CastDevice> {
        val list = ArrayList(deviceMap.values)
        list.sortWith(compareBy(nullsLast<String>()) { it.name })
        return list
    }

    override fun onServiceConnected(
        name: ComponentName?,
        service: IBinder?,
    ) {
        if (!bound) return
        val upnp = service as AndroidUpnpService
        upnpService = upnp
        upnp.registry.addListener(this)
        search()
    }

    override fun onServiceDisconnected(name: ComponentName?) {
        upnpService = null
        deviceMap.clear()
        publishDevices()
    }

    override fun remoteDeviceAdded(
        registry: Registry?,
        device: RemoteDevice?,
    ) {
        val d = device ?: return
        mainHandler.post {
            if (registry === upnpService?.registry && d.type.implementsVersion(RENDERER_TYPE)) addDevice(CastDevice.dlna(d))
        }
    }

    override fun remoteDeviceRemoved(
        registry: Registry?,
        device: RemoteDevice?,
    ) {
        val d = device ?: return
        mainHandler.post {
            if (registry === upnpService?.registry && d.type.implementsVersion(RENDERER_TYPE)) removeDevice(CastDevice.dlna(d))
        }
    }

    private fun loadRegisteredDevices() {
        val service = upnpService ?: return
        for (device in service.registry.getDevices(RENDERER_TYPE)) {
            if (device is RemoteDevice) addDevice(CastDevice.dlna(device))
        }
    }

    private fun addDevice(device: CastDevice) {
        val id = device.id ?: return
        deviceMap[id] = device
        publishDevices()
    }

    private fun removeDevice(device: CastDevice) {
        val id = device.id ?: return
        deviceMap.remove(id)
        publishDevices()
    }

    private fun publishDevices() {
        _devices.value = getDevices()
    }

    internal fun cast(
        device: CastDevice,
        video: CastVideo,
        callback: CastCallback?,
    ) {
        val context = PlayerEnv.appContext
        if (context == null) {
            postFail(callback, str(R.string.sdk_player_ui_cast_device_offline))
            return
        }
        startVideo(context, device, video, PlayerAppEnvHolder.impl?.castMediaPublisher) { error ->
            callback?.onResult(error == null, error)
        }
    }

    private fun findAVTransport(device: CastDevice?): RemoteService? {
        val service = upnpService ?: return null
        if (device == null) return null
        for (item in service.registry.getDevices(RENDERER_TYPE)) {
            if (item !is RemoteDevice) continue
            if (item.identity.udn.identifierString == device.id) {
                return item.findService(AVT_TYPE)
            }
        }
        return null
    }

    internal fun startVideo(
        context: Context,
        device: CastDevice,
        video: CastVideo,
        publisher: CastMediaPublisher?,
        onResult: (String?) -> Unit,
    ) {
        val appContext = context.applicationContext
        val control = upnpService?.controlPoint
        val service = findAVTransport(device)
        if (!hasCastLocalNetworkPermission(appContext)) {
            onResult(str(R.string.sdk_player_ui_cast_page_allow))
            return
        }
        if (control == null || service == null) {
            onResult(str(R.string.sdk_player_ui_cast_device_offline))
            return
        }

        receiverSession?.cancel()
        playback.start(device, video.name.orEmpty()) { done ->
            // 远端会话有独立发现引用，用户离开投屏页后仍能查询接收端状态。
            discoveryClients++
            lateinit var session: Job
            session =
                commandScope.launch(start = CoroutineStart.LAZY) {
                    var startReplied = false
                    try {
                        val address = service.device.identity.discoveredOnLocalAddress
                        mediaSessions.withVideo(video, address, publisher) { prepared, localUri ->
                            coroutineScope {
                                val monitor = launch { watchConnection(appContext, address, localUri) }
                                try {
                                    val error = startTransport(control, service, prepared)
                                    if (error != null) throw IOException(error)
                                    done(null)
                                    startReplied = true
                                    onResult(null)
                                    playback.watchReceiver { transportStatus(device) }
                                } finally {
                                    monitor.cancel()
                                }
                            }
                        }
                    } catch (error: IOException) {
                        if (receiverSession === session) {
                            val message = error.localizedMessage ?: str(R.string.sdk_player_ui_toast_cast_failed)
                            playback.end(message)
                            if (!startReplied) onResult(message)
                        }
                    } catch (error: SecurityException) {
                        if (receiverSession === session) {
                            val message = str(R.string.sdk_player_ui_cast_page_access_lost)
                            playback.end(message)
                            if (!startReplied) onResult(message)
                        }
                    } finally {
                        if (receiverSession === session) {
                            receiverSession = null
                            val state = playback.state.value
                            if (state.pending || state.active != null) playback.end(null)
                        }
                        release(appContext)
                    }
                }
            receiverSession = session
            session.start()
        }
    }

    private suspend fun watchConnection(
        context: Context,
        address: InetAddress?,
        localUri: Uri?,
    ) {
        val route = withContext(Dispatchers.IO) { CastNetworkRoute.capture(context, address) }
        while (true) {
            if (!hasCastLocalNetworkPermission(context)) throw SecurityException("局域网读取许可已失效")
            withContext(Dispatchers.IO) {
                if (!route.isPresent()) throw IOException(str(R.string.sdk_player_ui_cast_page_network_changed))
                if (localUri?.scheme == "content") {
                    // 接收端可能仍有缓冲。即使它暂时没有发送 GET，也要回收已撤销的 URI。
                    val descriptor = context.contentResolver.openAssetFileDescriptor(localUri, "r")
                    if (descriptor == null) throw IOException(str(R.string.sdk_player_ui_cast_page_access_lost))
                    descriptor.close()
                }
            }
            delay(1_000)
        }
    }

    private suspend fun startTransport(
        control: ControlPoint,
        service: RemoteService,
        video: CastVideo,
    ): String? {
        // 成功时返回空串给超时包装，再转换为 CastPlayback 使用的 null。
        val reply =
            withTimeoutOrNull(15_000) {
                suspendCancellableCoroutine<String> { result ->
                    val request =
                        control.execute(
                            uriAction(control, service, video, { result.isActive }, object : CastCallback {
                                override fun onResult(
                                    success: Boolean,
                                    msg: String?,
                                ) {
                                    result.resume(if (success) "" else msg ?: str(R.string.sdk_player_ui_toast_cast_failed))
                                }
                            }),
                        )
                    result.invokeOnCancellation { request.cancel(true) }
                }
            }
        return if (reply == null) str(R.string.sdk_player_ui_cast_page_receiver_timeout) else reply.ifEmpty { null }
    }

    private suspend fun transportStatus(device: CastDevice): Result<String> {
        val control = upnpService?.controlPoint
        val service = findAVTransport(device)
        if (control == null || service == null) return Result.failure(IOException(str(R.string.sdk_player_ui_cast_device_offline)))
        val action =
            service.getAction("GetTransportInfo")
                ?: return Result.failure(IllegalStateException("设备不支持 GetTransportInfo"))
        val invocation = ActionInvocation(action)
        invocation.setInput("InstanceID", 0)
        return withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine<Result<String>> { reply ->
                val request =
                    control.execute(
                        object : ActionCallback(invocation) {
                            override fun success(invocation: ActionInvocation<*>) {
                                val value = invocation.getOutput("CurrentTransportState")?.value?.toString()
                                reply.resume(
                                    if (value != null) {
                                        Result.success(value)
                                    } else {
                                        Result.failure(IllegalStateException("GetTransportInfo 缺少 CurrentTransportState"))
                                    },
                                )
                            }

                            override fun failure(
                                invocation: ActionInvocation<*>?,
                                operation: UpnpResponse?,
                                defaultMsg: String?,
                            ) {
                                val message = "GetTransportInfo 失败：${formatResponse(operation, defaultMsg)}"
                                // 有 HTTP/SOAP 回执说明接收端仍在线，可能只是旧设备拒绝查询。
                                reply.resume(
                                    Result.failure(
                                        if (operation ==
                                            null
                                        ) {
                                            IOException(message)
                                        } else {
                                            IllegalStateException(message)
                                        },
                                    ),
                                )
                            }
                        },
                    )
                reply.invokeOnCancellation { request.cancel(true) }
            }
        } ?: Result.failure(IOException("GetTransportInfo 等待接收端响应超时"))
    }

    internal fun controlVideo(command: CastCommand) {
        val session = receiverSession ?: return
        val device = playback.state.value.active?.device ?: return
        playback.control(command) { done ->
            val control = upnpService?.controlPoint
            val service = findAVTransport(device)
            val action = service?.getAction(command.action)
            if (control == null || action == null) {
                done("设备离线或不支持 ${command.action}")
                return@control
            }
            val invocation = ActionInvocation(action)
            invocation.setInput("InstanceID", 0)
            if (command == CastCommand.Resume) invocation.setInput("Speed", "1")
            commandScope.launch {
                val error =
                    withTimeoutOrNull(5_000) {
                        suspendCancellableCoroutine<String> { reply ->
                            val request =
                                control.execute(
                                    object : ActionCallback(invocation) {
                                        override fun success(invocation: ActionInvocation<*>?) = reply.resume("")

                                        override fun failure(
                                            invocation: ActionInvocation<*>?,
                                            operation: UpnpResponse?,
                                            defaultMsg: String?,
                                        ) {
                                            reply.resume("${command.action} 失败：${formatResponse(operation, defaultMsg)}")
                                        }
                                    },
                                )
                            reply.invokeOnCancellation { request.cancel(true) }
                        }
                    } ?: str(R.string.sdk_player_ui_cast_page_receiver_timeout)
                if (receiverSession === session) {
                    done(error.ifEmpty { null })
                    if (error.isEmpty() && command == CastCommand.Stop) session.cancel()
                }
            }
        }
    }

    internal fun disconnectAfterFailure() {
        val state = playback.state.value
        if (state.pending || state.error == null) return
        receiverSession?.cancel()
        playback.forgetDevice()
    }

    private fun uriAction(
        control: ControlPoint,
        service: RemoteService,
        video: CastVideo,
        isCurrent: () -> Boolean,
        callback: CastCallback?,
    ): SetAVTransportURI {
        val metaData = buildMetaData(video)
        return object : SetAVTransportURI(service, video.url, metaData) {
            override fun success(invocation: ActionInvocation<*>?) {
                mainHandler.post {
                    if (isCurrent()) control.execute(playAction(control, service, video, isCurrent, callback))
                }
            }

            override fun failure(
                invocation: ActionInvocation<*>?,
                operation: UpnpResponse?,
                defaultMsg: String?,
            ) {
                PlayerLog.e("dlna-cast SetAVTransportURI failure: " + formatResponse(operation, defaultMsg))
                postFail(callback, defaultMsg)
            }
        }
    }

    private fun playAction(
        control: ControlPoint,
        service: RemoteService,
        video: CastVideo,
        isCurrent: () -> Boolean,
        callback: CastCallback?,
    ): Play =
        object : Play(service) {
            override fun success(invocation: ActionInvocation<*>?) {
                mainHandler.post {
                    if (!isCurrent()) return@post
                    if (video.position > 0) control.execute(seekAction(service, video.position))
                    callback?.onResult(true, null)
                }
            }

            override fun failure(
                invocation: ActionInvocation<*>?,
                operation: UpnpResponse?,
                defaultMsg: String?,
            ) {
                PlayerLog.e("dlna-cast Play failure: " + formatResponse(operation, defaultMsg))
                postFail(callback, defaultMsg)
            }
        }

    private fun seekAction(
        service: RemoteService,
        position: Long,
    ): Seek =
        object : Seek(service, SeekMode.REL_TIME, formatMs(position)) {
            override fun success(invocation: ActionInvocation<*>?) {
            }

            override fun failure(
                invocation: ActionInvocation<*>?,
                operation: UpnpResponse?,
                defaultMsg: String?,
            ) {
                PlayerLog.i("dlna-cast Seek ignored: " + formatResponse(operation, defaultMsg))
            }
        }

    private fun buildMetaData(video: CastVideo): String {
        try {
            val sb = StringBuilder()
            sb.append("<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" ")
            sb.append("xmlns:dc=\"http://purl.org/dc/elements/1.1/\" ")
            sb.append("xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">")
            sb.append("<item id=\"0\" parentID=\"-1\" restricted=\"0\">")
            sb.append("<dc:title>").append(escapeXml(video.name)).append("</dc:title>")
            sb.append("<dc:creator></dc:creator>")
            sb.append("<upnp:class>object.item.videoItem</upnp:class>")
            val headers = video.headers
            if (headers.isNotEmpty()) {
                sb.append("<dc:description>").append(escapeXml(JSONObject(headers).toString())).append("</dc:description>")
            }
            sb.append("<res protocolInfo=\"http-get:*:video/*:*\">").append(escapeXml(video.url)).append("</res>")
            sb.append("</item>")
            sb.append("</DIDL-Lite>")
            return sb.toString()
        } catch (e: Exception) {
            PlayerLog.e("dlna-cast metadata failure: " + e.message)
            return ""
        }
    }

    private fun escapeXml(value: String?): String {
        if (value == null) return ""
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("'", "&apos;")
            .replace("\"", "&quot;")
    }

    private fun formatMs(ms: Long): String {
        if (ms <= 0) return "00:00:00"
        val s = ms / 1000
        return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }

    private fun formatResponse(
        operation: UpnpResponse?,
        defaultMsg: String?,
    ): String {
        if (operation == null) return defaultMsg ?: ""
        return operation.statusCode.toString() + " " + operation.statusMessage + " " + (defaultMsg ?: "")
    }

    private fun postFail(
        callback: CastCallback?,
        msg: String?,
    ) {
        mainHandler.post {
            callback?.onResult(false, msg ?: str(R.string.sdk_player_ui_toast_cast_failed))
        }
    }

    internal interface CastCallback {
        fun onResult(
            success: Boolean,
            msg: String?,
        )
    }

    public companion object {
        private fun str(
            resId: Int,
            vararg args: Any?,
        ): String {
            val app = PlayerEnv.appContext
            return if (app == null) "" else PlayerText.get(app, resId, *args)
        }

        private val RENDERER_TYPE = UDADeviceType("MediaRenderer", 1)
        private val AVT_TYPE = UDAServiceType("AVTransport", 1)
        private val INSTANCE = DLNACastManager()

        @JvmStatic
        public fun get(): DLNACastManager = INSTANCE
    }
}
