package com.iconpackforall.app.engine

import kotlinx.serialization.Serializable

@Serializable
enum class AutoColorMode(val displayName: String, val subtitle: String) {
    AUTO_APP_DOMINANT("Auto App Color", "Extracts each app's real brand color"),
    GOOGLE_COLORS("Google Colors", "4-color Google Blue, Red, Yellow & Green"),
    MATERIAL_YOU("Material You", "Syncs with your wallpaper dynamic palette"),
    CUSTOM_COLORS("Custom Colors", "Your chosen solid or gradient palette"),
    DARK_OLED("Dark OLED", "Deep black canvas with glowing accents")
}

@Serializable
enum class StyleVariant(val displayName: String) {
    TONAL_CONTAINER("Tonal Pastel"),
    VIBRANT_FILLED("Vibrant Fill"),
    GOOGLE_SWEEP("4-Color Sweep"),
    GOOGLE_RING("4-Color Ring"),
    GOOGLE_TONAL("Google Tonal"),
    OLED_BRAND_GLOW("Brand Glow"),
    OLED_ACCENT_GLOW("Accent Glow")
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
    FLAT("Clean Flat"),
    FROSTED_GLASS("Frosted Glass"),
    SOFT_3D_EMBOSSED("Soft 3D"),
    OUTLINE_RING("Outline Ring")
}

@Serializable
enum class ForegroundExtractionMode(val displayName: String, val description: String) {
    AUTO_SMART("Auto Smart", "Uses monochrome/adaptive glyph & strips legacy boxes"),
    MONOCHROME_GLYPH("Monochrome Tint", "Clean tinted silhouette for maximum uniformity"),
    EDGE_OUTLINE("Edge Outline", "Extracts crisp line-art edges from complex/game icons"),
    ORIGINAL_FOREGROUND("Original Color", "Keeps the real app's original colors on themed container"),
    MONOGRAM_LETTER("Monogram Letter", "Clean bold initial letter fallback for busy icons")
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
    REAL_APP_ICON("Real App Icon"),
    DYNAMIC_CALENDAR("Live Calendar"),
    BUILTIN_SYMBOL("Symbol"),
    EMOJI_OR_TEXT("Emoji / Text"),
    GALLERY_PHOTO("Photo")
}

@Serializable
enum class PreviewWallpaper(val displayName: String) {
    LIGHT_PASTEL("Light Pastel"),
    DARK_AURORA("Dark Aurora"),
    OCEAN_GRADIENT("Ocean Wave"),
    OLED_BLACK("Pure OLED")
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
    val emojiOrText: String = "★",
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
)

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
    val savedRecipes: List<IconEditorRecipe> = emptyList()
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
            name = "One UI Tonal",
            description = "Auto app brand colors in soft squircles",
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
            name = "Google 4-Color",
            description = "Signature Google Blue/Red/Yellow/Green sweep",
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
            name = "Pixel Material You",
            description = "Wallpaper-synced adaptive tonal icons",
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
            name = "OLED Neon Glow",
            description = "True black tiles with glowing brand glyphs",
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
            name = "Frosted Glass",
            description = "Translucent glass tiles with specular edge",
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
            name = "Nothing Mono",
            description = "High-contrast monochrome outline rings",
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
            name = "Pastel Macaron",
            description = "Soft lavender-to-peach gradient custom pack",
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
        )
    )

    val quickSwatches: List<Int> = listOf(
        GOOGLE_BLUE, GOOGLE_RED, GOOGLE_YELLOW, GOOGLE_GREEN,
        0xFF6366F1.toInt(), 0xFF8B5CF6.toInt(), 0xFFEC4899.toInt(), 0xFFF97316.toInt(),
        0xFF14B8A6.toInt(), 0xFF0EA5E9.toInt(), 0xFF10B981.toInt(), 0xFF84CC16.toInt(),
        0xFF090B10.toInt(), 0xFF1F2937.toInt(), 0xFFE5E7EB.toInt(), 0xFFFFFFFF.toInt()
    )
}
