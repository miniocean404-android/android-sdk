package com.miniocean404.sdk.components.tool

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf

/** 工具进入子页面时置为 false，返回根页面或离开工具时置回 true，供宿主协调导航手势。 */
public val LocalToolAtRoot: ProvidableCompositionLocal<MutableState<Boolean>> =
    compositionLocalOf { mutableStateOf(true) }
