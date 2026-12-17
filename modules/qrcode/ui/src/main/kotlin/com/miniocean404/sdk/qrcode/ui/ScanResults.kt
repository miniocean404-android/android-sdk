package com.miniocean404.sdk.qrcode.ui

import android.app.Activity
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.qrcode.ScanCode
import com.miniocean404.sdk.qrcode.ScanContent
import com.miniocean404.sdk.qrcode.ScanImage
import com.miniocean404.sdk.qrcode.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import android.provider.Settings as AndroidSettings

@Composable
internal fun ScanResults(
    image: ScanImage,
    onBack: () -> Unit,
    vibrate: Boolean,
    beep: Boolean,
    onAction: ((ScanCode, ScanAction) -> Unit)?,
) {
    val context = LocalContext.current
    var selected by remember(image) { mutableStateOf(image.codes.singleOrNull()) }
    val code = selected
    val close = {
        if (code != null && image.codes.size > 1) selected = null else onBack()
    }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.Center) {
        Image(image.bitmap.asImageBitmap(), null, Modifier.fillMaxSize())
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = .55f))
                .testTag("qrcode_scan_cancel")
                .clickable(onClick = close),
        )
        when {
            code != null -> {
                LaunchedEffect(image, code) {
                    try {
                        withContext(NonCancellable) { ScannerPreferences.record(context, code) }
                    } catch (_: IOException) {
                        context.notice("无法保存扫码记录，请检查可用空间")
                    }
                }
                SuccessFeedback(vibrate, beep)
                CodePanel(code, close, onAction)
            }

            image.codes.isEmpty() -> {
                TextButton(onBack, Modifier.testTag("qrcode_recognition_done")) {
                    Text("未识别到二维码或条形码，点击返回", color = Color.White)
                }
            }

            else -> {
                CodeMarkers(image) { selected = it }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun SuccessFeedback(
    vibrate: Boolean,
    beep: Boolean,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        if (vibrate) {
            val motor = context.getSystemService(Vibrator::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                motor?.vibrate(VibrationEffect.createOneShot(65, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                motor?.vibrate(65)
            }
        }
        if (beep) {
            try {
                withContext(Dispatchers.IO) {
                    val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
                    try {
                        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 110)
                        delay(150)
                    } finally {
                        tone.release()
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: RuntimeException) {
                context.notice("提示音播放失败")
            }
        }
    }
}

// Image 使用 ContentScale.Fit，标记相对于居中后的图像定位。
internal fun ScanCode.markerOffset(
    width: Int,
    height: Int,
    viewWidth: Float,
    viewHeight: Float,
): Offset {
    val scale = minOf(viewWidth / width, viewHeight / height)
    return Offset((x - .5f) * width * scale, (y - .5f) * height * scale)
}

@Composable
private fun CodeMarkers(
    image: ScanImage,
    onPick: (ScanCode) -> Unit,
) {
    val pulse by rememberInfiniteTransition(label = "codes").animateFloat(
        initialValue = .85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "marker",
    )
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        image.codes.forEachIndexed { index, code ->
            val offset = code.markerOffset(image.bitmap.width, image.bitmap.height, maxWidth.value, maxHeight.value)
            Box(
                Modifier
                    .absoluteOffset(x = offset.x.dp, y = offset.y.dp)
                    .size(48.dp)
                    .testTag("qrcode_scan_marker_$index")
                    .clickable(role = Role.Button) { onPick(code) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(42.dp)
                        .graphicsLayer {
                            scaleX = pulse
                            scaleY = pulse
                        }.border(2.dp, Color.White.copy(alpha = .7f), CircleShape),
                )
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "选择第 ${index + 1} 个码",
                    tint = Color(0xff17171c),
                    modifier = Modifier.size(34.dp).background(Color.White, CircleShape).padding(6.dp),
                )
            }
        }
    }
}

@Composable
internal fun CodePanel(
    code: ScanCode,
    onClose: () -> Unit,
    onAction: ((ScanCode, ScanAction) -> Unit)?,
) {
    val context = LocalContext.current
    val content = remember(code) { code.content }
    val wifi =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (Build.VERSION.SDK_INT >= 30 && result.resultCode == Activity.RESULT_OK) {
                val status = result.data?.getIntegerArrayListExtra(AndroidSettings.EXTRA_WIFI_NETWORK_RESULT_LIST)?.firstOrNull()
                if (status == AndroidSettings.ADD_WIFI_RESULT_ADD_OR_UPDATE_FAILED) {
                    context.notice("无法保存网络，请检查 Wi-Fi 信息")
                }
            }
        }
    Column(
        Modifier
            .padding(18.dp)
            .widthIn(max = 480.dp)
            .fillMaxWidth()
            .background(Color.White, RoundedCornerShape(20.dp))
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("识别结果", Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Color.Black)
            TextButton(onClose, Modifier.testTag("qrcode_recognition_done")) { Text("完成", color = Color.DarkGray) }
        }
        SelectionContainer {
            val text =
                if (content is ScanContent.Wifi) {
                    "Wi-Fi  ${content.ssid}\n安全性  ${content.security}\n密码  ${content.password}"
                } else {
                    code.text
                }
            Text(text, Modifier.testTag("qrcode_recognition_text"), color = Color(0xff202026), fontSize = 16.sp)
        }
        Column(Modifier.fillMaxWidth()) {
            content.actions().forEach { action ->
                Button(
                    onClick = {
                        if (onAction != null) onAction(code, action) else context.performAction(code, action) { wifi.launch(it) }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("qrcode_scan_action_${action.name}"),
                ) { Text(action.title) }
            }
        }
    }
}
