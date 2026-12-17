package com.miniocean404.sdk.qrcode.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.miniocean404.sdk.adaptive.WindowHeightClass
import com.miniocean404.sdk.adaptive.classifyWindowSize
import kotlinx.coroutines.delay

internal val modeHeight = 40.dp
private val entryIconSize = 51.dp
private val whiteText = TextStyle(color = Color.White, shadow = Shadow(Color.Black.copy(alpha = .45f), blurRadius = 5f))

@Composable
internal fun BoxScope.ScannerOverlay(
    active: Boolean,
    ask: Boolean,
    changeMode: (Boolean) -> Unit,
    onZoom: (Float) -> Unit,
    thumbnail: Uri?,
    onBack: () -> Unit,
    onHistory: () -> Unit,
    onFlip: () -> Unit,
    onGenerate: () -> Unit,
    onGallery: () -> Unit,
    torchAvailable: Boolean,
    showTorch: Boolean,
    torch: Boolean,
    onTorch: () -> Unit,
    rotation: () -> Float,
) {
    val torchColor = if (torch) Color(0xFFFFD62F) else Color.White
    val zoom by rememberUpdatedState(onZoom)
    val change by rememberUpdatedState(changeMode)
    // 独立手势层，避免取景 View 消费双指缩放或触发点按对焦。
    Box(
        Modifier.fillMaxSize().pointerInput(ask) {
            awaitEachGesture {
                val start = awaitFirstDown(requireUnconsumed = false).position
                var pinching = false
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.size > 1) pinching = true
                    if (pinching) {
                        val factor = event.calculateZoom()
                        if (factor.isFinite() && factor > 0f && factor != 1f) zoom(factor)
                        event.changes.forEach { it.consume() }
                    } else {
                        val finger = event.changes.first()
                        val delta = finger.position - start
                        if (kotlin.math.abs(delta.x) > maxOf(38.dp.toPx(), kotlin.math.abs(delta.y))) {
                            finger.consume()
                            if (!finger.pressed) change(delta.x < 0f)
                        }
                    }
                } while (event.changes.any { it.pressed })
            }
        },
    ) {
        var origin by remember { mutableFloatStateOf(0f) }
        var torchCenter by remember { mutableFloatStateOf(0f) }
        var flipCenter by remember { mutableFloatStateOf(0f) }
        var promptTop by remember { mutableFloatStateOf(0f) }
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(bottom = modeHeight).onGloballyPositioned {
                origin = it.positionInRoot().y
            },
        ) {
            // 浅色取景画面上也要看清白色工具图标。
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = .45f),
                        .38f to Color.Transparent,
                        .62f to Color.Transparent,
                        1f to Color.Black.copy(alpha = .36f),
                    ),
                ),
            )
            if (active) {
                if (ask) {
                    PhotoSparkles()
                } else {
                    ScanDots()
                    val density = LocalDensity.current
                    val beamStart = (torchCenter + flipCenter) / 2f
                    val beamEnd = promptTop - with(density) { 8.dp.toPx() }
                    if (torchCenter > origin && flipCenter > torchCenter && beamEnd > beamStart) {
                        ScanBeam(
                            Modifier.padding(
                                top = with(density) { (beamStart - origin).toDp() },
                                bottom = (maxHeight - with(density) { (beamEnd - origin).toDp() }).coerceAtLeast(0.dp),
                            ),
                        )
                    }
                }
                ScanHint(ask)
            }
            IconButton(
                onClick = onBack,
                modifier = Modifier.statusBarsPadding().padding(start = 13.dp, top = 27.dp).testTag("qrcode_scan_close"),
            ) {
                Icon(Icons.Outlined.Close, "关闭", tint = Color.White, modifier = Modifier.size(27.dp))
            }
            val compactHeight = classifyWindowSize(maxWidth, maxHeight).heightClass == WindowHeightClass.Compact
            Column(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 32.dp, end = 5.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactHeight) 4.dp else 23.dp),
            ) {
                SideButton("历史", "history", onHistory) {
                    Canvas(Modifier.size(28.dp)) {
                        val stroke = 1.7.dp.toPx()
                        drawCircle(Color.White, 11.dp.toPx(), style = Stroke(stroke))
                        drawLine(Color.White, center, center - Offset(0f, 6.dp.toPx()), stroke, StrokeCap.Round)
                        drawLine(Color.White, center, center + Offset(4.dp.toPx(), 3.5.dp.toPx()), stroke, StrokeCap.Round)
                    }
                }
                SideButton("手电筒", "torch", onTorch.takeIf { torchAvailable }) {
                    Flashlight(
                        torchColor,
                        Modifier.onGloballyPositioned {
                            torchCenter = it.positionInRoot().y + it.size.height / 2f
                        },
                    )
                }
                SideButton("翻转", "flip", onFlip) {
                    Canvas(
                        Modifier
                            .size(28.dp)
                            .onGloballyPositioned {
                                flipCenter = it.positionInRoot().y + it.size.height / 2f
                            }.graphicsLayer { rotationZ = rotation() },
                    ) {
                        val stroke = 2.4.dp.toPx()
                        val radius = 10.5.dp.toPx()
                        repeat(2) { index ->
                            rotate(index * 180f) {
                                drawArc(
                                    Color.White,
                                    175f,
                                    125f,
                                    false,
                                    center - Offset(radius, radius),
                                    Size(radius * 2, radius * 2),
                                    style = Stroke(stroke, cap = StrokeCap.Round),
                                )
                                val tip = center - Offset(radius, 0f)
                                val arrow =
                                    Path().apply {
                                        moveTo(tip.x, tip.y + 3.dp.toPx())
                                        lineTo(tip.x - 3.dp.toPx(), tip.y)
                                        lineTo(tip.x + 3.dp.toPx(), tip.y)
                                        close()
                                    }
                                drawPath(arrow, Color.White)
                                drawPath(arrow, Color.White, style = Stroke(1.7.dp.toPx(), join = StrokeJoin.Round))
                            }
                        }
                    }
                }
                if (ask) {
                    SideButton("麦克风", "microphone", null) {
                        Icon(Icons.Outlined.MicOff, null, tint = Color(0xFFF14260), modifier = Modifier.size(28.dp))
                    }
                }
            }
            val margin = (maxHeight * .067f).coerceAtMost(54.dp)
            val gap = (maxHeight * .05f).coerceAtMost(40.dp)
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = margin),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(showTorch, enter = fadeIn(), exit = fadeOut()) {
                    IconButton(
                        onTorch,
                        Modifier
                            .padding(bottom = gap)
                            .testTag("qrcode_scan_dark_torch")
                            .semantics { contentDescription = if (torch) "关闭手电筒" else "打开手电筒" },
                    ) {
                        Flashlight(torchColor)
                    }
                }
                if (active) {
                    Text(
                        if (ask) "拍景点找讲解" else "对准二维码自动识别",
                        Modifier.padding(bottom = gap).testTag("qrcode_scan_prompt").onGloballyPositioned {
                            promptTop = it.positionInRoot().y
                        },
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        style = whiteText,
                    )
                }
                Box(Modifier.fillMaxWidth()) {
                    Row(Modifier.align(Alignment.TopCenter).fillMaxWidth(.8f), horizontalArrangement = Arrangement.SpaceBetween) {
                        EntryButton("我的二维码", "generate", onGenerate) { GenerateIcon() }
                        EntryButton("相册", "gallery", onGallery) {
                            if (thumbnail != null) {
                                AsyncImage(
                                    thumbnail,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Icon(Icons.Outlined.Image, null, tint = Color(0xff202026), modifier = Modifier.size(31.dp))
                            }
                        }
                    }
                    if (ask) {
                        Canvas(
                            Modifier
                                .align(Alignment.TopCenter)
                                .size(entryIconSize)
                                .requiredSize(81.dp)
                                .testTag("qrcode_scan_shutter")
                                .semantics {
                                    contentDescription = "拍照"
                                    disabled()
                                },
                        ) {
                            drawCircle(Color.White, 38.dp.toPx(), style = Stroke(4.dp.toPx()))
                            drawCircle(Color.White, 33.dp.toPx())
                        }
                    }
                }
            }
        }
        val shift by animateDpAsState(if (ask) (-36).dp else 36.dp, tween(240), label = "mode")
        Row(
            Modifier.align(Alignment.BottomCenter).offset { IntOffset(shift.roundToPx(), 0) },
        ) {
            ModeTab("扫一扫", "mode", !ask) { changeMode(false) }
            ModeTab("拍照问", "ask", ask) { changeMode(true) }
        }
    }
}

