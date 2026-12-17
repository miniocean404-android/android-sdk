package com.miniocean404.sdk.components.avbox

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

// 卡片容器色令牌:取 surfaceBright(原 app theme 的 cardContainer,随组件库迁入,资源名/语义不变)
public val ColorScheme.cardContainer: Color
    get() = surfaceBright
