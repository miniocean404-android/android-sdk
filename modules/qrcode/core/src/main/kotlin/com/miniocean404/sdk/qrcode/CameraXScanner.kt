package com.miniocean404.sdk.qrcode

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.os.SystemClock
import android.util.Size
import android.view.View
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalCameraInfo
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnAttach
import androidx.core.view.doOnLayout
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

public class CameraXScanner(
    context: Context,
) : ScanCamera {
    private val previewView =
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    override val view: View get() = previewView
    private val main = ContextCompat.getMainExecutor(context)
    private val worker = Executors.newSingleThreadExecutor()
    private var camera: Camera? = null
    private var release: (() -> Unit)? = null
    private var decoder: ScanDecoder? = null
    private var nextZoomMillis = 0L
    private lateinit var reportError: (Throwable) -> Unit

    @Volatile private var closed = false

    @Volatile private var done = false

    @Volatile override var recognitionEnabled: Boolean = true

    override fun start(
        owner: LifecycleOwner,
        front: Boolean,
        engine: ScanEngine,
        onImage: (ScanImage) -> Unit,
        onLight: (Boolean, Boolean, Boolean) -> Unit,
        onError: (Throwable) -> Unit,
    ) {
        check(!closed && !::reportError.isInitialized) { "扫码会话不能重复启动" }
        reportError = onError
        if (ContextCompat.checkSelfPermission(view.context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            fail(SecurityException("缺少相机权限，请授权后重试"))
            return
        }
        val future = ProcessCameraProvider.getInstance(view.context)
        view.doOnAttach {
            view.doOnLayout {
                future.addListener({
                    if (closed) return@addListener
                    try {
                        bind(future.get(), owner, front, engine, onImage, onLight)
                    } catch (error: Exception) {
                        fail(error)
                    }
                }, main)
            }
        }
    }

    private fun bind(
        provider: ProcessCameraProvider,
        owner: LifecycleOwner,
        front: Boolean,
        engine: ScanEngine,
        onImage: (ScanImage) -> Unit,
        onLight: (Boolean, Boolean, Boolean) -> Unit,
    ) {
        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val preview = provider.preview(selector)
        val analysis = imageAnalysis(view.display.rotation)
        val group =
            UseCaseGroup
                .Builder()
                .setViewPort(checkNotNull(previewView.viewPort))
                .addUseCase(preview)
                .addUseCase(analysis)
                .build()
        val active = provider.bindToLifecycle(owner, selector, group)
        camera = active
        val flash = !front && active.cameraInfo.hasFlashUnit()
        val torch = active.cameraInfo.torchState
        var dark = false
        val observer = Observer<Int> { onLight(dark, flash, it == TorchState.ON) }
        release = {
            torch.removeObserver(observer)
            analysis.clearAnalyzer()
            provider.unbind(preview, analysis)
        }
        torch.observe(owner, observer)
        analysis.setAnalyzer(worker) { image ->
            image.use {
                if (closed || done) return@use
                try {
                    if (!recognitionEnabled && !flash) return@use
                    val data = image.luminance()
                    if (flash) {
                        val light = data.meanLuminance()
                        main.execute {
                            val low = light < if (dark) 85 else 60
                            if (!closed && !done && low != dark) {
                                dark = low
                                onLight(low, true, torch.value == TorchState.ON)
                            }
                        }
                    }
                    if (recognitionEnabled) {
                        val scan = decoder ?: engine.create().also { decoder = it }
                        decode(scan, image, data, front, onImage)
                    }
                } catch (error: Exception) {
                    main.execute { fail(error) }
                }
            }
        }
    }

    private fun decode(
        scan: ScanDecoder,
        image: ImageProxy,
        data: ByteArray,
        front: Boolean,
        onImage: (ScanImage) -> Unit,
    ) {
        val rect = image.cropRect
        val codes = scan.decode(data, rect.width(), rect.height())
        if (codes.isNotEmpty()) {
            val result = image.snapshot(front, codes)
            main.execute {
                if (!closed && !done && recognitionEnabled) {
                    done = true
                    onImage(result)
                }
            }
        } else if (scan.suggestZoom) {
            main.execute { autoZoom() }
        }
    }

    @androidx.annotation.OptIn(ExperimentalCamera2Interop::class, ExperimentalCameraInfo::class)
    private fun ProcessCameraProvider.preview(selector: CameraSelector): Preview {
        val builder = Preview.Builder().setTargetRotation(view.display.rotation)
        val modes =
            Camera2CameraInfo
                .from(getCameraInfo(selector))
                .getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
        // CameraX 预览默认用连续拍照对焦，只有连续视频对焦的镜头需单独指定。
        if (modes != null && CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE !in modes &&
            CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO in modes
        ) {
            Camera2Interop.Extender(builder).setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO,
            )
        }
        return builder.build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
    }

    override fun snapshot(): Bitmap? = previewView.bitmap

    override fun torch(enabled: Boolean) {
        val active = camera ?: return
        if (active.cameraInfo.hasFlashUnit()) observe(active.cameraControl.enableTorch(enabled))
    }

    override fun zoom(factor: Float) {
        require(factor.isFinite() && factor > 0)
        nextZoomMillis = SystemClock.elapsedRealtime() + 3000
        changeZoom(factor, Float.MAX_VALUE)
    }

    private fun autoZoom() {
        val now = SystemClock.elapsedRealtime()
        if (now < nextZoomMillis || closed || done || !recognitionEnabled) return
        nextZoomMillis = now + 700
        changeZoom(1.35f, 3f)
    }

    private fun changeZoom(
        factor: Float,
        limit: Float,
    ) {
        val active = camera ?: return
        val state = active.cameraInfo.zoomState.value ?: return
        if (state.zoomRatio >= limit) return
        val target = (state.zoomRatio * factor).coerceIn(state.minZoomRatio, minOf(limit, state.maxZoomRatio))
        if (target != state.zoomRatio) observe(active.cameraControl.setZoomRatio(target))
    }

    private fun observe(future: ListenableFuture<Void>) {
        future.addListener({
            if (!closed && !future.isCancelled) {
                try {
                    future.get()
                } catch (error: ExecutionException) {
                    // 连续缩放时新请求取消上一次操作。
                    if (error.cause !is CameraControl.OperationCanceledException) fail(error)
                }
            }
        }, main)
    }

    private fun fail(error: Throwable) {
        if (closed || done) return
        done = true
        reportError(error)
    }

    override fun close() {
        if (closed) return
        closed = true
        release?.invoke()
        release = null
        camera = null
        worker.execute { decoder?.close() }
        worker.shutdown()
    }
}

