package com.miniocean404.sdk.qrcode

import android.graphics.Bitmap
import android.view.View
import androidx.lifecycle.LifecycleOwner
import java.io.Closeable

/**
 * 一次取景会话。主线程启动、控制和释放，回调也在主线程。
 * 采集实现负责把取景帧交给 [ScanEngine.create] 返回的解码器，释放时关闭解码器。
 */
public interface ScanCamera : Closeable {
    public val view: View

    /** 暂停识别时仍保留取景、测光和手电筒。 */
    public var recognitionEnabled: Boolean

    public fun start(
        owner: LifecycleOwner,
        front: Boolean,
        engine: ScanEngine,
        onImage: (ScanImage) -> Unit,
        onLight: (dark: Boolean, available: Boolean, on: Boolean) -> Unit,
        onError: (Throwable) -> Unit,
    )

    public fun zoom(factor: Float)

    public fun torch(enabled: Boolean)

    /** 取景画面尚不可用或采集实现不支持快照时返回 null。 */
    public fun snapshot(): Bitmap? = null
}
