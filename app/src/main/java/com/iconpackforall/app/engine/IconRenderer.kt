package com.iconpackforall.app.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class AdaptiveIconLayers(
    val foreground: Bitmap,
    val background: Bitmap,
    val preview: Bitmap
)

/**
 * Core universal icon renderer supporting all 5 color modes, 5 shapes, 4 finishes,
 * Smart Legacy Background Stripping, Optical Size Normalization, Auto Contrast Guardian,
 * Per-App Overrides, Dynamic Calendar dates, Built-in Symbols, Emoji/Text, and Gallery Photos.
 */
object IconRenderer {

    /**
     * Renders a real installed app icon using the global [IconThemeConfig] + optional [PerAppOverride].
     */
    fun renderAppIcon(
        source: ExtractedIconSource,
        config: IconThemeConfig,
        dynamicTokens: DynamicPaletteTokens,
        isSystemDark: Boolean,
        override: PerAppOverride? = null,
        sizePx: Int = 192,
        calendarDate: LocalDate = LocalDate.now()
    ): Bitmap {
        val effectiveConfig = ColorHarmony.resolveEffectiveTheme(config, isSystemDark)
        val resolvedColors = ColorHarmony.resolveColors(
            packageName = source.packageName,
            dominantBrandColor = source.dominantBrandColor,
            config = effectiveConfig,
            dynamicTokens = dynamicTokens,
            isSystemDark = isSystemDark,
            invertContrast = override?.invertContrast == true
        )

        val isCalendarApp = override?.useDynamicCalendar == true ||
            isLikelyCalendarPackage(source.packageName)

        val sourceType = when {
            override?.customSymbolId != null -> ForegroundSourceType.BUILTIN_SYMBOL
            isCalendarApp -> ForegroundSourceType.DYNAMIC_CALENDAR
            else -> ForegroundSourceType.REAL_APP_ICON
        }

        val extractionMode = override?.extractionMode ?: effectiveConfig.extractionMode
        val scale = (effectiveConfig.fgScale * (override?.scaleBoost ?: 1f)).coerceIn(0.45f, 0.98f)

        return renderCore(
            sizePx = sizePx,
            shape = effectiveConfig.shape,
            finish = effectiveConfig.finish,
            bgFillMode = effectiveConfig.bgFillMode,
            gradientAngleDeg = effectiveConfig.gradientAngleDeg,
            enableGlow = effectiveConfig.enableGlow,
            enableBorder = effectiveConfig.enableBorder,
            resolvedColors = resolvedColors,
            sourceType = sourceType,
            extractedSource = source,
            extractionMode = extractionMode,
            stripLegacyBackground = effectiveConfig.stripLegacyBackground,
            opticalNormalize = effectiveConfig.opticalNormalize,
            fgScale = scale,
            symbolId = override?.customSymbolId ?: "folder",
            emojiOrText = source.label.take(1).uppercase(Locale.getDefault()),
            photoBitmap = null,
            labelForMonogram = source.label,
            calendarDate = calendarDate
        )
    }

