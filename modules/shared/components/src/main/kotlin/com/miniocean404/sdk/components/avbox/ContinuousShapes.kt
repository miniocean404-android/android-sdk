package com.miniocean404.sdk.components.avbox

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.unit.dp
import com.kyant.capsule.ContinuousRoundedRectangle

/**
 * 全局连续圆角(continuous corner)形状表:弹层、对话框、菜单、播放器面板共用,
 * 保证圆角曲率风格一致。数值为设计定值,勿就地调整。
 */

public val ContinuousSheetTop: ContinuousRoundedRectangle =
    ContinuousRoundedRectangle(
        topStart = CornerSize(36.dp),
        topEnd = CornerSize(36.dp),
        bottomEnd = CornerSize(0.dp),
        bottomStart = CornerSize(0.dp),
    )

public val ContinuousSheetStart: ContinuousRoundedRectangle =
    ContinuousRoundedRectangle(
        topStart = CornerSize(36.dp),
        topEnd = CornerSize(0.dp),
        bottomEnd = CornerSize(0.dp),
        bottomStart = CornerSize(36.dp),
    )

public val ContinuousDialog: ContinuousRoundedRectangle = ContinuousRoundedRectangle(32.dp)

public val ContinuousMenuContainer: ContinuousRoundedRectangle = ContinuousRoundedRectangle(22.dp)

public val ContinuousMenuItem: ContinuousRoundedRectangle = ContinuousRoundedRectangle(18.dp)

public val ContinuousPlayerPanel: ContinuousRoundedRectangle = ContinuousRoundedRectangle(32.dp)
