package com.iconpackforall.app.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Pure JVM-safe ARGB color math, WCAG contrast guardian, tonal container derivation,
 * Google 4-color assignment, and automatic Day/Night theme resolution.
 */
object ColorHarmony {

    data class ResolvedIconColors(
        val backgroundStart: Int,
        val backgroundEnd: Int,
        val foregroundTint: Int,
        val borderColor: Int,
        val glowColor: Int,
        val useGoogleSweepForeground: Boolean = false,
        val useGoogleRingFrame: Boolean = false
    )

    fun red(argb: Int): Int = (argb ushr 16) and 0xFF
    fun green(argb: Int): Int = (argb ushr 8) and 0xFF
    fun blue(argb: Int): Int = argb and 0xFF
    fun alpha(argb: Int): Int = (argb ushr 24) and 0xFF

    fun argb(a: Int, r: Int, g: Int, b: Int): Int {
        return ((a.coerceIn(0, 255)) shl 24) or
            ((r.coerceIn(0, 255)) shl 16) or
            ((g.coerceIn(0, 255)) shl 8) or
            (b.coerceIn(0, 255))
    }

    fun withAlpha(color: Int, alpha: Int): Int {
        return (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
    }

    fun blend(colorA: Int, colorB: Int, ratio: Float): Int {
        val t = ratio.coerceIn(0f, 1f)
        val inv = 1f - t
        return argb(
            (alpha(colorA) * inv + alpha(colorB) * t).toInt(),
            (red(colorA) * inv + red(colorB) * t).toInt(),
            (green(colorA) * inv + green(colorB) * t).toInt(),
            (blue(colorA) * inv + blue(colorB) * t).toInt()
        )
    }

    /**
     * Converts an ARGB color to HSL [hue (0..360), saturation (0..1), lightness (0..1)].
     */
    fun toHsl(color: Int): FloatArray {
        val r = red(color) / 255f
        val g = green(color) / 255f
        val b = blue(color) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f
        val s = if (delta == 0f) 0f else delta / (1f - abs(2f * l - 1f))
        val h = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        return floatArrayOf((h + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun fromHsl(h: Float, s: Float, l: Float, a: Int = 255): Int {
        val hue = ((h % 360f) + 360f) % 360f
        val sat = s.coerceIn(0f, 1f)
        val light = l.coerceIn(0f, 1f)
        val c = (1f - abs(2f * light - 1f)) * sat
        val x = c * (1f - abs((hue / 60f) % 2f - 1f))
        val m = light - c / 2f
        val (r1, g1, b1) = when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return argb(
            a,
            ((r1 + m) * 255f).toInt(),
            ((g1 + m) * 255f).toInt(),
            ((b1 + m) * 255f).toInt()
        )
    }

    /**
     * Computes WCAG 2.1 relative luminance in range [0.0, 1.0].
     */
    fun relativeLuminance(color: Int): Double {
        fun linearize(channel: Int): Double {
            val v = channel / 255.0
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(red(color)) +
            0.7152 * linearize(green(color)) +
            0.0722 * linearize(blue(color))
    }

    /**
     * Computes WCAG contrast ratio between two opaque colors (1.0 to 21.0).
     */
    fun contrastRatio(fg: Int, bg: Int): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * Auto Contrast Guardian: guarantees foreground tint stays clearly legible against the
     * background (minimum contrast ratio >= [minRatio], preserving hue whenever possible).
     */
    fun ensureReadableForeground(
        foreground: Int,
        background: Int,
        minRatio: Double = 4.5
    ): Int {
        if (contrastRatio(foreground, background) >= minRatio) return foreground

        val bgLum = relativeLuminance(background)
        val hsl = toHsl(foreground)
        val shouldDarken = bgLum > 0.35

        // Step lightness away from the background while keeping the hue. Mid-tone backgrounds can be too
        // dark for a dark symbol or too light for a light one, so the other direction is tried as well.
        for (darken in listOf(shouldDarken, !shouldDarken)) {
            for (step in 1..16) {
                val shift = step * 0.06f
                val candidateL = (if (darken) hsl[2] - shift else hsl[2] + shift).coerceIn(0.05f, 0.96f)
                val candidate = fromHsl(hsl[0], hsl[1].coerceAtMost(0.85f), candidateL)
                if (contrastRatio(candidate, background) >= minRatio) return candidate
            }
        }
        val ink = 0xFF111318.toInt()
        val paper = 0xFFF8FAFC.toInt()
        return if (contrastRatio(ink, background) >= contrastRatio(paper, background)) ink else paper
    }

    /**
     * Maps any app's dominant color or package name deterministically to one of Google's 4 brand colors.
     */
    fun pickGoogleColor(packageName: String, dominantBrandColor: Int?): Int {
        if (dominantBrandColor != null) {
            val hsl = toHsl(dominantBrandColor)
            if (hsl[1] >= 0.22f) {
                val hue = hsl[0]
                return when {
                    hue < 28f || hue >= 330f -> CuratedPalettes.GOOGLE_RED
                    hue < 75f -> CuratedPalettes.GOOGLE_YELLOW
                    hue < 170f -> CuratedPalettes.GOOGLE_GREEN
                    else -> CuratedPalettes.GOOGLE_BLUE
                }
            }
        }
        val index = Math.floorMod(packageName.hashCode(), CuratedPalettes.googleFourColors.size)
        return CuratedPalettes.googleFourColors[index]
    }

    /**
     * Resolves Day/Night automatic switching when [IconThemeConfig.autoDayNightSync] is enabled.
     */
    fun resolveEffectiveTheme(config: IconThemeConfig, isSystemDark: Boolean): IconThemeConfig {
        if (!config.autoDayNightSync || !isSystemDark) return config
        return when (config.colorMode) {
            AutoColorMode.DARK_OLED -> config
            AutoColorMode.MATERIAL_YOU -> config
            AutoColorMode.GOOGLE_COLORS -> config.copy(
                enableBorder = true
            )
            else -> config.copy(
                colorMode = config.nightColorMode,
                variant = config.nightVariant,
                enableGlow = config.nightColorMode == AutoColorMode.DARK_OLED
            )
        }
    }

    /**
     * Computes final background, foreground, border, and glow colors for any app + theme config.
     */
    fun resolveColors(
        packageName: String,
        dominantBrandColor: Int,
        config: IconThemeConfig,
        dynamicTokens: DynamicPaletteTokens,
        isSystemDark: Boolean,
        invertContrast: Boolean = false
    ): ResolvedIconColors {
        val effective = resolveEffectiveTheme(config, isSystemDark)
        val brandHsl = toHsl(dominantBrandColor)
        val safeSat = if (brandHsl[1] < 0.12f) 0.18f else brandHsl[1].coerceIn(0.35f, 0.85f)

        var bgStart: Int
        var bgEnd: Int
        var fg: Int
        var useGoogleSweep = false
        var useGoogleRing = false

        when (effective.colorMode) {
            AutoColorMode.AUTO_APP_DOMINANT -> {
                if (effective.variant == StyleVariant.VIBRANT_FILLED) {
                    bgStart = fromHsl(brandHsl[0], safeSat, if (isSystemDark) 0.36f else 0.46f)
                    bgEnd = fromHsl((brandHsl[0] + 18f) % 360f, safeSat, if (isSystemDark) 0.24f else 0.34f)
                    fg = 0xFFFFFFFF.toInt()
                } else {
                    // Soft tonal container + deep brand glyph
                    bgStart = if (isSystemDark) {
                        fromHsl(brandHsl[0], safeSat * 0.55f, 0.18f)
                    } else {
                        fromHsl(brandHsl[0], safeSat * 0.72f, 0.91f)
                    }
                    bgEnd = blend(bgStart, fromHsl(brandHsl[0], safeSat, if (isSystemDark) 0.26f else 0.84f), 0.5f)
                    fg = if (isSystemDark) {
                        fromHsl(brandHsl[0], (safeSat + 0.15f).coerceAtMost(0.95f), 0.78f)
                    } else {
                        fromHsl(brandHsl[0], (safeSat + 0.1f).coerceAtMost(0.95f), 0.34f)
                    }
                }
            }

            AutoColorMode.GOOGLE_COLORS -> {
                val googleAccent = pickGoogleColor(packageName, dominantBrandColor)
                when (effective.variant) {
                    StyleVariant.GOOGLE_RING -> {
                        bgStart = if (isSystemDark) 0xFF151821.toInt() else 0xFFFFFFFF.toInt()
                        bgEnd = if (isSystemDark) 0xFF1E2230.toInt() else 0xFFF4F6FA.toInt()
                        fg = googleAccent
                        useGoogleRing = true
                    }

                    StyleVariant.GOOGLE_TONAL -> {
                        val gHsl = toHsl(googleAccent)
                        bgStart = if (isSystemDark) {
                            fromHsl(gHsl[0], 0.48f, 0.19f)
                        } else {
                            fromHsl(gHsl[0], 0.82f, 0.92f)
                        }
                        bgEnd = blend(bgStart, googleAccent, 0.14f)
                        fg = if (isSystemDark) fromHsl(gHsl[0], 0.90f, 0.72f) else fromHsl(gHsl[0], 0.85f, 0.36f)
                    }

                    else -> {
                        // GOOGLE_SWEEP default: crisp surface + 4-color sweep glyph
                        bgStart = if (isSystemDark) 0xFF14171F.toInt() else 0xFFFFFFFF.toInt()
                        bgEnd = if (isSystemDark) 0xFF1E2330.toInt() else 0xFFF1F5F9.toInt()
                        fg = googleAccent
                        useGoogleSweep = true
                    }
                }
            }

            AutoColorMode.MATERIAL_YOU -> {
                if (effective.variant == StyleVariant.VIBRANT_FILLED) {
                    bgStart = dynamicTokens.primary
                    bgEnd = blend(dynamicTokens.primary, dynamicTokens.onPrimaryContainer, 0.22f)
                    fg = dynamicTokens.onPrimary
                } else {
                    bgStart = dynamicTokens.primaryContainer
                    bgEnd = dynamicTokens.secondaryContainer
                    fg = dynamicTokens.onPrimaryContainer
                }
            }

            AutoColorMode.CUSTOM_COLORS -> {
                bgStart = effective.customBgColor
                bgEnd = if (effective.bgFillMode == BackgroundFillMode.SOLID) {
                    effective.customBgColor
                } else {
                    effective.customBgGradientEnd
                }
                fg = effective.customFgColor
            }

            AutoColorMode.DARK_OLED -> {
                bgStart = 0xFF090B10.toInt()
                bgEnd = 0xFF131722.toInt()
                fg = if (effective.variant == StyleVariant.OLED_ACCENT_GLOW) {
                    fromHsl(toHsl(effective.customFgColor)[0], 0.88f, 0.68f)
                } else {
                    fromHsl(brandHsl[0], (safeSat + 0.18f).coerceAtMost(0.96f), 0.68f)
                }
            }
        }

        if (invertContrast) {
            val tmp = bgStart
            bgStart = fg
            bgEnd = blend(fg, bgEnd, 0.18f)
            fg = tmp
        }

        if (effective.autoContrastGuard && effective.bgFillMode != BackgroundFillMode.TRANSPARENT && !useGoogleSweep) {
            val midBg = blend(bgStart, bgEnd, 0.5f)
            fg = ensureReadableForeground(fg, midBg, minRatio = 4.2)
        }

        val borderColor = if (effective.colorMode == AutoColorMode.DARK_OLED || isSystemDark) {
            withAlpha(fg, 90)
        } else {
            withAlpha(fg, 55)
        }
        val glowColor = withAlpha(fg, 160)

        return ResolvedIconColors(
            backgroundStart = bgStart,
            backgroundEnd = bgEnd,
            foregroundTint = fg,
            borderColor = borderColor,
            glowColor = glowColor,
            useGoogleSweepForeground = useGoogleSweep,
            useGoogleRingFrame = useGoogleRing
        )
    }

    fun toHex(color: Int): String = String.format(java.util.Locale.ROOT, "#%06X", 0xFFFFFF and color)
}
