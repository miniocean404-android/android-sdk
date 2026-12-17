package com.miniocean404.sdk.components.mini

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 自绘图标集。图标只用 Compose Canvas 路径绘制，不依赖 Material Icons。
 */
public enum class MiniIcon {
    Workbench,
    Settings,
    Search,
    Filter,
    Menu,
    QrCode,
    Camera,
    Gallery,
    Player,
    Server,
    Terminal,
    Network,
    ChevronLeft,
    ChevronRight,
    Close,
    Check,
    Plus,
    Download,
    Upload,
    Refresh,
    Info,
    Warning,
    Lock,
    Sun,
    Moon,
    Copy,
    Share,
    Trash,
}

/**
 * 绘制单个自绘图标。
 *
 * @param icon 图标类型
 * @param contentDescription 无障碍描述；装饰性图标传 `null`
 * @param tint 线条颜色
 * @param size 图标边长
 */
@Composable
public fun MiniIconView(
    icon: MiniIcon,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = MiniTheme.colors.foreground,
    size: Dp = 20.dp,
) {
    val semantics =
        if (contentDescription == null) {
            Modifier
        } else {
            Modifier.semanticsContentDescription(contentDescription)
        }
    Canvas(modifier = modifier.size(size).then(semantics)) {
        val stroke =
            Stroke(
                width = this.size.minDimension * 0.085f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
        val w = this.size.width
        val h = this.size.height

        fun line(
            x1: Float,
            y1: Float,
            x2: Float,
            y2: Float,
        ) {
            drawLine(tint, Offset(x1 * w, y1 * h), Offset(x2 * w, y2 * h), stroke.width, StrokeCap.Round)
        }

        fun rect(
            x: Float,
            y: Float,
            width: Float,
            height: Float,
        ) {
            drawRect(
                color = tint,
                topLeft = Offset(x * w, y * h),
                size =
                    androidx.compose.ui.geometry
                        .Size(width * w, height * h),
                style = stroke,
            )
        }

        fun circle(
            cx: Float,
            cy: Float,
            r: Float,
            fill: Boolean = false,
        ) {
            drawCircle(
                color = tint,
                radius = r * w,
                center = Offset(cx * w, cy * h),
                style = if (fill) androidx.compose.ui.graphics.drawscope.Fill else stroke,
            )
        }

        fun path(block: Path.() -> Unit) {
            val p = Path().apply { block() }
            drawPath(p, tint, style = stroke)
        }

        when (icon) {
            MiniIcon.Workbench -> {
                rect(0.16f, 0.16f, 0.28f, 0.28f)
                rect(0.56f, 0.16f, 0.28f, 0.28f)
                rect(0.16f, 0.56f, 0.28f, 0.28f)
                rect(0.56f, 0.56f, 0.28f, 0.28f)
            }

            MiniIcon.Settings -> {
                // 齿轮：外圈 + 附着齿 + 中孔；太阳是「小圆 + 分离射线」，二者靠齿是否贴合外圈区分
                circle(0.5f, 0.5f, 0.31f)
                for (i in 0 until 12) {
                    val angle = Math.PI * 2 * i / 12
                    val x1 = 0.5f + 0.31f * kotlin.math.cos(angle).toFloat()
                    val y1 = 0.5f + 0.31f * kotlin.math.sin(angle).toFloat()
                    val x2 = 0.5f + 0.43f * kotlin.math.cos(angle).toFloat()
                    val y2 = 0.5f + 0.43f * kotlin.math.sin(angle).toFloat()
                    line(x1, y1, x2, y2)
                }
                circle(0.5f, 0.5f, 0.11f)
            }

            MiniIcon.Search -> {
                circle(0.43f, 0.43f, 0.24f)
                line(0.61f, 0.61f, 0.83f, 0.83f)
            }

            MiniIcon.Filter -> {
                line(0.15f, 0.25f, 0.85f, 0.25f)
                line(0.26f, 0.5f, 0.74f, 0.5f)
                line(0.39f, 0.75f, 0.61f, 0.75f)
            }

            MiniIcon.Menu -> {
                line(0.16f, 0.26f, 0.84f, 0.26f)
                line(0.16f, 0.5f, 0.84f, 0.5f)
                line(0.16f, 0.74f, 0.84f, 0.74f)
            }

            MiniIcon.QrCode -> {
                rect(0.14f, 0.14f, 0.28f, 0.28f)
                rect(0.58f, 0.14f, 0.28f, 0.28f)
                rect(0.14f, 0.58f, 0.28f, 0.28f)
                line(0.58f, 0.58f, 0.58f, 0.72f)
                line(0.58f, 0.72f, 0.72f, 0.72f)
                line(0.86f, 0.58f, 0.86f, 0.86f)
                line(0.58f, 0.86f, 0.72f, 0.86f)
            }

            MiniIcon.Camera -> {
                rect(0.12f, 0.3f, 0.76f, 0.5f)
                circle(0.5f, 0.55f, 0.16f)
                line(0.34f, 0.3f, 0.4f, 0.18f)
                line(0.4f, 0.18f, 0.6f, 0.18f)
                line(0.6f, 0.18f, 0.66f, 0.3f)
            }

            MiniIcon.Gallery -> {
                rect(0.14f, 0.2f, 0.72f, 0.6f)
                circle(0.34f, 0.38f, 0.07f, fill = true)
                path {
                    moveTo(w * 0.18f, h * 0.72f)
                    lineTo(w * 0.42f, h * 0.48f)
                    lineTo(w * 0.58f, h * 0.64f)
                    lineTo(w * 0.68f, h * 0.54f)
                    lineTo(w * 0.84f, h * 0.72f)
                }
            }

            MiniIcon.Player -> {
                circle(0.5f, 0.5f, 0.34f)
                path {
                    moveTo(w * 0.43f, h * 0.36f)
                    lineTo(w * 0.43f, h * 0.64f)
                    lineTo(w * 0.66f, h * 0.5f)
                    close()
                }
            }

            MiniIcon.Server -> {
                rect(0.16f, 0.16f, 0.68f, 0.26f)
                rect(0.16f, 0.58f, 0.68f, 0.26f)
                circle(0.28f, 0.29f, 0.035f, fill = true)
                circle(0.28f, 0.71f, 0.035f, fill = true)
            }

            MiniIcon.Terminal -> {
                rect(0.12f, 0.18f, 0.76f, 0.64f)
                line(0.26f, 0.38f, 0.38f, 0.48f)
                line(0.38f, 0.48f, 0.26f, 0.58f)
                line(0.48f, 0.6f, 0.68f, 0.6f)
            }

            MiniIcon.Network -> {
                circle(0.5f, 0.22f, 0.09f)
                circle(0.22f, 0.75f, 0.09f)
                circle(0.78f, 0.75f, 0.09f)
                line(0.47f, 0.31f, 0.25f, 0.66f)
                line(0.53f, 0.31f, 0.75f, 0.66f)
            }

            MiniIcon.ChevronLeft -> {
                line(0.62f, 0.22f, 0.34f, 0.5f)
                line(0.34f, 0.5f, 0.62f, 0.78f)
            }

            MiniIcon.ChevronRight -> {
                line(0.38f, 0.22f, 0.66f, 0.5f)
                line(0.66f, 0.5f, 0.38f, 0.78f)
            }

            MiniIcon.Close -> {
                line(0.25f, 0.25f, 0.75f, 0.75f)
                line(0.75f, 0.25f, 0.25f, 0.75f)
            }

            MiniIcon.Check -> {
                line(0.2f, 0.52f, 0.42f, 0.73f)
                line(0.42f, 0.73f, 0.8f, 0.28f)
            }

            MiniIcon.Plus -> {
                line(0.5f, 0.2f, 0.5f, 0.8f)
                line(0.2f, 0.5f, 0.8f, 0.5f)
            }

            MiniIcon.Download -> {
                line(0.5f, 0.16f, 0.5f, 0.66f)
                line(0.3f, 0.48f, 0.5f, 0.68f)
                line(0.7f, 0.48f, 0.5f, 0.68f)
                line(0.2f, 0.84f, 0.8f, 0.84f)
            }

            MiniIcon.Upload -> {
                line(0.5f, 0.8f, 0.5f, 0.3f)
                line(0.3f, 0.48f, 0.5f, 0.28f)
                line(0.7f, 0.48f, 0.5f, 0.28f)
                line(0.2f, 0.14f, 0.8f, 0.14f)
            }

            MiniIcon.Refresh -> {
                path {
                    addArc(
                        androidx.compose.ui.geometry
                            .Rect(w * 0.2f, h * 0.2f, w * 0.8f, h * 0.8f),
                        40f,
                        280f,
                    )
                }
                line(0.78f, 0.2f, 0.78f, 0.42f)
                line(0.78f, 0.42f, 0.56f, 0.42f)
            }

            MiniIcon.Info -> {
                circle(0.5f, 0.5f, 0.36f)
                line(0.5f, 0.45f, 0.5f, 0.7f)
                circle(0.5f, 0.32f, 0.03f, fill = true)
            }

            MiniIcon.Warning -> {
                path {
                    moveTo(w * 0.5f, h * 0.14f)
                    lineTo(w * 0.9f, h * 0.84f)
                    lineTo(w * 0.1f, h * 0.84f)
                    close()
                }
                line(0.5f, 0.38f, 0.5f, 0.6f)
                circle(0.5f, 0.7f, 0.025f, fill = true)
            }

            MiniIcon.Lock -> {
                rect(0.2f, 0.45f, 0.6f, 0.4f)
                path {
                    moveTo(w * 0.32f, h * 0.45f)
                    lineTo(w * 0.32f, h * 0.32f)
                    arcTo(
                        androidx.compose.ui.geometry
                            .Rect(w * 0.32f, h * 0.16f, w * 0.68f, h * 0.5f),
                        180f,
                        180f,
                        false,
                    )
                    lineTo(w * 0.68f, h * 0.45f)
                }
            }

            MiniIcon.Sun -> {
                circle(0.5f, 0.5f, 0.16f)
                for (i in 0 until 8) {
                    val angle = Math.PI * 2 * i / 8
                    val x1 = 0.5f + 0.26f * kotlin.math.cos(angle).toFloat()
                    val y1 = 0.5f + 0.26f * kotlin.math.sin(angle).toFloat()
                    val x2 = 0.5f + 0.38f * kotlin.math.cos(angle).toFloat()
                    val y2 = 0.5f + 0.38f * kotlin.math.sin(angle).toFloat()
                    line(x1, y1, x2, y2)
                }
            }

            MiniIcon.Moon -> {
                path {
                    addArc(
                        androidx.compose.ui.geometry
                            .Rect(w * 0.18f, h * 0.16f, w * 0.82f, h * 0.84f),
                        90f,
                        240f,
                    )
                    arcTo(
                        androidx.compose.ui.geometry
                            .Rect(w * 0.34f, h * 0.22f, w * 0.86f, h * 0.8f),
                        300f,
                        -160f,
                        false,
                    )
                }
            }

            MiniIcon.Copy -> {
                rect(0.16f, 0.16f, 0.46f, 0.5f)
                rect(0.36f, 0.34f, 0.46f, 0.5f)
            }

            MiniIcon.Share -> {
                circle(0.74f, 0.24f, 0.1f)
                circle(0.26f, 0.5f, 0.1f)
                circle(0.74f, 0.76f, 0.1f)
                line(0.35f, 0.45f, 0.65f, 0.3f)
                line(0.35f, 0.55f, 0.65f, 0.7f)
            }

            MiniIcon.Trash -> {
                line(0.18f, 0.26f, 0.82f, 0.26f)
                line(0.4f, 0.26f, 0.42f, 0.14f)
                line(0.6f, 0.26f, 0.58f, 0.14f)
                path {
                    moveTo(w * 0.26f, h * 0.26f)
                    lineTo(w * 0.32f, h * 0.86f)
                    lineTo(w * 0.68f, h * 0.86f)
                    lineTo(w * 0.74f, h * 0.26f)
                }
                line(0.44f, 0.42f, 0.44f, 0.72f)
                line(0.56f, 0.42f, 0.56f, 0.72f)
            }
        }
    }
}

private fun Modifier.semanticsContentDescription(description: String): Modifier =
    this.then(
        Modifier.semantics {
            contentDescription = description
        },
    )
