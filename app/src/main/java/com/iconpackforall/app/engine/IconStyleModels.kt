package com.iconpackforall.app.engine

import kotlinx.serialization.Serializable

@Serializable
enum class AutoColorMode(val displayName: String, val subtitle: String) {
    AUTO_APP_DOMINANT("App colors", "Every icon keeps its app's own brand color"),
    GOOGLE_COLORS("Google", "Blue, red, yellow and green across the pack"),
    MATERIAL_YOU("Wallpaper", "Follows the colors of your wallpaper"),
    CUSTOM_COLORS("Custom", "Colors you choose, the same on every icon"),
    DARK_OLED("OLED", "Black tiles with glowing symbols")
}

@Serializable
enum class StyleVariant(val displayName: String) {
    TONAL_CONTAINER("Soft"),
    VIBRANT_FILLED("Bold"),
    GOOGLE_SWEEP("Sweep"),
    GOOGLE_RING("Ring"),
    GOOGLE_TONAL("Tonal"),
    OLED_BRAND_GLOW("App colors"),
    OLED_ACCENT_GLOW("One color")
}

@Serializable
enum class IconShape(val displayName: String) {
    SQUIRCLE("Squircle"),
    CIRCLE("Circle"),
    ROUNDED_SQUARE("Rounded"),
    TEARDROP("Teardrop"),
    HEXAGON("Hexagon")
}

@Serializable
enum class IconFinish(val displayName: String) {
    FLAT("Flat"),
    FROSTED_GLASS("Glass"),
    SOFT_3D_EMBOSSED("Raised"),
    OUTLINE_RING("Outline")
}

@Serializable
enum class ForegroundExtractionMode(val displayName: String, val description: String) {
    AUTO_SMART("Automatic", "One color where the logo stays clear, original artwork where it would not"),
    MONOCHROME_GLYPH("One color", "Always a clean single-color symbol"),
    EDGE_OUTLINE("Line art", "Draws only the edges, good for games"),
    ORIGINAL_FOREGROUND("Original", "Keeps the app's own artwork on your background"),
    MONOGRAM_LETTER("Letter", "The first letter of the app name")
}

@Serializable
enum class BackgroundFillMode(val displayName: String) {
    SOLID("Solid"),
    LINEAR_GRADIENT("Linear"),
    RADIAL_GRADIENT("Radial"),
    TRANSPARENT("None")
}

@Serializable
enum class ForegroundSourceType(val displayName: String) {
    REAL_APP_ICON("App icon"),
    DYNAMIC_CALENDAR("Calendar"),
    BUILTIN_SYMBOL("Symbol"),
    EMOJI_OR_TEXT("Text"),
    GALLERY_PHOTO("Photo")
}

@Serializable
enum class PreviewWallpaper(val displayName: String) {
    LIGHT_PASTEL("Morning"),
    DARK_AURORA("Night"),
    OCEAN_GRADIENT("Sea"),
    OLED_BLACK("Black")
}

