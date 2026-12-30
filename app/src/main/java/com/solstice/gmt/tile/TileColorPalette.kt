package com.solstice.gmt.tile

import android.content.Context
import androidx.annotation.ColorInt
import androidx.wear.protolayout.material3.ColorScheme
import androidx.wear.protolayout.material3.dynamicColorScheme
import androidx.wear.protolayout.material3.isDynamicColorSchemeEnabled
import androidx.wear.protolayout.types.LayoutColor

/**
 * Shared Material 3 color palette for both the Solstice GMT Tile and the Airport Picker Activity.
 *
 * Uses Wear OS ProtoLayout Material 3's official [dynamicColorScheme] resolver:
 * - When a system color theme is enabled (`dynamic_color_theme_enabled == 1`), all semantic roles
 *   automatically track the watch's active Material 3 dark dynamic palette.
 * - When no system color theme is selected ("No theme" or pre-M3 devices), falls back cleanly to
 *   [defaultMaterial3ColorScheme], derived directly from the Solstice GMT app icon
 *   (`ic_launcher_foreground.xml` / `ic_launcher_background.xml`):
 *   - Watermelon Red (#E64C4C): bright day band & GMT accent
 *   - Maritime Navy (#1C2A39): dark night band
 *   - Warm Lume (#E2DEC2): bezel pip highlight & secondary/tertiary text
 *   - Meridian Steel (#3A4556): borders & structural accents
 *   - Pinion Steel (#E2E6EC) & Pip White (#F1F2F4): crisp dial typography
 *   - Inner Dial Navy (#11161F) & Obsidian (#0B0E14): dark surfaces
 */
data class TileColorPalette(
    @get:ColorInt val primary: Int,
    @get:ColorInt val onPrimary: Int,
    @get:ColorInt val primaryContainer: Int,
    @get:ColorInt val onPrimaryContainer: Int,
    @get:ColorInt val secondary: Int,
    @get:ColorInt val onSecondary: Int,
    @get:ColorInt val secondaryContainer: Int,
    @get:ColorInt val onSecondaryContainer: Int,
    @get:ColorInt val tertiary: Int,
    @get:ColorInt val onTertiary: Int,
    @get:ColorInt val tertiaryContainer: Int,
    @get:ColorInt val onTertiaryContainer: Int,
    @get:ColorInt val surfaceContainerLow: Int,
    @get:ColorInt val surfaceContainer: Int,
    @get:ColorInt val surfaceContainerHigh: Int,
    @get:ColorInt val onSurface: Int,
    @get:ColorInt val onSurfaceVariant: Int,
    @get:ColorInt val outlineVariant: Int,
    val isDynamic: Boolean
) {
    companion object {
        /**
         * Fallback Material 3 dark ColorScheme built directly from the Solstice GMT app icon colors:
         * - primary / primaryContainer: Watermelon Red (#E64C4C) bright day band & darkened Watermelon CTA (#3C1C20)
         * - secondary / secondaryContainer: Lifted Navy-Steel (#8FA8C8) & exact Maritime Navy (#1C2A39) dark night band
         * - tertiary / tertiaryContainer: Exact Warm Lume (#E2DEC2) & Steel-Navy pill container (#243142)
         * - neutrals: Obsidian (#0B0E14), Inner Dial (#11161F), Meridian Steel (#3A4556), Pinion (#E2E6EC), Pip White (#F1F2F4)
         */
        fun defaultMaterial3ColorScheme(): ColorScheme = ColorScheme(
            primary = LayoutColor(0xFFE64C4C.toInt()),
            primaryDim = LayoutColor(0xFFC83E3E.toInt()),
            primaryContainer = LayoutColor(0xFF3C1C20.toInt()),
            onPrimary = LayoutColor(0xFFFFF5F5.toInt()),
            onPrimaryContainer = LayoutColor(0xFFFFDAD6.toInt()),
            secondary = LayoutColor(0xFF8FA8C8.toInt()),
            secondaryDim = LayoutColor(0xFF6F89AA.toInt()),
            secondaryContainer = LayoutColor(0xFF1C2A39.toInt()),
            onSecondary = LayoutColor(0xFF0B0E14.toInt()),
            onSecondaryContainer = LayoutColor(0xFFE2E6EC.toInt()),
            tertiary = LayoutColor(0xFFE2DEC2.toInt()),
            tertiaryDim = LayoutColor(0xFFC3BFA2.toInt()),
            tertiaryContainer = LayoutColor(0xFF243142.toInt()),
            onTertiary = LayoutColor(0xFF11161F.toInt()),
            onTertiaryContainer = LayoutColor(0xFFE2DEC2.toInt()),
            surfaceContainerLow = LayoutColor(0xFF0B0E14.toInt()),
            surfaceContainer = LayoutColor(0xFF11161F.toInt()),
            surfaceContainerHigh = LayoutColor(0xFF1C2A39.toInt()),
            onSurface = LayoutColor(0xFFF1F2F4.toInt()),
            onSurfaceVariant = LayoutColor(0xFFE2E6EC.toInt()),
            outline = LayoutColor(0xFF536175.toInt()),
            outlineVariant = LayoutColor(0xFF3A4556.toInt()),
            background = LayoutColor(0xFF000000.toInt()),
            onBackground = LayoutColor(0xFFF1F2F4.toInt())
        )

        fun resolve(context: Context): TileColorPalette {
            val fallback = defaultMaterial3ColorScheme()
            val dynamicActive = isDynamicColorSchemeEnabled(context)
            val scheme = dynamicColorScheme(context, fallback)
            return TileColorPalette(
                primary = scheme.primary.staticArgb,
                onPrimary = scheme.onPrimary.staticArgb,
                primaryContainer = scheme.primaryContainer.staticArgb,
                onPrimaryContainer = scheme.onPrimaryContainer.staticArgb,
                secondary = scheme.secondary.staticArgb,
                onSecondary = scheme.onSecondary.staticArgb,
                secondaryContainer = scheme.secondaryContainer.staticArgb,
                onSecondaryContainer = scheme.onSecondaryContainer.staticArgb,
                tertiary = scheme.tertiary.staticArgb,
                onTertiary = scheme.onTertiary.staticArgb,
                tertiaryContainer = scheme.tertiaryContainer.staticArgb,
                onTertiaryContainer = scheme.onTertiaryContainer.staticArgb,
                surfaceContainerLow = scheme.surfaceContainerLow.staticArgb,
                surfaceContainer = scheme.surfaceContainer.staticArgb,
                surfaceContainerHigh = scheme.surfaceContainerHigh.staticArgb,
                onSurface = scheme.onSurface.staticArgb,
                onSurfaceVariant = scheme.onSurfaceVariant.staticArgb,
                outlineVariant = scheme.outlineVariant.staticArgb,
                isDynamic = dynamicActive
            )
        }
    }
}
