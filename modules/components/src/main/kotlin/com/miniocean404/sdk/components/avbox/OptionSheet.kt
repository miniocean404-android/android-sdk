package com.miniocean404.sdk.components.avbox

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.avbox.LocalSheetDismiss
import com.miniocean404.sdk.components.avbox.OverlaySheet

/**
 * 选项弹层:在 [OverlaySheet] 内以 SettingsGroup 卡片体系渲染一列单选项,
 * 点选后自动关闭(动画关闭,见 [LocalSheetDismiss])。
 */
@Composable
public fun AVBoxOptionSheet(
    onDismissRequest: () -> Unit,
    title: String?,
    options: List<String>,
    selected: String?,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit,
) {
    OverlaySheet(
        onDismissRequest = onDismissRequest,
        title = title,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        val dismissAnimated = LocalSheetDismiss.current
        var accepted by remember { mutableStateOf(false) }
        SettingsGroup(
            title = null,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            options.forEachIndexed { index, option ->
                SettingsCard(
                    position = optionCardPosition(index, options.size),
                    color = MaterialTheme.colorScheme.surfaceBright,
                ) {
                    SettingsOptionRow(
                        title = option,
                        selected = option == selected,
                        onClick = {
                            if (!accepted) {
                                accepted = true
                                onSelect(option)
                                dismissAnimated()
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun optionCardPosition(
    index: Int,
    size: Int,
): SettingsCardPosition =
    when {
        size <= 1 -> SettingsCardPosition.SINGLE
        index == 0 -> SettingsCardPosition.FIRST
        index == size - 1 -> SettingsCardPosition.LAST
        else -> SettingsCardPosition.MIDDLE
    }
