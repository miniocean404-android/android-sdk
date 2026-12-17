package com.miniocean404.sdk.qrcode.ui

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.PersistableBundle
import android.provider.ContactsContract
import android.provider.Settings
import android.widget.Toast
import androidx.core.net.toUri
import com.miniocean404.sdk.qrcode.ScanCode
import com.miniocean404.sdk.qrcode.ScanContent
import com.miniocean404.sdk.qrcode.content

public enum class ScanAction(
    internal val title: String,
) {
    Open("打开链接"),
    Copy("复制"),
    Share("分享"),
    Connect("连接 Wi-Fi"),
    Dial("拨号"),
    AddContact("添加联系人"),
    Search("搜索商品"),
}

internal fun ScanContent.actions(): List<ScanAction> =
    when (this) {
        is ScanContent.Link -> listOf(ScanAction.Open, ScanAction.Copy, ScanAction.Share)
        is ScanContent.Wifi -> listOf(ScanAction.Connect, ScanAction.Copy)
        is ScanContent.Phone -> listOf(ScanAction.Dial, ScanAction.AddContact, ScanAction.Copy)
        is ScanContent.Contact -> listOf(ScanAction.AddContact, ScanAction.Copy)
        is ScanContent.Product -> listOf(ScanAction.Search, ScanAction.Copy)
        ScanContent.Text -> listOf(ScanAction.Copy, ScanAction.Share)
    }

internal fun Context.performAction(
    code: ScanCode,
    action: ScanAction,
    launchWifi: (Intent) -> Unit,
) {
    val content = code.content
    require(action in content.actions())
    try {
        val intent =
            when (action) {
                ScanAction.Copy -> {
                    val clip = ClipData.newPlainText("扫码结果", code.text)
                    if (Build.VERSION.SDK_INT >= 33) {
                        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
                    }
                    val manager = getSystemService(ClipboardManager::class.java) ?: return notice("剪贴板不可用")
                    manager.setPrimaryClip(clip)
                    if (Build.VERSION.SDK_INT < 33) notice("已复制")
                    return
                }

                ScanAction.Share -> {
                    Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code.text),
                        null,
                    )
                }

                ScanAction.Open -> {
                    Intent(Intent.ACTION_VIEW, (content as ScanContent.Link).url.toUri())
                }

                ScanAction.Dial -> {
                    Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", (content as ScanContent.Phone).number, null))
                }

                ScanAction.AddContact -> {
                    Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI).apply {
                        if (content is ScanContent.Contact) {
                            putExtra(ContactsContract.Intents.Insert.NAME, content.name)
                            putExtra(ContactsContract.Intents.Insert.PHONE, content.phone)
                            putExtra(ContactsContract.Intents.Insert.EMAIL, content.email)
                        } else {
                            putExtra(ContactsContract.Intents.Insert.PHONE, (content as ScanContent.Phone).number)
                        }
                    }
                }

                ScanAction.Search -> {
                    Intent(Intent.ACTION_WEB_SEARCH)
                        .putExtra(SearchManager.QUERY, (content as ScanContent.Product).id)
                }

                ScanAction.Connect -> {
                    return launchWifi(wifiIntent(content as ScanContent.Wifi))
                }
            }
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        notice("没有可处理此操作的应用，请安装后重试")
    } catch (_: SecurityException) {
        notice("系统拒绝了操作，请检查权限")
    } catch (_: IllegalArgumentException) {
        notice("扫码内容格式无效，请核对后重试")
    }
}

private fun wifiIntent(wifi: ScanContent.Wifi): Intent {
    val security = wifi.security.uppercase()
    if (Build.VERSION.SDK_INT < 30 || security !in setOf("WPA", "WPA2", "SAE", "WPA3", "NOPASS", "")) {
        return Intent(Settings.ACTION_WIFI_SETTINGS)
    }
    val network =
        WifiNetworkSuggestion
            .Builder()
            .setSsid(wifi.ssid)
            .apply {
                when (security) {
                    "WPA", "WPA2" -> setWpa2Passphrase(wifi.password)
                    "SAE", "WPA3" -> setWpa3Passphrase(wifi.password)
                }
            }.build()
    return Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(network))
}

internal fun Context.notice(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
