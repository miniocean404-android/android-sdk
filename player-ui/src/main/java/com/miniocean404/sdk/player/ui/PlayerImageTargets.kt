package com.miniocean404.sdk.player.ui

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.miniocean404.sdk.player.ui.state.PlayerMediaActions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class ImageTarget(
    val component: ComponentName,
    val label: String,
    val icon: Bitmap,
)

@Composable
internal fun PlayerImageTargets(
    bitmap: Bitmap?,
    media: PlayerMediaActions,
    horizontal: Boolean,
) {
    val context = LocalContext.current
    val targets by produceState(emptyList<ImageTarget>(), context) {
        value =
            withContext(Dispatchers.IO) {
                val packages = context.packageManager
                val send = Intent(Intent.ACTION_SEND).setType("image/png")
                packages
                    .queryIntentActivities(send, PackageManager.MATCH_DEFAULT_ONLY)
                    .filter { it.activityInfo.exported && it.activityInfo.packageName != context.packageName }
                    .map {
                        ImageTarget(
                            ComponentName(it.activityInfo.packageName, it.activityInfo.name),
                            it.loadLabel(packages).toString(),
                            it.loadIcon(packages).toBitmap(72, 72),
                        )
                    }.distinctBy { it.component }
            }
    }
    val buttons: @Composable (Int) -> Unit = { index ->
        val target = targets.getOrNull(index - 1)
        val save = index == 0
        val label =
            target?.label
                ?: stringResource(if (save) R.string.sdk_player_ui_player_share_save_image else R.string.sdk_player_ui_player_share_system)
        val tag = if (save) "playerShareSaveImage" else target?.component?.flattenToShortString() ?: "playerShareSendImage"
        Column(
            Modifier
                .width(if (horizontal) 58.dp else 72.dp)
                .heightIn(min = 48.dp)
                .testTag(tag)
                .clickable(enabled = bitmap != null) {
                    if (bitmap != null) {
                        if (save) media.saveImage(bitmap) else media.shareImage(bitmap, target?.component)
                    }
                }.padding(vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val light = horizontal && save
            Box(
                Modifier
                    .size(if (horizontal) 44.dp else 56.dp)
                    .testTag("${tag}Disc")
                    .background(if (light) Color(0xFFE8E8E8) else Color(0xFF202020), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (target != null) {
                    Image(target.icon.asImageBitmap(), null, Modifier.size(if (horizontal) 26.dp else 32.dp))
                } else {
                    Icon(
                        if (save) Icons.Filled.SaveAlt else Icons.Filled.Share,
                        null,
                        Modifier.size(if (horizontal) 23.dp else 28.dp),
                        tint = if (light) Color.Black else Color.White,
                    )
                }
            }
            Spacer(Modifier.height(if (horizontal) 6.dp else 8.dp))
            Text(
                label,
                color = if (horizontal) Color.LightGray else Color.White,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (horizontal) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            repeat(targets.size + 2) { buttons(it) }
        }
    } else {
        BoxWithConstraints {
            val columns = (maxWidth / 72.dp).toInt().coerceIn(1, 3)
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (0 until targets.size + 2).chunked(columns).forEach { row -> Row { row.forEach { buttons(it) } } }
            }
        }
    }
}
