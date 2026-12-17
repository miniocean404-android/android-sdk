package com.miniocean404.sdk.components.tool

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.miniocean404.sdk.components.mini.MiniTheme

@Composable
public fun FloatingCircleAction(
    modifier: Modifier,
    tag: String,
    description: String,
    surface: Color,
    border: Color,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Spacer(
            Modifier
                .size(44.dp)
                .dropShadow(CircleShape, MiniTheme.floatingShadows.control)
                .clip(CircleShape)
                .background(surface)
                .border(0.7.dp, border, CircleShape)
                .indication(interactions, LocalIndication.current),
        )
        Box(
            Modifier
                .matchParentSize()
                .clip(CircleShape)
                .testTag(tag)
                .clickable(
                    interactionSource = interactions,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) { icon() }
    }
}