@Composable
private fun ModeTab(
    title: String,
    tag: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(72.dp, modeHeight)
            .testTag("qrcode_scan_$tag")
            .selectable(selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            title,
            color = if (selected) Color.White else Color(0xFF888888),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun SideButton(
    text: String,
    tag: String,
    onClick: (() -> Unit)?,
    icon: @Composable () -> Unit,
) {
    Column(
        Modifier
            .width(48.dp)
            .height(51.dp)
            .testTag("qrcode_scan_$tag")
            .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        icon()
        Text(text, fontSize = 11.sp, lineHeight = 15.sp, style = whiteText)
    }
}

@Composable
private fun Flashlight(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size(28.dp)) {
        val shaft =
            Path().apply {
                moveTo(7.dp.toPx(), 6.dp.toPx())
                lineTo(21.dp.toPx(), 6.dp.toPx())
                lineTo(21.dp.toPx(), 9.dp.toPx())
                lineTo(17.dp.toPx(), 15.dp.toPx())
                lineTo(17.dp.toPx(), 26.dp.toPx())
                lineTo(11.dp.toPx(), 26.dp.toPx())
                lineTo(11.dp.toPx(), 15.dp.toPx())
                lineTo(7.dp.toPx(), 9.dp.toPx())
                close()
            }
        val stroke = 1.7.dp.toPx()
        drawPath(shaft, tint, style = Stroke(stroke, join = StrokeJoin.Round))
        drawLine(tint, Offset(7.dp.toPx(), 2.dp.toPx()), Offset(21.dp.toPx(), 2.dp.toPx()), stroke, StrokeCap.Round)
        drawLine(tint, center, center + Offset(0f, 3.dp.toPx()), stroke, StrokeCap.Round)
    }
}

@Composable
private fun EntryButton(
    text: String,
    tag: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Column(
        Modifier.width(80.dp).testTag("qrcode_scan_$tag").clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(entryIconSize).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .92f)),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Text(text, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, style = whiteText)
    }
}

