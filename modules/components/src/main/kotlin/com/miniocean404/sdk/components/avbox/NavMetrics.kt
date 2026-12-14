package com.miniocean404.sdk.components.avbox

public object NavMetrics {
    public const val MARGIN_DP: Int = 12

    public const val BAR_CROSS_DP: Int = 64

    public const val SLOT_MAIN_DP: Int = 56

    public const val FLOATING_OVERLAY_DP: Int = BAR_CROSS_DP + MARGIN_DP

    public const val SURFACE_RAIL_WIDTH_DP: Int = 80

    public const val BAND_EXTENT_DP: Int = FLOATING_OVERLAY_DP + GLASS_BACKDROP_BAND_MARGIN_DP

    public fun actionSlotFor(tabCount: Int): Int = tabCount / 2

    public fun slotIndexOfTab(
        tab: Int,
        actionSlot: Int?,
    ): Int = if (actionSlot != null && tab >= actionSlot) tab + 1 else tab

    public fun tabIndexOfSlot(
        slot: Int,
        actionSlot: Int?,
    ): Int = if (actionSlot != null && slot > actionSlot) slot - 1 else slot

    public fun reserveDp(
        glassEnabled: Boolean,
        axis: NavAxis,
    ): Int =
        when {
            axis == NavAxis.Vertical -> if (glassEnabled) FLOATING_OVERLAY_DP else SURFACE_RAIL_WIDTH_DP
            glassEnabled -> FLOATING_OVERLAY_DP
            else -> 0
        }
}
