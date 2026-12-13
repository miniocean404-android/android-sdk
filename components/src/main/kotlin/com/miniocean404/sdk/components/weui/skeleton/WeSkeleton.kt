// Adapted from WeUI (Apache-2.0). Modified for Mini Tool.
@file:JvmName("SkeletonKt")

package com.miniocean404.sdk.components.weui.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * 骨架屏占位。
 */
public object WeSkeleton {
    @Composable
    public fun Circle(isActive: Boolean = true) {
        Box(
            modifier =
                Modifier
                    .size(100.dp)
                    .clip(CircleShape)
                    .background(BackgroundColor)
                    .shimmerLoading(isActive),
        )
    }

    @Composable
    public fun Square(isActive: Boolean = true) {
        Box(
            modifier =
                Modifier
                    .size(100.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(BackgroundColor)
                    .shimmerLoading(isActive),
        )
    }

    @Composable
    public fun Rectangle(isActive: Boolean = true) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(BackgroundColor)
                    .shimmerLoading(isActive),
        )
    }

    @Composable
    public fun RectangleLineLong(isActive: Boolean = true) {
        Box(
            modifier =
                Modifier
                    .size(width = 200.dp, height = 30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BackgroundColor)
                    .shimmerLoading(isActive),
        )
    }

    @Composable
    public fun RectangleLineShort(isActive: Boolean = true) {
        Box(
            modifier =
                Modifier
                    .size(width = 100.dp, height = 30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BackgroundColor)
                    .shimmerLoading(isActive),
        )
    }
}

private val BackgroundColor = Color.LightGray
