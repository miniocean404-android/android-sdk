# 二维码 SDK

首版坐标为 `com.miniocean404.sdk:qrcode:0.1.0-SNAPSHOT`，包名为 `com.miniocean404.sdk.qrcode`。库不需要 Android Context、相机或相册权限。自有资源统一使用 `sdk_qrcode_` 前缀，当前库没有自有 Android 资源。

```kotlin
import com.miniocean404.sdk.qrcode.QrGenerationOptions
import com.miniocean404.sdk.qrcode.decodeQrFromArgb
import com.miniocean404.sdk.qrcode.encodeQrPixels

val options = QrGenerationOptions(text = "https://example.com/二维码")
val image = encodeQrPixels(options)
val result = decodeQrFromArgb(image.argb, image.size, image.size)
```

- `QrGenerationOptions`、`QrErrorCorrection`、`QrCodePixels` 和 `QrScanResult` 表示输入、纠错级别、输出像素和识别结果。
- `validateQrOptions` 检查文本和颜色，返回可展示的错误原因。通过时返回 `null`，前景与背景的对比度至少为 3。`canGenerateQr` 返回是否通过校验。
- `encodeQrPixels` 使用 UTF-8 生成方形 ARGB 像素，保留两格静区。像素边长按内容长度取 768、1024 或 1280。默认 M 级纠错、黑色前景和白色背景。Logo 由宿主绘制。
- `decodeQrFromLuminance` 接收逐行排列的亮度数据，每像素一字节。`decodeQrFromArgb` 接收相同顺序的 ARGB 整数。没有识别结果时返回 `null`。
- `parseQrArgb`、`normalizeHexColor`、`colorContrast` 和 `qrPixelSize` 可用于宿主的颜色输入和预览。

验证入口见 [SDK 构建](../../README.md#二维码-sdk)和[独立宿主](../../samples/README.md)。

库代码按 AGPL-3.0-only 授权，ZXing Core 以 Apache-2.0 许可作为运行时依赖。公开接口不暴露 ZXing 类型。 [许可证与第三方声明](src/main/resources/META-INF/miniocean404-sdk/qrcode)
