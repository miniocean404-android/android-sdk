package com.miniocean404.sdk.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.miniocean404.sdk.player.ui.R
import com.miniocean404.sdk.player.ui.state.SelectDialogState

@Composable
internal fun PlayerSelectDialog(
    dialogState: SelectDialogState,
    onDismiss: () -> Unit,
) {
    PlayerDialog(onDismiss = onDismiss) {
        val dismiss = LocalPlayerSheetDismiss.current
        SheetPanel(width = playerDim(R.dimen.sdk_player_ui_vs_480)) {
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_20)))
            SheetTitle(dialogState.tip)
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_10)))
            LazyColumn(
                Modifier
                    .padding(horizontal = playerDim(R.dimen.sdk_player_ui_vs_30))
                    .heightIn(max = playerDim(R.dimen.sdk_player_ui_vs_410)),
                verticalArrangement = Arrangement.spacedBy(playerDim(R.dimen.sdk_player_ui_vs_10)),
            ) {
                items(dialogState.items.size) { index ->
                    SelectDialogItem(
                        text = dialogState.items[index],
                        selected = index == dialogState.defaultIndex,
                        modifier = Modifier.testTag("playerSelectOption_$index"),
                        onClick = {
                            if (index != dialogState.defaultIndex) {
                                dialogState.onSelected(index)
                                dismiss()
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(playerDim(R.dimen.sdk_player_ui_vs_30)))
        }
    }
}

@Composable
private fun SelectDialogItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    SheetButton(
        text = text,
        selected = selected,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    )
}
