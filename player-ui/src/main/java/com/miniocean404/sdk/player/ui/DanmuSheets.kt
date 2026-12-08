package com.miniocean404.sdk.player.ui

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.env.PlayerAppEnv
import com.miniocean404.sdk.player.ui.env.PlayerAppEnvHolder
import com.miniocean404.sdk.player.ui.model.DanmuSearchResult
import com.miniocean404.sdk.player.ui.state.DanmuSearchSheetState

@Composable
internal fun DanmuSearchSheet(
    sheet: DanmuSearchSheetState,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val inputEmptyText = stringResource(R.string.sdk_player_ui_toast_input_empty)
    val notFoundText = stringResource(R.string.sdk_player_ui_toast_danmu_not_found)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var word by remember { mutableStateOf(sheet.searchWord) }
    var results by remember { mutableStateOf(emptyList<DanmuSearchResult>()) }
    var loading by remember { mutableStateOf(false) }

    val search: (String) -> Unit = { raw ->
        val w = raw.trim()
        if (w.isEmpty()) {
            Toast.makeText(context, inputEmptyText, Toast.LENGTH_SHORT).show()
        } else {
            loading = true
            results = emptyList()
            PlayerAppEnvHolder.get().searchDanmakuList(
                w,
                sheet.episode,
                object : PlayerAppEnv.DanmakuListCallback {
                    override fun onSuccess(list: List<DanmuSearchResult>?) {
                        mainHandler.post {
                            loading = false
                            results = list ?: emptyList()
                            if (list.isNullOrEmpty()) {
                                Toast.makeText(context, notFoundText, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }

                    override fun onError(message: String?) {
                        mainHandler.post {
                            loading = false
                            results = emptyList()
                            Toast.makeText(context, message ?: "", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }
    }

    LaunchedEffect(Unit) {
        if (sheet.searchWord.isNotBlank()) search(sheet.searchWord)
    }
    DisposableEffect(Unit) {
        onDispose { PlayerAppEnvHolder.get().cancelDanmakuSearch() }
    }

    PlayerDialog(onDismiss = onDismiss) {
        val dismiss = LocalPlayerSheetDismiss.current
        SheetPanel(
            width = playerDim(R.dimen.sdk_player_ui_vs_960),
            modifier = Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_480)),
        ) {
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_30)))
            Row(
                Modifier
                    .padding(horizontal = playerDim(R.dimen.sdk_player_ui_vs_30))
                    .height(playerDim(R.dimen.sdk_player_ui_vs_50)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SheetInput(
                    value = word,
                    onValueChange = { word = it },
                    hint = stringResource(R.string.sdk_player_ui_danmu_search_hint),
                    modifier = Modifier.weight(1f),
                    onSubmit = { search(word) },
                )
                Spacer(Modifier.width(playerDim(R.dimen.sdk_player_ui_vs_5)))
                SheetButton(text = stringResource(R.string.sdk_player_ui_common_search), onClick = { search(word) })
            }
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_10)))
            Box(
                Modifier
                    .weight(1f)
                    .padding(horizontal = playerDim(R.dimen.sdk_player_ui_vs_30)),
            ) {
                if (loading) {
                    SheetLoading(size = playerDim(R.dimen.sdk_player_ui_vs_50))
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(playerDim(R.dimen.sdk_player_ui_vs_5))) {
                        itemsIndexed(results) { _, item ->
                            SheetButton(text = item.name, onClick = {
                                loading = true
                                PlayerAppEnvHolder.get().loadDanmakuResult(
                                    item,
                                    object : PlayerAppEnv.DanmakuResultCallback {
                                        override fun onSuccess(danmu: String?) {
                                            mainHandler.post {
                                                dismiss()
                                                if (danmu != null) sheet.onLoad(danmu)
                                            }
                                        }

                                        override fun onError(message: String?) {
                                            mainHandler.post {
                                                loading = false
                                                Toast.makeText(context, message ?: "", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                )
                            })
                        }
                    }
                }
            }
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_30)))
        }
    }
}