    /**
     * Renders an individual custom icon from an [IconEditorRecipe].
     */
    fun renderEditorRecipe(
        recipe: IconEditorRecipe,
        extractedSource: ExtractedIconSource?,
        photoBitmap: Bitmap?,
        dynamicTokens: DynamicPaletteTokens,
        isSystemDark: Boolean,
        sizePx: Int = 256,
        calendarDate: LocalDate = LocalDate.now()
    ): Bitmap {
        val brandColor = extractedSource?.dominantBrandColor
            ?: BuiltinSymbols.findById(recipe.symbolId).defaultBrandColor

        val tempConfig = IconThemeConfig(
            colorMode = recipe.colorMode,
            variant = recipe.variant,
            shape = recipe.shape,
            finish = recipe.finish,
            extractionMode = recipe.extractionMode,
            bgFillMode = recipe.bgFillMode,
            customBgColor = recipe.bgColor,
            customBgGradientEnd = recipe.bgGradientEnd,
            gradientAngleDeg = recipe.gradientAngleDeg,
            customFgColor = recipe.fgColor,
            fgScale = recipe.fgScale,
            enableGlow = recipe.enableGlow,
            enableBorder = recipe.enableBorder,
            stripLegacyBackground = recipe.stripLegacyBackground,
            opticalNormalize = recipe.opticalNormalize,
            autoContrastGuard = recipe.autoContrastGuard,
            autoDayNightSync = false
        )

        val resolvedColors = ColorHarmony.resolveColors(
            packageName = recipe.targetPackageName.ifBlank { recipe.label },
            dominantBrandColor = brandColor,
            config = tempConfig,
            dynamicTokens = dynamicTokens,
            isSystemDark = isSystemDark,
            invertContrast = recipe.invertContrast
        )

        return renderCore(
            sizePx = sizePx,
            shape = recipe.shape,
            finish = recipe.finish,
            bgFillMode = recipe.bgFillMode,
            gradientAngleDeg = recipe.gradientAngleDeg,
            enableGlow = recipe.enableGlow,
            enableBorder = recipe.enableBorder,
            resolvedColors = resolvedColors,
            sourceType = recipe.sourceType,
            extractedSource = extractedSource,
            extractionMode = recipe.extractionMode,
            stripLegacyBackground = recipe.stripLegacyBackground,
            opticalNormalize = recipe.opticalNormalize,
            fgScale = recipe.fgScale,
            symbolId = recipe.symbolId,
            emojiOrText = recipe.emojiOrText,
            photoBitmap = photoBitmap,
            labelForMonogram = recipe.label,
            calendarDate = calendarDate
        )
    }

    /**
     * Renders Android Adaptive Icon layer pair (108dp ratio: 512px foreground + 512px background + masked preview)
     * suitable for export to Android launchers, Samsung Theme Park, and developer asset bundles.
     */
    fun renderAdaptiveLayers(
        source: ExtractedIconSource?,
        config: IconThemeConfig,
        dynamicTokens: DynamicPaletteTokens,
        isSystemDark: Boolean,
        override: PerAppOverride? = null,
        sizePx: Int = 512,
        symbolId: String? = null
    ): AdaptiveIconLayers {
        val effectiveConfig = ColorHarmony.resolveEffectiveTheme(config, isSystemDark)
        val brandColor = source?.dominantBrandColor
            ?: BuiltinSymbols.findById(symbolId ?: "folder").defaultBrandColor
        val resolvedColors = ColorHarmony.resolveColors(
            packageName = source?.packageName ?: (symbolId ?: "icon"),
            dominantBrandColor = brandColor,
            config = effectiveConfig,
            dynamicTokens = dynamicTokens,
            isSystemDark = isSystemDark,
            invertContrast = override?.invertContrast == true
        )

        // 1. Full-bleed background layer (no shape mask, so Android launcher applies its own mask)
        val bgBitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val bgCanvas = Canvas(bgBitmap)
        val fullRect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val bgPaint = createBackgroundPaint(
            rect = fullRect,
            bgFillMode = effectiveConfig.bgFillMode,
            gradientAngleDeg = effectiveConfig.gradientAngleDeg,
            colors = resolvedColors,
            finish = effectiveConfig.finish
        )
        bgCanvas.drawRect(fullRect, bgPaint)

        // 2. Transparent foreground layer padded to Android's 72/108 adaptive safe zone
        val fgBitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val fgCanvas = Canvas(fgBitmap)
        val safeInset = sizePx * (18f / 108f)
        val safeRect = RectF(safeInset, safeInset, sizePx - safeInset, sizePx - safeInset)
        val srcType = when {
            symbolId != null -> ForegroundSourceType.BUILTIN_SYMBOL
            override?.customSymbolId != null -> ForegroundSourceType.BUILTIN_SYMBOL
            override?.useDynamicCalendar == true || (source != null && isLikelyCalendarPackage(source.packageName)) ->
                ForegroundSourceType.DYNAMIC_CALENDAR
            else -> ForegroundSourceType.REAL_APP_ICON
        }
        drawForegroundLayer(
            canvas = fgCanvas,
            targetBounds = safeRect,
            sourceType = srcType,
            extractedSource = source,
            extractionMode = override?.extractionMode ?: effectiveConfig.extractionMode,
            stripLegacyBackground = effectiveConfig.stripLegacyBackground,
            opticalNormalize = effectiveConfig.opticalNormalize,
            fgScale = effectiveConfig.fgScale * 0.92f,
            resolvedColors = resolvedColors,
            symbolId = symbolId ?: override?.customSymbolId ?: "folder",
            emojiOrText = source?.label?.take(1) ?: "A",
            photoBitmap = null,
            labelForMonogram = source?.label ?: "App",
            enableGlow = effectiveConfig.enableGlow,
            calendarDate = LocalDate.now()
        )

        val preview = if (source != null) {
            renderAppIcon(source, config, dynamicTokens, isSystemDark, override, sizePx)
        } else {
            renderBuiltinUtilityIcon(
                symbolId = symbolId ?: "folder",
                label = BuiltinSymbols.findById(symbolId ?: "folder").label,
                config = config,
                dynamicTokens = dynamicTokens,
                isSystemDark = isSystemDark,
                sizePx = sizePx
            )
        }

        return AdaptiveIconLayers(foreground = fgBitmap, background = bgBitmap, preview = preview)
    }

