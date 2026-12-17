package com.miniocean404.sdk.qrcode

import com.google.zxing.BarcodeFormat
import com.google.zxing.Result
import com.google.zxing.client.result.AddressBookParsedResult
import com.google.zxing.client.result.ProductParsedResult
import com.google.zxing.client.result.ResultParser
import com.google.zxing.client.result.TelParsedResult
import com.google.zxing.client.result.URIParsedResult
import com.google.zxing.client.result.WifiParsedResult
import java.net.URI
import java.net.URISyntaxException

public sealed interface ScanContent {
    public data class Link(
        public val url: String,
    ) : ScanContent

    public data class Wifi(
        public val ssid: String,
        public val password: String,
        public val security: String,
    ) : ScanContent

    public data class Phone(
        public val number: String,
    ) : ScanContent

    public data class Contact(
        public val name: String,
        public val phone: String,
        public val email: String,
    ) : ScanContent

    public data class Product(
        public val id: String,
    ) : ScanContent

    public data object Text : ScanContent
}

public val ScanCode.content: ScanContent
    get() {
        val type = BarcodeFormat.entries.firstOrNull { it.name == format } ?: BarcodeFormat.QR_CODE
        return when (val parsed = ResultParser.parseResult(Result(text, null, null, type))) {
            is WifiParsedResult -> {
                ScanContent.Wifi(parsed.ssid, parsed.password.orEmpty(), parsed.networkEncryption.orEmpty())
            }

            is TelParsedResult -> {
                ScanContent.Phone(parsed.number)
            }

            is AddressBookParsedResult -> {
                ScanContent.Contact(
                    parsed.names?.firstOrNull().orEmpty(),
                    parsed.phoneNumbers?.firstOrNull().orEmpty(),
                    parsed.emails?.firstOrNull().orEmpty(),
                )
            }

            is ProductParsedResult -> {
                ScanContent.Product(parsed.productID)
            }

            is URIParsedResult -> {
                webLink(parsed.uri)
            }

            else -> {
                webLink(text)
            }
        }
    }

// ZXing 的 URI 解析器会把包含中文路径的网址归到普通文本。
private fun webLink(value: String): ScanContent {
    if (!value.startsWith("https://", true) && !value.startsWith("http://", true)) return ScanContent.Text
    val uri =
        try {
            URI(value)
        } catch (_: URISyntaxException) {
            return ScanContent.Text
        }
    return if (uri.host != null && uri.userInfo == null) ScanContent.Link(value) else ScanContent.Text
}
