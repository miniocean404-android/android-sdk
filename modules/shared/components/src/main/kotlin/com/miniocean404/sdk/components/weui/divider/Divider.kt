// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.divider

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * WeUI 分割线。
 */
@Composable
public fun WeDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline,
    )
}
