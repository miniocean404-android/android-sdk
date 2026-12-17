package com.miniocean404.sdk.qrcode

import android.graphics.Bitmap
import android.os.Build
import java.io.Closeable

/** 中心坐标相对于结果图片，取值范围 0..1。 */
public data class ScanCode(
    public val text: String,
    public val format: String,
    public val x: Float = 0.5f,
    public val y: Float = 0.5f,
)

public data class ScanImage(
    public val bitmap: Bitmap,
    public val codes: List<ScanCode>,
)

public data class ScanEngine(
    public val id: String,
    public val title: String,
    public val create: () -> ScanDecoder,
)

/** 每次会话独占一个解码器。在工作线程串行调用，输入为紧密排列的 Y 平面。 */
public interface ScanDecoder : Closeable {
    public fun decode(
        luminance: ByteArray,
        width: Int,
        height: Int,
    ): List<ScanCode>

    public val suggestZoom: Boolean get() = false

    override fun close(): Unit = Unit
}

public val scanEngines: List<ScanEngine> =
    listOf(
        ScanEngine("zxing", "ZXing") { ZxingDecoder() },
        ScanEngine("mlkit", "ML Kit") { MlKitDecoder() },
    )

/** 在工作线程识别已按显示方向旋转的图片。 */
public fun ScanEngine.scan(bitmap: Bitmap): ScanImage {
    val pixels =
        if (Build.VERSION.SDK_INT >= 26 && bitmap.config == Bitmap.Config.HARDWARE) {
            checkNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, false)) { "无法读取硬件位图像素" }
        } else {
            bitmap
        }
    val width = bitmap.width
    val height = bitmap.height
    val row = IntArray(width)
    val data = ByteArray(width * height)
    for (y in 0 until height) {
        pixels.getPixels(row, 0, width, 0, y, width, 1)
        for (x in row.indices) {
            val color = row[x]
            data[y * width + x] = (((color shr 16 and 255) + 2 * (color shr 8 and 255) + (color and 255)) / 4).toByte()
        }
    }
    return ScanImage(bitmap, create().use { it.decode(data, width, height) })
}
