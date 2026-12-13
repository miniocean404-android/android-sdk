// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
package com.miniocean404.sdk.components.weui.checkbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miniocean404.sdk.components.R
import com.miniocean404.sdk.components.weui.divider.WeDivider
import com.miniocean404.sdk.components.weui.utils.clickableWithoutRipple

/**
 * WeUI 复选框。
 */
@Composable
public fun WeCheckbox(
    modifier: Modifier = Modifier,
    label: String? = null,
    checked: Boolean = false,
    enabled: Boolean = true,
    contentDescription: String? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    onChange: ((checked: Boolean) -> Unit)? = null,
) {
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(10.dp))
                .semantics {
                    role = Role.Checkbox
                    toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                    if (contentDescription != null) this.contentDescription = contentDescription
                }.clickableWithoutRipple(enabled) {
                    val next = !checked
                    onChange?.invoke(next)
                    onCheckedChange?.invoke(next)
                }.then(
                    if (label != null) {
                        Modifier.padding(vertical = 16.dp)
                    } else {
                        Modifier.padding(12.dp)
                    },
                ).alpha(if (enabled) 1f else 0.1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(50))
                .border(
                    width = if (checked) Dp.Unspecified else 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(50),
                ).background(if (checked) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.sdk_components_weui_ic_check),
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = if (checked) Color.White else Color.Transparent,
            )
        }
        if (label != null) {
            Spacer(Modifier.width(16.dp))
            Column {
                Text(text = label, color = MaterialTheme.colorScheme.onPrimary, fontSize = 17.sp)
                WeDivider(Modifier.offset(y = 16.dp))
            }
        }
    }
}
