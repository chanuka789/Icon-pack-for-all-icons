package com.iconpackforall.app

import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.ColorHarmony
import com.iconpackforall.app.engine.CuratedPalettes
import com.iconpackforall.app.engine.DynamicPaletteTokens
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.StyleVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorHarmonyTest {

    @Test
    fun contrastGuardianFixesLowContrastPairs() {
        val paleYellow = 0xFFFFF59D.toInt()
        val white = 0xFFFFFFFF.toInt()
        val fixedOnLight = ColorHarmony.ensureReadableForeground(paleYellow, white, minRatio = 4.5)
        assertTrue(
            "Expected contrast >= 4.5 on white, got ${ColorHarmony.contrastRatio(fixedOnLight, white)}",
            ColorHarmony.contrastRatio(fixedOnLight, white) >= 4.5
        )

        val darkSlate = 0xFF1A1C22.toInt()
        val oledBlack = 0xFF090B10.toInt()
        val fixedOnDark = ColorHarmony.ensureReadableForeground(darkSlate, oledBlack, minRatio = 4.5)
        assertTrue(
            "Expected contrast >= 4.5 on OLED black, got ${ColorHarmony.contrastRatio(fixedOnDark, oledBlack)}",
            ColorHarmony.contrastRatio(fixedOnDark, oledBlack) >= 4.5
        )
    }

    @Test
    fun googleFourColorMappingMatchesBrandHues() {
        assertEquals(CuratedPalettes.GOOGLE_RED, ColorHarmony.pickGoogleColor("com.red.app", 0xFFE53935.toInt()))
        assertEquals(CuratedPalettes.GOOGLE_YELLOW, ColorHarmony.pickGoogleColor("com.yellow.app", 0xFFFDD835.toInt()))
        assertEquals(CuratedPalettes.GOOGLE_GREEN, ColorHarmony.pickGoogleColor("com.green.app", 0xFF43A047.toInt()))
        assertEquals(CuratedPalettes.GOOGLE_BLUE, ColorHarmony.pickGoogleColor("com.blue.app", 0xFF1E88E5.toInt()))

        // Neutral gray falls back deterministically to one of the 4 Google colors
        val neutralPick = ColorHarmony.pickGoogleColor("com.neutral.notes", 0xFF808080.toInt())
        assertTrue(CuratedPalettes.googleFourColors.contains(neutralPick))
    }

    @Test
    fun autoDayNightSwitchesLightThemeToOledAtNight() {
        val dayConfig = IconThemeConfig(
            colorMode = AutoColorMode.AUTO_APP_DOMINANT,
            variant = StyleVariant.TONAL_CONTAINER,
            autoDayNightSync = true,
            nightColorMode = AutoColorMode.DARK_OLED
        )

        val effectiveDay = ColorHarmony.resolveEffectiveTheme(dayConfig, isSystemDark = false)
        assertEquals(AutoColorMode.AUTO_APP_DOMINANT, effectiveDay.colorMode)

        val effectiveNight = ColorHarmony.resolveEffectiveTheme(dayConfig, isSystemDark = true)
        assertEquals(AutoColorMode.DARK_OLED, effectiveNight.colorMode)
        assertTrue(effectiveNight.enableGlow)

        val disabledSync = dayConfig.copy(autoDayNightSync = false)
        assertEquals(
            AutoColorMode.AUTO_APP_DOMINANT,
            ColorHarmony.resolveEffectiveTheme(disabledSync, isSystemDark = true).colorMode
        )
    }

    @Test
    fun allFiveColorModesResolveDistinctReadableColors() {
        val tokens = DynamicPaletteTokens()
        for (mode in AutoColorMode.entries) {
            val cfg = IconThemeConfig(
                colorMode = mode,
                variant = when (mode) {
                    AutoColorMode.GOOGLE_COLORS -> StyleVariant.GOOGLE_TONAL
                    AutoColorMode.DARK_OLED -> StyleVariant.OLED_BRAND_GLOW
                    else -> StyleVariant.TONAL_CONTAINER
                },
                autoContrastGuard = true,
                autoDayNightSync = false
            )
            val resolved = ColorHarmony.resolveColors(
                packageName = "com.example.demo",
                dominantBrandColor = 0xFF2563EB.toInt(),
                config = cfg,
                dynamicTokens = tokens,
                isSystemDark = false
            )
            val ratio = ColorHarmony.contrastRatio(resolved.foregroundTint, resolved.backgroundStart)
            assertTrue("Mode $mode failed readability check: contrast=$ratio", ratio >= 3.5)

            val inverted = ColorHarmony.resolveColors(
                packageName = "com.example.demo",
                dominantBrandColor = 0xFF2563EB.toInt(),
                config = cfg,
                dynamicTokens = tokens,
                isSystemDark = false,
                invertContrast = true
            )
            assertNotEquals(resolved.backgroundStart, inverted.backgroundStart)
        }
    }
}