private fun imageAnalysis(rotation: Int): ImageAnalysis {
    val resolution = ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
    return ImageAnalysis
        .Builder()
        .setTargetRotation(rotation)
        .setOutputImageRotationEnabled(true)
        .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(resolution).build())
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()
}

private fun ImageProxy.luminance(): ByteArray {
    val plane = planes.first()
    val rect = cropRect
    val data = ByteArray(rect.width() * rect.height())
    val buffer = plane.buffer.duplicate()
    for (y in 0 until rect.height()) {
        buffer.position((rect.top + y) * plane.rowStride + rect.left)
        buffer.get(data, y * rect.width(), rect.width())
    }
    return data
}

private fun ByteArray.meanLuminance(): Int {
    var total = 0
    var samples = 0
    for (i in indices step 101) {
        total += this[i].toInt() and 255
        samples++
    }
    return total / samples
}

private fun ImageProxy.snapshot(
    front: Boolean,
    codes: List<ScanCode>,
): ScanImage {
    val rect = cropRect
    val mirror = if (front) Matrix().apply { setScale(-1f, 1f) } else null
    val bitmap = Bitmap.createBitmap(toBitmap(), rect.left, rect.top, rect.width(), rect.height(), mirror, false)
    return ScanImage(bitmap, if (front) codes.map { it.copy(x = 1f - it.x) } else codes)
}
