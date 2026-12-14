package com.miniocean404.sdk.player.ui.theme

import com.materialkolor.PaletteStyle
import com.miniocean404.sdk.player.ui.R

public object ThemeSource {
    public const val SYSTEM: Int = 0

    public const val CUSTOM: Int = 1
}

public object ThemeMode {
    public const val FOLLOW_SYSTEM: Int = 0
    public const val LIGHT: Int = 1
    public const val DARK: Int = 2
}

public data class ThemeConfig(
    public val source: Int,
    public val mode: Int,
    public val seedArgb: Int,
    public val style: PaletteStyle,
    public val pureBlack: Boolean,
)

private val SeedRedArgb: Int = 0xFFD02020.toInt()

internal val DefaultSeedArgb: Int = SeedRedArgb

internal val DefaultPaletteStyle: PaletteStyle = PaletteStyle.TonalSpot

internal val PresetSeeds: List<Pair<Int, Int>> =
    listOf(
        R.string.sdk_player_ui_theme_seed_red to SeedRedArgb,
        R.string.sdk_player_ui_theme_seed_orange to 0xFFE07A00.toInt(),
        R.string.sdk_player_ui_theme_seed_yellow to 0xFFB08000.toInt(),
        R.string.sdk_player_ui_theme_seed_green to 0xFF208040.toInt(),
        R.string.sdk_player_ui_theme_seed_cyan to 0xFF008080.toInt(),
        R.string.sdk_player_ui_theme_seed_blue to 0xFF1B6EF3.toInt(),
        R.string.sdk_player_ui_theme_seed_purple to 0xFF6750A4.toInt(),
        R.string.sdk_player_ui_theme_seed_pink to 0xFFB04080.toInt(),
    )

internal val PaletteStyles: List<Pair<PaletteStyle, Int>> =
    listOf(
        PaletteStyle.TonalSpot to R.string.sdk_player_ui_theme_style_tonal_spot,
        PaletteStyle.Vibrant to R.string.sdk_player_ui_theme_style_vibrant,
        PaletteStyle.Expressive to R.string.sdk_player_ui_theme_style_expressive,
        PaletteStyle.Neutral to R.string.sdk_player_ui_theme_style_neutral,
        PaletteStyle.Monochrome to R.string.sdk_player_ui_theme_style_monochrome,
        PaletteStyle.Fidelity to R.string.sdk_player_ui_theme_style_fidelity,
        PaletteStyle.Content to R.string.sdk_player_ui_theme_style_content,
        PaletteStyle.Rainbow to R.string.sdk_player_ui_theme_style_rainbow,
        PaletteStyle.FruitSalad to R.string.sdk_player_ui_theme_style_fruit_salad,
    )