@Composable
private fun GenerateIcon() {
    Canvas(Modifier.size(28.dp)) {
        val ink = Color(0xff202026)
        val stroke = 2.4.dp.toPx()
        val side = 10.dp.toPx()
        for (corner in listOf(Offset.Zero, Offset(size.width - side, 0f), Offset(0f, size.height - side))) {
            drawRoundRect(ink, corner, Size(side, side), CornerRadius(3.dp.toPx()), Stroke(stroke))
        }
        for (i in 0..2) {
            val x = size.width - side + side * i * .5f
            drawLine(ink, Offset(x, size.height - side), Offset(x, size.height), stroke, StrokeCap.Round)
        }
        drawCircle(Color.White, stroke * .6f, Offset(size.width - side * .5f, size.height - side * .5f))
    }
}

@Composable
private fun BoxScope.ScanHint(ask: Boolean) {
    var visible by remember(ask) { mutableStateOf(true) }
    LaunchedEffect(ask) {
        delay(650)
        visible = false
    }
    AnimatedVisibility(visible, Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut(tween(320))) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (ask) {
                Icon(Icons.Outlined.ImageSearch, null, Modifier.size(40.dp), tint = Color.White)
            } else {
                Canvas(Modifier.size(36.dp)) {
                    val line = 3.4.dp.toPx()
                    val radius = 4.dp.toPx()
                    repeat(4) { index ->
                        rotate(index * 90f) {
                            drawArc(Color.White, 180f, 90f, false, Offset.Zero, Size(radius * 2, radius * 2), style = Stroke(line))
                            drawLine(Color.White, Offset(radius, 0f), Offset(size.width * .3f, 0f), line, StrokeCap.Round)
                            drawLine(Color.White, Offset(0f, radius), Offset(0f, size.height * .3f), line, StrokeCap.Round)
                        }
                    }
                    drawLine(Color.White, center - Offset(radius * 2, 0f), center + Offset(radius * 2, 0f), line, StrokeCap.Round)
                }
            }
            Text(if (ask) "拍照问" else "扫一扫", fontSize = 16.sp, style = whiteText)
        }
    }
}
