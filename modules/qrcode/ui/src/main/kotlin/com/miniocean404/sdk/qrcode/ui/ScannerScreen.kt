package com.miniocean404.sdk.qrcode.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.miniocean404.sdk.qrcode.CameraXScanner
import com.miniocean404.sdk.qrcode.ScanCamera
import com.miniocean404.sdk.qrcode.ScanCode
import com.miniocean404.sdk.qrcode.ScanEngine
import com.miniocean404.sdk.qrcode.ScanImage
import com.miniocean404.sdk.qrcode.scan
import com.miniocean404.sdk.qrcode.scanEngines
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import android.provider.Settings as AndroidSettings

public data class ScanSource(
    public val id: String,
    public val title: String,
    public val create: (Context) -> ScanCamera,
)

@Composable
public fun ScannerScreen(
    onBack: () -> Unit,
    onGallery: () -> Unit,
    onGenerate: () -> Unit,
    modifier: Modifier = Modifier,
    galleryImage: Bitmap? = null,
    onImageConsumed: () -> Unit = {},
    thumbnail: Uri? = null,
    engines: List<ScanEngine> = scanEngines,
    cameraFactory: (Context) -> ScanCamera = ::CameraXScanner,
    vibrate: Boolean = true,
    beep: Boolean = true,
    paused: Boolean = false,
    sources: List<ScanSource> = listOf(ScanSource("camerax", "CameraX", cameraFactory)),
    onAction: ((ScanCode, ScanAction) -> Unit)? = null,
) {
    require(engines.isNotEmpty() && sources.isNotEmpty())
    val context = LocalContext.current
    var history by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf<ScanImage?>(null) }
    var failed by remember { mutableStateOf(false) }
    val settings =
        remember(context, failed) {
            ScannerPreferences.preferences(context).catch { cause ->
                if (cause !is IOException) throw cause
                failed = true
            }
        }.collectAsState(null).value
    BackHandler(onBack = onBack)
    Box(modifier.fillMaxSize().background(Color.Black).testTag("qrcode_scan")) {
        val frozen = image
        when {
            galleryImage != null -> {
                ScannerImageScreen(galleryImage, onImageConsumed, engines = engines, onAction = onAction)
            }

            failed -> {
                TextButton({ failed = false }, Modifier.align(Alignment.Center)) {
                    Text("无法读取扫码设置，点此重试", color = Color.White)
                }
            }

            settings == null -> {
                Unit
            }

            frozen != null -> {
                ScanResults(frozen, { image = null }, vibrate, beep, onAction)
            }

            else -> {
                val engine = engines.firstOrNull { it.id == settings.engineId } ?: engines.first()
                val source = sources.firstOrNull { it.id == settings.sourceId } ?: sources.first()
                if (history) {
                    ScannerHistory(settings, engines, engine, sources, source, { history = false }, onAction)
                } else {
                    LiveScanner(source, engine, thumbnail, paused, onBack, { history = true }, onGenerate, onGallery) { image = it }
                }
            }
        }
    }
}