    /**
     * Renders a matching Folder or System Utility icon using the active pack theme.
     */
    fun renderBuiltinUtilityIcon(
        symbolId: String,
        label: String,
        config: IconThemeConfig,
        dynamicTokens: DynamicPaletteTokens,
        isSystemDark: Boolean,
        sizePx: Int = 192,
        isDynamicCalendar: Boolean = false,
        calendarDate: LocalDate = LocalDate.now()
    ): Bitmap {
        val symbol = BuiltinSymbols.findById(symbolId)
        val effectiveConfig = ColorHarmony.resolveEffectiveTheme(config, isSystemDark)
        val resolvedColors = ColorHarmony.resolveColors(
            packageName = "utility.$symbolId",
            dominantBrandColor = symbol.defaultBrandColor,
            config = effectiveConfig,
            dynamicTokens = dynamicTokens,
            isSystemDark = isSystemDark
        )
        return renderCore(
            sizePx = sizePx,
            shape = effectiveConfig.shape,
            finish = effectiveConfig.finish,
            bgFillMode = effectiveConfig.bgFillMode,
            gradientAngleDeg = effectiveConfig.gradientAngleDeg,
            enableGlow = effectiveConfig.enableGlow,
            enableBorder = effectiveConfig.enableBorder,
            resolvedColors = resolvedColors,
            sourceType = if (isDynamicCalendar) ForegroundSourceType.DYNAMIC_CALENDAR else ForegroundSourceType.BUILTIN_SYMBOL,
            extractedSource = null,
            extractionMode = effectiveConfig.extractionMode,
            stripLegacyBackground = true,
            opticalNormalize = true,
            fgScale = effectiveConfig.fgScale,
            symbolId = symbolId,
            emojiOrText = label.take(1),
            photoBitmap = null,
            labelForMonogram = label,
            calendarDate = calendarDate
        )
    }

    private fun renderCore(
        sizePx: Int,
        shape: IconShape,
        finish: IconFinish,
        bgFillMode: BackgroundFillMode,
        gradientAngleDeg: Float,
        enableGlow: Boolean,
        enableBorder: Boolean,
        resolvedColors: ColorHarmony.ResolvedIconColors,
        sourceType: ForegroundSourceType,
        extractedSource: ExtractedIconSource?,
        extractionMode: ForegroundExtractionMode,
        stripLegacyBackground: Boolean,
        opticalNormalize: Boolean,
        fgScale: Float,
        symbolId: String,
        emojiOrText: String,
        photoBitmap: Bitmap?,
        labelForMonogram: String,
        calendarDate: LocalDate
    ): Bitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val pad = sizePx * 0.045f
        val iconRect = RectF(pad, pad, sizePx - pad, sizePx - pad)
        val shapePath = createShapePath(shape, iconRect)

