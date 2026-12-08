package com.miniocean404.sdk.player.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.miniocean404.sdk.player.ui.cast.CAST_FILE_EXTRA
import com.miniocean404.sdk.player.ui.cast.PICK_CAST_FILE_RESULT
import com.miniocean404.sdk.player.ui.cast.CastPageActivity
import com.miniocean404.sdk.player.ui.cast.CastPageRequests
import com.miniocean404.sdk.player.ui.state.CastSheetState
import java.util.UUID

@Composable
public fun CastSheet(
    sheet: CastSheetState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val id = rememberSaveable { UUID.randomUUID().toString() }
    val current by rememberUpdatedState(sheet)
    var showPage by rememberSaveable { mutableStateOf(true) }
    var selectedFile by rememberSaveable { mutableStateOf<String?>(null) }
    // 文档 URI 授权归调用文件选择器的 Activity，投屏页关闭后仍需读取。
    val pickFile =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) selectedFile = uri.toString()
            showPage = true
        }
    val page =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == PICK_CAST_FILE_RESULT) {
                selectedFile = result.data?.getStringExtra(CAST_FILE_EXTRA)
                pickFile.launch(arrayOf("video/*"))
            } else {
                onDismiss()
            }
        }
    DisposableEffect(id) {
        val provider = { current }
        CastPageRequests.open[id] = provider
        onDispose { CastPageRequests.open.remove(id, provider) }
    }
    LaunchedEffect(id, showPage) {
        if (showPage) {
            showPage = false
            page.launch(
                Intent(context, CastPageActivity::class.java)
                    .putExtra("request", id)
                    .putExtra(CAST_FILE_EXTRA, selectedFile),
            )
        }
    }
}