@Composable
private fun LiveScanner(
    source: ScanSource,
    engine: ScanEngine,
    thumbnail: Uri?,
    paused: Boolean,
    onBack: () -> Unit,
    onHistory: () -> Unit,
    onGenerate: () -> Unit,
    onGallery: () -> Unit,
    onImage: (ScanImage) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val owner = LocalLifecycleOwner.current
    var front by remember { mutableStateOf(false) }
    val flip = remember { Animatable(0f) }
    var error by remember(source, engine) { mutableStateOf<String?>(null) }
    var granted by remember { mutableStateOf(context.hasCameraAccess()) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) {
        if (!granted) permission.launch(Manifest.permission.CAMERA)
    }
    LifecycleResumeEffect(context) {
        granted = context.hasCameraAccess()
        onPauseOrDispose {}
    }
    var still by remember { mutableStateOf<Bitmap?>(null) }
    val camera =
        if (granted && !paused && error == null) {
            remember(owner, front, engine, source) { source.create(context) }
        } else {
            null
        }
    var ask by rememberSaveable { mutableStateOf(false) }
    LocalActivity.current?.window?.let { window ->
        DisposableEffect(window) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            val status = controller.isAppearanceLightStatusBars
            val navigation = controller.isAppearanceLightNavigationBars
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            onDispose {
                controller.isAppearanceLightStatusBars = status
                controller.isAppearanceLightNavigationBars = navigation
            }
        }
    }
    Box(Modifier.fillMaxSize().navigationBarsPadding()) {
        key(camera) {
            var torch by remember { mutableStateOf(false) }
            var available by remember { mutableStateOf(false) }
            var showTorch by remember { mutableStateOf(false) }
            if (camera != null) {
                AndroidView(
                    factory = { camera.view },
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(bottom = modeHeight)
                            .graphicsLayer {
                                rotationY = if (flip.value <= 90f) flip.value else flip.value - 180f
                                cameraDistance = density * 16f
                            },
                )
                DisposableEffect(camera) {
                    still = null
                    camera.recognitionEnabled = !ask
                    camera.start(
                        owner,
                        front,
                        engine,
                        onImage,
                        { low, hasFlash, on ->
                            available = !front && hasFlash
                            showTorch = !front && available && (low || on)
                            torch = on
                        },
                        { error = it.localizedMessage ?: it.javaClass.simpleName },
                    )
                    onDispose { camera.close() }
                }
            } else if (paused) {
                still?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().padding(bottom = modeHeight)) }
            } else {
                TextButton(
                    modifier = Modifier.align(Alignment.Center).testTag("qrcode_scan_retry"),
                    onClick = {
                        error = null
                        if (!granted) {
                            context.startActivity(
                                Intent(
                                    AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        }
                    },
                ) {
                    Text(error?.let { "扫码失败：$it，点此重试" } ?: "前往设置允许相机权限", color = Color.White)
                }
            }
            ScannerOverlay(
                active = camera != null,
                ask = ask,
                onZoom = { camera?.zoom(it) },
                changeMode = {
                    camera?.recognitionEnabled = !it
                    ask = it
                },
                thumbnail = thumbnail,
                onBack = onBack,
                onHistory = onHistory,
                onFlip = {
                    if (granted && !flip.isRunning) {
                        scope.launch {
                            flip.snapTo(0f)
                            flip.animateTo(90f, tween(140))
                            front = !front
                            error = null
                            flip.animateTo(180f, tween(160))
                        }
                    }
                },
                onGenerate = onGenerate,
                onGallery = {
                    still = camera?.snapshot()
                    onGallery()
                },
                showTorch = showTorch,
                torchAvailable = available,
                torch = torch,
                onTorch = { camera?.torch(!torch) },
                rotation = { flip.value },
            )
        }
    }
}

private fun Context.hasCameraAccess(): Boolean = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
public fun ScannerImageScreen(
    bitmap: Bitmap,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    engines: List<ScanEngine> = scanEngines,
    onAction: ((ScanCode, ScanAction) -> Unit)? = null,
) {
    val context = LocalContext.current
    var image by remember(bitmap, engines) { mutableStateOf<ScanImage?>(null) }
    var error by remember(bitmap, engines) { mutableStateOf<String?>(null) }
    LaunchedEffect(bitmap, engines) {
        try {
            image = withContext(Dispatchers.Default) { selectedScanEngine(context, engines).scan(bitmap) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.localizedMessage ?: e.javaClass.simpleName
        }
    }
    BackHandler(onBack = onBack)
    Box(modifier.fillMaxSize().background(Color.Black).testTag("qrcode_gallery_result"), contentAlignment = Alignment.Center) {
        val scanned = image
        if (scanned == null) {
            TextButton(onClick = onBack) {
                Text(error?.let { "识别失败：$it，点击返回" } ?: "识别中…", color = Color.White)
            }
        } else {
            ScanResults(scanned, onBack, vibrate = false, beep = false, onAction = onAction)
        }
    }
}