        // 1. Background + Shape Mask
        val saveCount = canvas.save()
        canvas.clipPath(shapePath)

        if (bgFillMode != BackgroundFillMode.TRANSPARENT) {
            val bgPaint = createBackgroundPaint(
                rect = iconRect,
                bgFillMode = bgFillMode,
                gradientAngleDeg = gradientAngleDeg,
                colors = resolvedColors,
                finish = finish
            )
            canvas.drawPath(shapePath, bgPaint)
        }

        // 2. Surface Finish overlays (before foreground)
        when (finish) {
            IconFinish.FROSTED_GLASS -> drawFrostedGlassUnderlay(canvas, iconRect)
            IconFinish.SOFT_3D_EMBOSSED -> drawSoft3DEmboss(canvas, shapePath, iconRect)
            IconFinish.OUTLINE_RING, IconFinish.FLAT -> Unit
        }

        // 3. Foreground Layer
        drawForegroundLayer(
            canvas = canvas,
            targetBounds = iconRect,
            sourceType = sourceType,
            extractedSource = extractedSource,
            extractionMode = extractionMode,
            stripLegacyBackground = stripLegacyBackground,
            opticalNormalize = opticalNormalize,
            fgScale = fgScale,
            resolvedColors = resolvedColors,
            symbolId = symbolId,
            emojiOrText = emojiOrText,
            photoBitmap = photoBitmap,
            labelForMonogram = labelForMonogram,
            enableGlow = enableGlow,
            calendarDate = calendarDate
        )

        // 4. Frosted Glass specular gloss highlight on top
        if (finish == IconFinish.FROSTED_GLASS) {
            val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    iconRect.left,
                    iconRect.top,
                    iconRect.centerX(),
                    iconRect.centerY(),
                    ColorHarmony.argb(95, 255, 255, 255),
                    ColorHarmony.argb(0, 255, 255, 255),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(iconRect.left, iconRect.top, iconRect.right, iconRect.centerY(), glossPaint)
        }

        canvas.restoreToCount(saveCount)

        // 5. Outer / Ring Strokes (Google 4-Color Ring, Outline Ring Finish, or Subtle Rim Border)
        when {
            resolvedColors.useGoogleRingFrame -> {
                val ringWidth = sizePx * 0.065f
                val insetRect = RectF(iconRect).apply { inset(ringWidth / 2f, ringWidth / 2f) }
                val ringPath = createShapePath(shape, insetRect)
                val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = ringWidth
                    shader = SweepGradient(
                        iconRect.centerX(),
                        iconRect.centerY(),
                        intArrayOf(
                            CuratedPalettes.GOOGLE_BLUE,
                            CuratedPalettes.GOOGLE_RED,
                            CuratedPalettes.GOOGLE_YELLOW,
                            CuratedPalettes.GOOGLE_GREEN,
                            CuratedPalettes.GOOGLE_BLUE
                        ),
                        null
                    )
                }
                canvas.drawPath(ringPath, ringPaint)
            }