@Serializable
enum class AppUiThemeMode(val displayName: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

/**
 * Global auto-generation icon pack configuration applied across all installed apps.
 */
@Serializable
data class IconThemeConfig(
    val colorMode: AutoColorMode = AutoColorMode.AUTO_APP_DOMINANT,
    val variant: StyleVariant = StyleVariant.TONAL_CONTAINER,
    val shape: IconShape = IconShape.SQUIRCLE,
    val finish: IconFinish = IconFinish.FLAT,
    val extractionMode: ForegroundExtractionMode = ForegroundExtractionMode.AUTO_SMART,
    val bgFillMode: BackgroundFillMode = BackgroundFillMode.SOLID,
    val customBgColor: Int = 0xFF1A73E8.toInt(),
    val customBgGradientEnd: Int = 0xFF7C3AED.toInt(),
    val gradientAngleDeg: Float = 45f,
    val customFgColor: Int = 0xFFFFFFFF.toInt(),
    val fgScale: Float = 0.72f,
    val enableGlow: Boolean = false,
    val enableBorder: Boolean = true,
    // Universal "All Icons" compatibility features
    val stripLegacyBackground: Boolean = true,
    val opticalNormalize: Boolean = true,
    val autoContrastGuard: Boolean = true,
    // Day/Night automatic switching (follows Android system Dark Mode)
    val autoDayNightSync: Boolean = true,
    val nightColorMode: AutoColorMode = AutoColorMode.DARK_OLED,
    val nightVariant: StyleVariant = StyleVariant.OLED_BRAND_GLOW
)

/**
 * Per-app micro-override that persists even when the user switches global color themes.
 */
@Serializable
data class PerAppOverride(
    val packageName: String,
    val extractionMode: ForegroundExtractionMode? = null,
    val invertContrast: Boolean = false,
    val scaleBoost: Float = 1.0f,
    val useDynamicCalendar: Boolean = false,
    val customSymbolId: String? = null
)

/**
 * Full custom recipe for an individual icon created or customized in the Icon Editor.
 */
@Serializable
data class IconEditorRecipe(
    val targetPackageName: String = "",
    val targetActivityName: String = "",
    val label: String = "Custom Icon",
    val sourceType: ForegroundSourceType = ForegroundSourceType.REAL_APP_ICON,
    val symbolId: String = "folder",
    val emojiOrText: String = "Aa",
    val photoUriString: String? = null,
    val colorMode: AutoColorMode = AutoColorMode.CUSTOM_COLORS,
    val variant: StyleVariant = StyleVariant.TONAL_CONTAINER,
    val shape: IconShape = IconShape.SQUIRCLE,
    val finish: IconFinish = IconFinish.FLAT,
    val extractionMode: ForegroundExtractionMode = ForegroundExtractionMode.AUTO_SMART,
    val bgFillMode: BackgroundFillMode = BackgroundFillMode.LINEAR_GRADIENT,
    val bgColor: Int = 0xFF4285F4.toInt(),
    val bgGradientEnd: Int = 0xFF34A853.toInt(),
    val gradientAngleDeg: Float = 45f,
    val fgColor: Int = 0xFFFFFFFF.toInt(),
    val fgScale: Float = 0.72f,
    val enableGlow: Boolean = false,
    val enableBorder: Boolean = true,
    val stripLegacyBackground: Boolean = true,
    val opticalNormalize: Boolean = true,
    val autoContrastGuard: Boolean = true,
    val invertContrast: Boolean = false
) {
    /** The colour/shape half of this recipe, in the form the renderer understands. */
    fun toThemeConfig(): IconThemeConfig = IconThemeConfig(
        colorMode = colorMode,
        variant = variant,
        shape = shape,
        finish = finish,
        extractionMode = extractionMode,
        bgFillMode = bgFillMode,
        customBgColor = bgColor,
        customBgGradientEnd = bgGradientEnd,
        gradientAngleDeg = gradientAngleDeg,
        customFgColor = fgColor,
        fgScale = fgScale,
        enableGlow = enableGlow,
        enableBorder = enableBorder,
        stripLegacyBackground = stripLegacyBackground,
        opticalNormalize = opticalNormalize,
        autoContrastGuard = autoContrastGuard,
        autoDayNightSync = false
    )

    companion object {
        /**
         * Builds an editable recipe that looks exactly like what the pack currently shows for an app,
         * including its per-app override and the look Day/Night sync resolves to right now.
         */
        fun fromTheme(
            config: IconThemeConfig,
            isSystemDark: Boolean,
            targetPackageName: String,
            targetActivityName: String,
            label: String,
            override: PerAppOverride? = null,
            symbolId: String? = null,
            isCalendar: Boolean = false
        ): IconEditorRecipe {
            val effective = ColorHarmony.resolveEffectiveTheme(config, isSystemDark)
            val symbol = override?.customSymbolId ?: symbolId
            return IconEditorRecipe(
                targetPackageName = targetPackageName,
                targetActivityName = targetActivityName,
                label = label,
                sourceType = when {
                    override?.customSymbolId != null -> ForegroundSourceType.BUILTIN_SYMBOL
                    isCalendar || override?.useDynamicCalendar == true -> ForegroundSourceType.DYNAMIC_CALENDAR
                    symbolId != null -> ForegroundSourceType.BUILTIN_SYMBOL
                    else -> ForegroundSourceType.REAL_APP_ICON
                },
                symbolId = symbol ?: "folder",
                colorMode = effective.colorMode,
                variant = effective.variant,
                shape = effective.shape,
                finish = effective.finish,
                extractionMode = override?.extractionMode ?: effective.extractionMode,
                bgFillMode = effective.bgFillMode,
                bgColor = effective.customBgColor,
                bgGradientEnd = effective.customBgGradientEnd,
                gradientAngleDeg = effective.gradientAngleDeg,
                fgColor = effective.customFgColor,
                fgScale = (effective.fgScale * (override?.scaleBoost ?: 1f)).coerceIn(0.45f, 0.98f),
                enableGlow = effective.enableGlow,
                enableBorder = effective.enableBorder,
                stripLegacyBackground = effective.stripLegacyBackground,
                opticalNormalize = effective.opticalNormalize,
                autoContrastGuard = effective.autoContrastGuard,
                invertContrast = override?.invertContrast == true
            )
        }
    }
}

/**
 * Dynamic Material You palette snapshot passed from Android runtime into the pure renderer.
 */
data class DynamicPaletteTokens(
    val primary: Int = 0xFF1A73E8.toInt(),
    val onPrimary: Int = 0xFFFFFFFF.toInt(),
    val primaryContainer: Int = 0xFFD3E3FD.toInt(),
    val onPrimaryContainer: Int = 0xFF041E49.toInt(),
    val secondaryContainer: Int = 0xFFC2E7FF.toInt(),
    val onSecondaryContainer: Int = 0xFF001D35.toInt(),
    val surfaceContainerHigh: Int = 0xFFE9EEF6.toInt(),
    val onSurface: Int = 0xFF1F1F1F.toInt()
)

data class CuratedPreset(
    val id: String,
    val name: String,
    val description: String,
    val previewSwatches: List<Int>,
    val config: IconThemeConfig
)

/**
 * Offline `.ipfa` backup / share bundle format.
 */
@Serializable
data class ThemeRecipeBundle(
    val formatVersion: Int = 1,
    val appName: String = "Icon Pack For All Icons",
    val exportedAtEpochMs: Long = 0L,
    val activeTheme: IconThemeConfig,
    val perAppOverrides: List<PerAppOverride> = emptyList(),
    val savedRecipes: List<IconEditorRecipe> = emptyList(),
    val savedPresets: List<SavedPresetRecipe> = emptyList()
)

/** A named look from the library, as stored inside a backup file. */
@Serializable
data class SavedPresetRecipe(
    val name: String,
    val config: IconThemeConfig
)

object CuratedPalettes {
    const val GOOGLE_BLUE = 0xFF4285F4.toInt()
    const val GOOGLE_RED = 0xFFEA4335.toInt()
    const val GOOGLE_YELLOW = 0xFFFBBC05.toInt()
    const val GOOGLE_GREEN = 0xFF34A853.toInt()

    val googleFourColors = intArrayOf(GOOGLE_BLUE, GOOGLE_RED, GOOGLE_YELLOW, GOOGLE_GREEN)

    val presets: List<CuratedPreset> = listOf(
        CuratedPreset(
            id = "one_ui_tonal",
            name = "Soft brand",
            description = "App colors on soft squircles",
            previewSwatches = listOf(0xFFE3F2FD.toInt(), 0xFF1976D2.toInt(), 0xFFE8F5E9.toInt(), 0xFF2E7D32.toInt()),
            config = IconThemeConfig(
                colorMode = AutoColorMode.AUTO_APP_DOMINANT,
                variant = StyleVariant.TONAL_CONTAINER,
                shape = IconShape.SQUIRCLE,
                finish = IconFinish.FLAT
            )
        ),
        CuratedPreset(
            id = "google_4color",
            name = "Four color",
            description = "Four-color sweep on raised circles",
            previewSwatches = listOf(GOOGLE_BLUE, GOOGLE_RED, GOOGLE_YELLOW, GOOGLE_GREEN),
            config = IconThemeConfig(
                colorMode = AutoColorMode.GOOGLE_COLORS,
                variant = StyleVariant.GOOGLE_SWEEP,
                shape = IconShape.CIRCLE,
                finish = IconFinish.SOFT_3D_EMBOSSED
            )
        ),
        CuratedPreset(
            id = "pixel_material_you",
            name = "Wallpaper match",
            description = "Follows your wallpaper",
            previewSwatches = listOf(0xFFD3E3FD.toInt(), 0xFF0B57D0.toInt(), 0xFFC2E7FF.toInt(), 0xFF004A77.toInt()),
            config = IconThemeConfig(
                colorMode = AutoColorMode.MATERIAL_YOU,
                variant = StyleVariant.TONAL_CONTAINER,
                shape = IconShape.CIRCLE,
                finish = IconFinish.FLAT
            )
        ),
        CuratedPreset(
            id = "oled_neon",
            name = "Neon night",
            description = "Black tiles, glowing symbols",
            previewSwatches = listOf(0xFF090B10.toInt(), 0xFF38BDF8.toInt(), 0xFFF43F5E.toInt(), 0xFF4ADE80.toInt()),
            config = IconThemeConfig(
                colorMode = AutoColorMode.DARK_OLED,
                variant = StyleVariant.OLED_BRAND_GLOW,
                shape = IconShape.SQUIRCLE,
                finish = IconFinish.FLAT,
                enableGlow = true,
                enableBorder = true,
                autoDayNightSync = false
            )
        ),
        CuratedPreset(
            id = "frosted_glass",
            name = "Stained glass",
            description = "Bold app colors under glass",
            previewSwatches = listOf(0xFFE0E7FF.toInt(), 0xFF6366F1.toInt(), 0xFFFCE7F3.toInt(), 0xFFEC4899.toInt()),
            config = IconThemeConfig(
                colorMode = AutoColorMode.AUTO_APP_DOMINANT,
                variant = StyleVariant.VIBRANT_FILLED,
                shape = IconShape.SQUIRCLE,
                finish = IconFinish.FROSTED_GLASS,
                enableBorder = true
            )
        ),
        CuratedPreset(
            id = "nothing_mono",
            name = "Mono ring",
            description = "Black and white, ringed",
            previewSwatches = listOf(0xFF111111.toInt(), 0xFFFFFFFF.toInt(), 0xFFD71921.toInt(), 0xFF2B2B2B.toInt()),
            config = IconThemeConfig(
                colorMode = AutoColorMode.CUSTOM_COLORS,
                variant = StyleVariant.TONAL_CONTAINER,
                shape = IconShape.CIRCLE,
                finish = IconFinish.OUTLINE_RING,
                extractionMode = ForegroundExtractionMode.MONOCHROME_GLYPH,
                customBgColor = 0xFF141414.toInt(),
                customFgColor = 0xFFF5F5F5.toInt(),
                autoDayNightSync = false
            )
        ),
        CuratedPreset(
            id = "pastel_macaron",
            name = "Macaron",
            description = "Lavender to peach",
            previewSwatches = listOf(0xFFF3E8FF.toInt(), 0xFFFFE4E6.toInt(), 0xFF7E22CE.toInt(), 0xFFBE185D.toInt()),
            config = IconThemeConfig(
                colorMode = AutoColorMode.CUSTOM_COLORS,
                shape = IconShape.ROUNDED_SQUARE,
                finish = IconFinish.SOFT_3D_EMBOSSED,
                bgFillMode = BackgroundFillMode.LINEAR_GRADIENT,
                customBgColor = 0xFFF3E8FF.toInt(),
                customBgGradientEnd = 0xFFFFE4E6.toInt(),
                customFgColor = 0xFF581C87.toInt(),
                autoDayNightSync = false
            )
        ),
        CuratedPreset(
            id = "enamel_sign",
            name = "Enamel sign",
            description = "Bottle green with a cream symbol",
            previewSwatches = listOf(0xFF0A5C42.toInt(), 0xFFFFF4DC.toInt()),
            config = IconThemeConfig(
                colorMode = AutoColorMode.CUSTOM_COLORS,
                shape = IconShape.ROUNDED_SQUARE,
                finish = IconFinish.SOFT_3D_EMBOSSED,
                extractionMode = ForegroundExtractionMode.MONOCHROME_GLYPH,
                customBgColor = 0xFF0A5C42.toInt(),
                customFgColor = 0xFFFFF4DC.toInt(),
                autoDayNightSync = false
            )
        ),
        CuratedPreset(
            id = "blueprint",
            name = "Blueprint",
            description = "White line art on drafting blue",
            previewSwatches = listOf(0xFF1E4FA3.toInt(), 0xFFEAF2FF.toInt()),
            config = IconThemeConfig(
                colorMode = AutoColorMode.CUSTOM_COLORS,
                shape = IconShape.SQUIRCLE,
                finish = IconFinish.FLAT,
                extractionMode = ForegroundExtractionMode.EDGE_OUTLINE,
                customBgColor = 0xFF1E4FA3.toInt(),
                customFgColor = 0xFFEAF2FF.toInt(),
                autoDayNightSync = false
            )
        ),
        CuratedPreset(
            id = "original_tiles",
            name = "Original art",
            description = "Real logos, one matching shape",
            previewSwatches = listOf(0xFFE8F1EC.toInt(), 0xFF0E1F18.toInt()),
            config = IconThemeConfig(
                colorMode = AutoColorMode.AUTO_APP_DOMINANT,
                shape = IconShape.CIRCLE,
                extractionMode = ForegroundExtractionMode.ORIGINAL_FOREGROUND,
                autoDayNightSync = false
            )
        )
    )

    /** A random look that is still usable: related hues, readable symbol, shape and finish that go together. */
    fun shuffled(random: kotlin.random.Random = kotlin.random.Random.Default): IconThemeConfig {
        val hue = random.nextFloat() * 360f
        val deep = random.nextBoolean()
        val sat = 0.45f + random.nextFloat() * 0.4f
        val start = ColorHarmony.fromHsl(hue, sat, if (deep) 0.26f else 0.88f)
        val end = ColorHarmony.fromHsl(hue + listOf(24f, 40f, -30f).random(random), sat, if (deep) 0.38f else 0.80f)
        val symbol = ColorHarmony.fromHsl(
            hue + listOf(0f, 180f, 150f).random(random), 0.75f, if (deep) 0.88f else 0.26f
        )
        return IconThemeConfig(
            colorMode = AutoColorMode.CUSTOM_COLORS,
            shape = IconShape.entries.random(random),
            finish = IconFinish.entries.random(random),
            extractionMode = listOf(
                ForegroundExtractionMode.AUTO_SMART,
                ForegroundExtractionMode.MONOCHROME_GLYPH,
                ForegroundExtractionMode.EDGE_OUTLINE
            ).random(random),
            bgFillMode = listOf(
                BackgroundFillMode.SOLID, BackgroundFillMode.LINEAR_GRADIENT, BackgroundFillMode.RADIAL_GRADIENT
            ).random(random),
            customBgColor = start,
            customBgGradientEnd = end,
            customFgColor = symbol,
            autoDayNightSync = false
        )
    }

    val quickSwatches: List<Int> = listOf(
        GOOGLE_BLUE, GOOGLE_RED, GOOGLE_YELLOW, GOOGLE_GREEN,
        0xFF6366F1.toInt(), 0xFF8B5CF6.toInt(), 0xFFEC4899.toInt(), 0xFFF97316.toInt(),
        0xFF14B8A6.toInt(), 0xFF0EA5E9.toInt(), 0xFF10B981.toInt(), 0xFF84CC16.toInt(),
        0xFF090B10.toInt(), 0xFF1F2937.toInt(), 0xFFE5E7EB.toInt(), 0xFFFFFFFF.toInt()
    )
}
