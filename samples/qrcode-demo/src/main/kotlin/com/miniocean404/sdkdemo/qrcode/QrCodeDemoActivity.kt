package com.miniocean404.sdkdemo.qrcode

import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.miniocean404.sdk.qrcode.QrGenerationOptions
import com.miniocean404.sdk.qrcode.QrScanResult
import com.miniocean404.sdk.qrcode.decodeQrFromArgb
import com.miniocean404.sdk.qrcode.decodeQrFromLuminance
import com.miniocean404.sdk.qrcode.encodeQrPixels

/** 通过生成的图片和模拟相机亮度输入验证独立宿主的二维码往返。 */
class QrCodeDemoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val preview =
            ImageView(this).apply {
                contentDescription = getString(R.string.qr_demo_preview_label)
                adjustViewBounds = true
            }
        val decoded = TextView(this).apply { id = R.id.qr_demo_decoded }
        val run =
            Button(this).apply {
                id = R.id.qr_demo_run
                setText(R.string.qr_demo_run_label)
                setOnClickListener {
                    val sample = getString(R.string.qr_demo_sample)
                    val image = encodeQrPixels(QrGenerationOptions(text = sample))
                    val fromArgb = decodeQrFromArgb(image.argb, image.size, image.size)
                    val luminance = ByteArray(image.argb.size) { (image.argb[it] and 0xff).toByte() }
                    val fromLuminance = decodeQrFromLuminance(luminance, image.size, image.size)
                    check(fromArgb == QrScanResult(sample, "QR_CODE") && fromLuminance == fromArgb) {
                        "二维码往返失败，ARGB 识别为 $fromArgb，亮度识别为 $fromLuminance"
                    }

                    preview.setImageBitmap(
                        Bitmap.createBitmap(image.argb, image.size, image.size, Bitmap.Config.ARGB_8888),
                    )
                    decoded.text = getString(R.string.qr_demo_result, sample)
                }
            }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                fitsSystemWindows = true
                addView(run)
                addView(decoded)
                addView(preview)
            },
        )
    }
}