            finish == IconFinish.OUTLINE_RING -> {
                val ringWidth = sizePx * 0.055f
                val insetRect = RectF(iconRect).apply { inset(ringWidth / 2f, ringWidth / 2f) }
                val ringPath = createShapePath(shape, insetRect)
                val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = ringWidth
                    color = resolvedColors.foregroundTint
                }
                canvas.drawPath(ringPath, ringPaint)
            }

            enableBorder && bgFillMode != BackgroundFillMode.TRANSPARENT -> {
                val borderWidth = sizePx * 0.022f
                val insetRect = RectF(iconRect).apply { inset(borderWidth / 2f, borderWidth / 2f) }
                val borderPath = createShapePath(shape, insetRect)
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = borderWidth
                    color = if (finish == IconFinish.FROSTED_GLASS) {
                        ColorHarmony.argb(140, 255, 255, 255)
                    } else {
                        resolvedColors.borderColor
                    }
                }
                canvas.drawPath(borderPath, borderPaint)
            }
        }

        return out
    }

    private fun drawForegroundLayer(
        canvas: Canvas,
        targetBounds: RectF,
        sourceType: ForegroundSourceType,
        extractedSource: ExtractedIconSource?,
        extractionMode: ForegroundExtractionMode,
        stripLegacyBackground: Boolean,
        opticalNormalize: Boolean,
        fgScale: Float,
        resolvedColors: ColorHarmony.ResolvedIconColors,
        symbolId: String,
        emojiOrText: String,
        photoBitmap: Bitmap?,
        labelForMonogram: String,
        enableGlow: Boolean,
        calendarDate: LocalDate
    ) {
        val cx = targetBounds.centerX()
        val cy = targetBounds.centerY()
        val fgSize = min(targetBounds.width(), targetBounds.height()) * fgScale
        val fgRect = RectF(
            cx - fgSize / 2f,
            cy - fgSize / 2f,
            cx + fgSize / 2f,
            cy + fgSize / 2f
        )

        if (enableGlow) {
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    fgSize * 0.68f,
                    resolvedColors.glowColor,
                    ColorHarmony.withAlpha(resolvedColors.glowColor, 0),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, fgSize * 0.68f, glowPaint)
        }

        when (sourceType) {
            ForegroundSourceType.DYNAMIC_CALENDAR -> {
                drawDynamicCalendar(canvas, fgRect, resolvedColors, calendarDate)
            }

            ForegroundSourceType.BUILTIN_SYMBOL -> {
                val symPaint = createForegroundPaint(fgRect, resolvedColors)
                BuiltinSymbols.drawSymbol(canvas, symbolId, fgRect, symPaint)
            }

            ForegroundSourceType.EMOJI_OR_TEXT -> {
                val display = emojiOrText.ifBlank { labelForMonogram.take(1).uppercase(Locale.getDefault()) }
                drawTextMonogram(canvas, fgRect, display, resolvedColors)
            }

            ForegroundSourceType.GALLERY_PHOTO -> {
                if (photoBitmap != null) {
                    val srcRect = centerCropSquareRect(photoBitmap.width, photoBitmap.height)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    canvas.drawBitmap(photoBitmap, srcRect, targetBounds, paint)
                } else {
                    drawTextMonogram(canvas, fgRect, labelForMonogram.take(1), resolvedColors)
                }
            }

            ForegroundSourceType.REAL_APP_ICON -> {
                if (extractedSource == null) {
                    drawTextMonogram(canvas, fgRect, labelForMonogram.take(1), resolvedColors)
                    return
                }
                if (extractionMode == ForegroundExtractionMode.MONOGRAM_LETTER) {
                    drawTextMonogram(
                        canvas,
                        fgRect,
                        labelForMonogram.trim().take(1).uppercase(Locale.getDefault()).ifBlank { "A" },
                        resolvedColors
                    )
                    return
                }

                val useStripped = stripLegacyBackground && !extractedSource.hasAdaptiveLayers
                val baseBitmap = if (useStripped) {
                    extractedSource.strippedForegroundBitmap
                } else {
                    extractedSource.foregroundBitmap
                }
                val baseBounds = if (useStripped) {
                    extractedSource.opticalBoundsStripped
                } else {
                    extractedSource.opticalBoundsRaw
                }

                when (extractionMode) {
                    ForegroundExtractionMode.ORIGINAL_FOREGROUND -> {
                        drawNormalizedBitmap(
                            canvas = canvas,
                            bitmap = baseBitmap,
                            opticalBounds = baseBounds,
                            dstRect = fgRect,
                            opticalNormalize = opticalNormalize,
                            paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                        )
                    }

                    ForegroundExtractionMode.EDGE_OUTLINE -> {
                        val edgeMask = IconExtractor.createEdgeOutlineBitmap(baseBitmap)
                        val edgeBounds = IconExtractor.computeOpticalBounds(edgeMask)
                        drawTintedGlyphBitmap(
                            canvas = canvas,
                            glyphMask = edgeMask,
                            opticalBounds = edgeBounds,
                            dstRect = fgRect,
                            opticalNormalize = opticalNormalize,
                            resolvedColors = resolvedColors
                        )
                    }

                    ForegroundExtractionMode.MONOCHROME_GLYPH, ForegroundExtractionMode.AUTO_SMART -> {
                        val monoSource = extractedSource.monochromeBitmap
                            ?: IconExtractor.createSmartMonochromeMask(baseBitmap)
                        val monoBounds = if (extractedSource.monochromeBitmap != null) {
                            IconExtractor.computeOpticalBounds(monoSource)
                        } else {
                            IconExtractor.computeOpticalBounds(monoSource)
                        }
                        drawTintedGlyphBitmap(
                            canvas = canvas,
                            glyphMask = monoSource,
                            opticalBounds = monoBounds,
                            dstRect = fgRect,
                            opticalNormalize = opticalNormalize,
                            resolvedColors = resolvedColors
                        )
                    }

                    ForegroundExtractionMode.MONOGRAM_LETTER -> Unit
                }
            }
        }
    }

    private fun drawTintedGlyphBitmap(
        canvas: Canvas,
        glyphMask: Bitmap,
        opticalBounds: Rect,
        dstRect: RectF,
        opticalNormalize: Boolean,
        resolvedColors: ColorHarmony.ResolvedIconColors
    ) {
        if (!resolvedColors.useGoogleSweepForeground) {
            val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(resolvedColors.foregroundTint, PorterDuff.Mode.SRC_IN)
            }
            drawNormalizedBitmap(canvas, glyphMask, opticalBounds, dstRect, opticalNormalize, tintPaint)
            return
        }

        // Google 4-Color Sweep Gradient applied directly onto the real app's glyph alpha mask!
        val layerSize = dstRect.width().toInt().coerceAtLeast(16)
        val layerBitmap = Bitmap.createBitmap(layerSize, layerSize, Bitmap.Config.ARGB_8888)
        val layerCanvas = Canvas(layerBitmap)
        val localDst = RectF(0f, 0f, layerSize.toFloat(), layerSize.toFloat())

        drawNormalizedBitmap(
            canvas = layerCanvas,
            bitmap = glyphMask,
            opticalBounds = opticalBounds,
            dstRect = localDst,
            opticalNormalize = opticalNormalize,
            paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )

        val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            shader = LinearGradient(
                0f,
                0f,
                layerSize.toFloat(),
                layerSize.toFloat(),
                intArrayOf(
                    CuratedPalettes.GOOGLE_BLUE,
                    CuratedPalettes.GOOGLE_RED,
                    CuratedPalettes.GOOGLE_YELLOW,
                    CuratedPalettes.GOOGLE_GREEN
                ),
                floatArrayOf(0f, 0.35f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        layerCanvas.drawRect(localDst, sweepPaint)
        canvas.drawBitmap(layerBitmap, null, dstRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun drawNormalizedBitmap(
        canvas: Canvas,
        bitmap: Bitmap,
        opticalBounds: Rect,
        dstRect: RectF,
        opticalNormalize: Boolean,
        paint: Paint
    ) {
        val srcRect = if (opticalNormalize && opticalBounds.width() > 4 && opticalBounds.height() > 4) {
            // Preserve aspect ratio within a centered square around the optical bounding box
            val side = maxOf(opticalBounds.width(), opticalBounds.height())
            val cx = opticalBounds.centerX()
            val cy = opticalBounds.centerY()
            val half = side / 2
            Rect(
                (cx - half).coerceAtLeast(0),
                (cy - half).coerceAtLeast(0),
                (cx + half).coerceAtMost(bitmap.width),
                (cy + half).coerceAtMost(bitmap.height)
            )
        } else {
            Rect(0, 0, bitmap.width, bitmap.height)
        }

        // Preserve exact aspect ratio of srcRect inside dstRect
        val srcAspect = srcRect.width().toFloat() / srcRect.height().coerceAtLeast(1).toFloat()
        val fittedDst = if (srcAspect > 1f) {
            val h = dstRect.width() / srcAspect
            RectF(dstRect.left, dstRect.centerY() - h / 2f, dstRect.right, dstRect.centerY() + h / 2f)
        } else {
            val w = dstRect.height() * srcAspect
            RectF(dstRect.centerX() - w / 2f, dstRect.top, dstRect.centerX() + w / 2f, dstRect.bottom)
        }

        canvas.drawBitmap(bitmap, srcRect, fittedDst, paint)
    }

    private fun drawDynamicCalendar(
        canvas: Canvas,
        bounds: RectF,
        colors: ColorHarmony.ResolvedIconColors,
        date: LocalDate
    ) {
        val dayOfWeek = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(Locale.getDefault())
        val dayNum = date.dayOfMonth.toString()

        val headerPaint = createForegroundPaint(bounds, colors).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = bounds.height() * 0.24f
            alpha = 205
        }
        val dayPaint = createForegroundPaint(bounds, colors).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = bounds.height() * 0.62f
        }

        // Subtle calendar top divider pill
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ColorHarmony.withAlpha(colors.foregroundTint, 42)
        }
        val pillRect = RectF(
            bounds.left + bounds.width() * 0.12f,
            bounds.top + bounds.height() * 0.04f,
            bounds.right - bounds.width() * 0.12f,
            bounds.top + bounds.height() * 0.34f
        )
        canvas.drawRoundRect(pillRect, bounds.height() * 0.10f, bounds.height() * 0.10f, pillPaint)

        canvas.drawText(dayOfWeek, bounds.centerX(), bounds.top + bounds.height() * 0.27f, headerPaint)
        canvas.drawText(dayNum, bounds.centerX(), bounds.top + bounds.height() * 0.88f, dayPaint)
    }

    private fun drawTextMonogram(
        canvas: Canvas,
        bounds: RectF,
        text: String,
        colors: ColorHarmony.ResolvedIconColors
    ) {
        val trimmed = text.take(3)
        val textPaint = createForegroundPaint(bounds, colors).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = when (trimmed.length) {
                1 -> bounds.height() * 0.72f
                2 -> bounds.height() * 0.52f
                else -> bounds.height() * 0.38f
            }
        }
        val fm = textPaint.fontMetrics
        val baseline = bounds.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(trimmed, bounds.centerX(), baseline, textPaint)
    }

    private fun createBackgroundPaint(
        rect: RectF,
        bgFillMode: BackgroundFillMode,
        gradientAngleDeg: Float,
        colors: ColorHarmony.ResolvedIconColors,
        finish: IconFinish
    ): Paint {
        val alphaMultiplier = if (finish == IconFinish.FROSTED_GLASS) 212 else 255
        val start = ColorHarmony.withAlpha(colors.backgroundStart, alphaMultiplier)
        val end = ColorHarmony.withAlpha(colors.backgroundEnd, alphaMultiplier)

        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            when (bgFillMode) {
                BackgroundFillMode.SOLID -> {
                    if (start != end) {
                        shader = LinearGradient(
                            rect.left, rect.top, rect.right, rect.bottom,
                            start, end, Shader.TileMode.CLAMP
                        )
                    } else {
                        color = start
                    }
                }

                BackgroundFillMode.LINEAR_GRADIENT -> {
                    val rad = gradientAngleDeg * (PI / 180.0)
                    val dx = (cos(rad) * rect.width() / 2f).toFloat()
                    val dy = (sin(rad) * rect.height() / 2f).toFloat()
                    shader = LinearGradient(
                        rect.centerX() - dx,
                        rect.centerY() - dy,
                        rect.centerX() + dx,
                        rect.centerY() + dy,
                        start,
                        end,
                        Shader.TileMode.CLAMP
                    )
                }

                BackgroundFillMode.RADIAL_GRADIENT -> {
                    shader = RadialGradient(
                        rect.centerX(),
                        rect.centerY(),
                        rect.width() * 0.72f,
                        start,
                        end,
                        Shader.TileMode.CLAMP
                    )
                }

                BackgroundFillMode.TRANSPARENT -> {
                    color = 0x00000000
                }
            }
        }
    }

    private fun createForegroundPaint(bounds: RectF, colors: ColorHarmony.ResolvedIconColors): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (colors.useGoogleSweepForeground) {
                shader = LinearGradient(
                    bounds.left,
                    bounds.top,
                    bounds.right,
                    bounds.bottom,
                    intArrayOf(
                        CuratedPalettes.GOOGLE_BLUE,
                        CuratedPalettes.GOOGLE_RED,
                        CuratedPalettes.GOOGLE_YELLOW,
                        CuratedPalettes.GOOGLE_GREEN
                    ),
                    floatArrayOf(0f, 0.35f, 0.68f, 1f),
                    Shader.TileMode.CLAMP
                )
            } else {
                color = colors.foregroundTint
            }
        }
    }

    private fun drawFrostedGlassUnderlay(canvas: Canvas, rect: RectF) {
        val frostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left,
                rect.top,
                rect.right,
                rect.bottom,
                ColorHarmony.argb(65, 255, 255, 255),
                ColorHarmony.argb(18, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(rect, frostPaint)
    }

    private fun drawSoft3DEmboss(canvas: Canvas, path: Path, rect: RectF) {
        val topHighlight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left,
                rect.top,
                rect.left,
                rect.top + rect.height() * 0.42f,
                ColorHarmony.argb(72, 255, 255, 255),
                ColorHarmony.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(path, topHighlight)

        val bottomShade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left,
                rect.bottom - rect.height() * 0.35f,
                rect.left,
                rect.bottom,
                ColorHarmony.argb(0, 0, 0, 0),
                ColorHarmony.argb(58, 0, 0, 0),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(path, bottomShade)
    }

    /**
     * Generates smooth vector clipping paths for all 5 supported icon shapes.
     */
    fun createShapePath(shape: IconShape, rect: RectF): Path {
        val path = Path()
        val w = rect.width()
        val h = rect.height()
        val cx = rect.centerX()
        val cy = rect.centerY()
        val r = min(w, h) / 2f

        when (shape) {
            IconShape.CIRCLE -> {
                path.addCircle(cx, cy, r, Path.Direction.CW)
            }

            IconShape.ROUNDED_SQUARE -> {
                val corner = r * 0.44f
                path.addRoundRect(rect, corner, corner, Path.Direction.CW)
            }

            IconShape.SQUIRCLE -> {
                // Smooth superellipse-style squircle (Samsung One UI / modern Android aesthetic)
                val k = r * 0.14f
                path.moveTo(cx, rect.top)
                path.cubicTo(rect.right - k, rect.top, rect.right, rect.top + k, rect.right, cy)
                path.cubicTo(rect.right, rect.bottom - k, rect.right - k, rect.bottom, cx, rect.bottom)
                path.cubicTo(rect.left + k, rect.bottom, rect.left, rect.bottom - k, rect.left, cy)
                path.cubicTo(rect.left, rect.top + k, rect.left + k, rect.top, cx, rect.top)
                path.close()
            }

            IconShape.TEARDROP -> {
                val big = r
                val small = r * 0.24f
                path.addRoundRect(
                    rect,
                    floatArrayOf(big, big, big, big, small, small, big, big),
                    Path.Direction.CW
                )
            }

            IconShape.HEXAGON -> {
                val cornerRad = r * 0.96f
                for (i in 0 until 6) {
                    val angle = -PI / 2.0 + i * (PI / 3.0)
                    val x = cx + (cornerRad * cos(angle)).toFloat()
                    val y = cy + (cornerRad * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
            }
        }
        return path
    }

    fun isLikelyCalendarPackage(packageName: String): Boolean {
        val lower = packageName.lowercase(Locale.US)
        return lower.contains("calendar") || lower == "utility.dynamic_calendar"
    }

    private fun centerCropSquareRect(w: Int, h: Int): Rect {
        val side = min(w, h)
        val left = (w - side) / 2
        val top = (h - side) / 2
        return Rect(left, top, left + side, top + side)
    }
}
