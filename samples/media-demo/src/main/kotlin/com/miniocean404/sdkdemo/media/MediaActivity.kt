package com.miniocean404.sdkdemo.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.editor.ui.MediaEditor
import com.miniocean404.sdk.gallery.GalleryOptions
import com.miniocean404.sdk.gallery.ui.GalleryPicker
import com.miniocean404.sdk.qrcode.QrGenerationOptions
import com.miniocean404.sdk.qrcode.encodeQrPixels
import com.miniocean404.sdk.qrcode.ui.ScannerImageScreen
import com.miniocean404.sdk.qrcode.ui.ScannerScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

class MediaActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme { Surface(Modifier.semantics { testTagsAsResourceId = true }) { Demo() } } }
    }
}

@Composable
private fun Demo() {
    var scan by rememberSaveable { mutableStateOf(false) }
    var gallery by rememberSaveable { mutableStateOf(false) }
    var generate by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<Uri?>(null) }
    var summary by rememberSaveable { mutableStateOf("") }
    BackHandler(scan || generate || selected != null) {
        when {
            selected != null -> selected = null
            generate -> generate = false
            else -> scan = false
        }
    }
    val uri = selected
    when {
        uri != null -> {
            ScanPhoto(uri) { selected = null }
        }

        generate -> {
            DemoCode { generate = false }
        }

        scan -> {
            ScannerScreen(
                onBack = { scan = false },
                onGallery = { gallery = true },
                onGenerate = { generate = true },
                paused = gallery,
            )
        }

        else -> {
            Column(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Media SDK", style = MaterialTheme.typography.headlineLarge)
                Button({ scan = true }, Modifier.testTag("demo_scan")) { Text("扫一扫") }
                Button({ gallery = true }, Modifier.testTag("demo_gallery")) { Text("相册与编辑") }
                Text(summary)
            }
        }
    }
    if (gallery) {
        GalleryPicker(
            onDismiss = { gallery = false },
            onConfirm = { result ->
                gallery = false
                if (scan) {
                    val item = result.items.single()
                    selected = item.editedUri ?: item.media.uri
                } else {
                    summary = "已选 ${result.items.size} 项，已编辑 ${result.items.count { it.editedUri != null }} 项"
                }
            },
            options = if (scan) GalleryOptions(maxSelection = 1, allowVideos = false, confirmText = "识别") else GalleryOptions(),
            editor = { media, cancel, done ->
                MediaEditor(
                    source = media.uri,
                    video = media.isVideo,
                    onCancel = cancel,
                    onDone = done,
                    isHdr = media.isHdr,
                    isLive = media.isLive,
                    companionVideo = media.companionVideo,
                )
            },
        )
    }
}

@Composable
private fun DemoCode(back: () -> Unit) {
    val code =
        remember {
            val pixels = encodeQrPixels(QrGenerationOptions(text = "Media SDK"))
            Bitmap.createBitmap(pixels.argb, pixels.size, pixels.size, Bitmap.Config.ARGB_8888).asImageBitmap()
        }
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Image(code, "Media SDK", Modifier.size(240.dp))
        Button(back) { Text("返回") }
    }
}

@Composable
private fun ScanPhoto(
    uri: Uri,
    back: () -> Unit,
) {
    val resolver = LocalContext.current.contentResolver
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    LaunchedEffect(uri) {
        try {
            bitmap =
                withContext(Dispatchers.IO) {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    options.inJustDecodeBounds = false
                    options.inSampleSize = 1
                    while (maxOf(options.outHeight, options.outWidth) / options.inSampleSize > 3072) {
                        options.inSampleSize *= 2
                    }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                        ?: throw IOException("图片解码失败")
                }
        } catch (e: IOException) {
            error = e.message ?: "图片读取失败"
        } catch (e: SecurityException) {
            error = "请重新授权图片访问"
        }
    }
    bitmap?.let { ScannerImageScreen(it, back) } ?: Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(error ?: "正在读取图片")
        Button(back) { Text("返回") }
    }
}
