package com.iconpackforall.app.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.palette.graphics.Palette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Holds extracted real-app icon layers, brand color, and optical bounds metadata so the
 * rendering engine can re-theme any app (modern adaptive, Android 13 monochrome, or legacy/game).
 */
data class ExtractedIconSource(
    val packageName: String,
    val label: String,
    val fullBitmap: Bitmap,
    val foregroundBitmap: Bitmap,
    val strippedForegroundBitmap: Bitmap,
    val monochromeBitmap: Bitmap?,
    val dominantBrandColor: Int,
    val hasAdaptiveLayers: Boolean,
    val opticalBoundsRaw: Rect,
    val opticalBoundsStripped: Rect
)

object IconExtractor {

    private const val EXTRACT_SIZE = 192

    fun extract(
        packageName: String,
        label: String,
        drawable: Drawable
    ): ExtractedIconSource {
        val fullBitmap = drawableToBitmap(drawable, EXTRACT_SIZE)
        var fgBitmap: Bitmap = fullBitmap
        var monoBitmap: Bitmap? = null
        var hasAdaptive = false

        if (drawable is AdaptiveIconDrawable) {
            hasAdaptive = true
            drawable.foreground?.let { fg ->
                // Adaptive icon foregrounds live in a 108dp canvas with a 72dp safe zone
                fgBitmap = drawableToBitmap(fg, EXTRACT_SIZE)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                drawable.monochrome?.let { mono ->
                    monoBitmap = drawableToBitmap(mono, EXTRACT_SIZE)
                }
            }
        }

        val dominantBrandColor = extractBrandColor(fullBitmap, packageName)
        val stripped = stripUniformBackground(fgBitmap)
        val rawBounds = computeOpticalBounds(fgBitmap)
        val strippedBounds = computeOpticalBounds(stripped)

        return ExtractedIconSource(
            packageName = packageName,
            label = label,
            fullBitmap = fullBitmap,
            foregroundBitmap = fgBitmap,
            strippedForegroundBitmap = stripped,
            monochromeBitmap = monoBitmap,
            dominantBrandColor = dominantBrandColor,
            hasAdaptiveLayers = hasAdaptive,
            opticalBoundsRaw = rawBounds,
            opticalBoundsStripped = strippedBounds
        )
    }

    fun drawableToBitmap(drawable: Drawable, size: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }

    /**
     * Extracts the most representative vibrant/dominant brand color from a real app's icon.
     */
    fun extractBrandColor(bitmap: Bitmap, fallbackKey: String): Int {
        val palette = Palette.from(bitmap).maximumColorCount(12).generate()
        val candidates = listOfNotNull(
            palette.vibrantSwatch,
            palette.dominantSwatch,
            palette.lightVibrantSwatch,
            palette.darkVibrantSwatch,
            palette.mutedSwatch
        )

        // Prefer a saturated non-white/non-black brand color whenever present
        val best = candidates.firstOrNull { swatch ->
            val hsl = ColorHarmony.toHsl(swatch.rgb)
            hsl[1] >= 0.20f && hsl[2] in 0.14f..0.88f
        } ?: candidates.firstOrNull()

        return best?.rgb ?: CuratedPalettes.pickFallbackByHash(fallbackKey)
    }

    /**
     * Smart Background Stripping (Legacy & Adaptive Boxed Foregrounds):
     * Detects solid-colored rectangular or rounded-square backgrounds (both edge-to-edge legacy
     * icons AND adaptive foregrounds that pack an opaque box inside the 72dp safe zone) by
     * sampling corners of the visible optical bounding box and flood-filling inward.
     */
    fun stripUniformBackground(source: Bitmap, colorTolerance: Int = 36): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val bounds = computeOpticalBounds(source)
        val bw = bounds.width().coerceAtLeast(1)
        val bh = bounds.height().coerceAtLeast(1)
        val insetX = (bw * 0.08f).toInt().coerceAtLeast(1)
        val insetY = (bh * 0.08f).toInt().coerceAtLeast(1)

        val left = (bounds.left + insetX).coerceIn(0, w - 1)
        val right = (bounds.right - 1 - insetX).coerceIn(0, w - 1)
        val top = (bounds.top + insetY).coerceIn(0, h - 1)
        val bottom = (bounds.bottom - 1 - insetY).coerceIn(0, h - 1)

        val corners = intArrayOf(
            pixels[top * w + left],
            pixels[top * w + right],
            pixels[bottom * w + left],
            pixels[bottom * w + right]
        )

        val opaqueCorners = corners.filter { ColorHarmony.alpha(it) >= 210 }
        if (opaqueCorners.size < 3) {
            return source
        }

        val refColor = opaqueCorners[0]
        val uniformCorners = opaqueCorners.count { colorDistance(it, refColor) <= colorTolerance }
        if (uniformCorners < 3) {
            return source
        }

        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun tryEnqueue(x: Int, y: Int) {
            val idx = y * w + x
            if (!visited[idx]) {
                val p = pixels[idx]
                if (ColorHarmony.alpha(p) < 28 || colorDistance(p, refColor) <= colorTolerance) {
                    visited[idx] = true
                    queue[tail++] = idx
                }
            }
        }

        // Seed flood fill from all 4 edges of the full canvas AND the optical bounding box
        for (x in 0 until w) {
            tryEnqueue(x, 0)
            tryEnqueue(x, h - 1)
        }
        for (y in 0 until h) {
            tryEnqueue(0, y)
            tryEnqueue(w - 1, y)
        }
        for (x in bounds.left until bounds.right) {
            tryEnqueue(x, top)
            tryEnqueue(x, bottom)
        }
        for (y in bounds.top until bounds.bottom) {
            tryEnqueue(left, y)
            tryEnqueue(right, y)
        }

        var removedOpaqueCount = 0
        var totalOpaqueInBounds = 0
        for (y in bounds.top until bounds.bottom) {
            val row = y * w
            for (x in bounds.left until bounds.right) {
                if (ColorHarmony.alpha(pixels[row + x]) >= 28) totalOpaqueInBounds++
            }
        }

        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w
            val y = idx / w
            if (ColorHarmony.alpha(pixels[idx]) >= 28) {
                removedOpaqueCount++
            }
            pixels[idx] = 0x00000000

            if (x > 0) tryEnqueue(x - 1, y)
            if (x < w - 1) tryEnqueue(x + 1, y)
            if (y > 0) tryEnqueue(x, y - 1)
            if (y < h - 1) tryEnqueue(x, y + 1)
        }

        // Safety guard: if flood fill wiped almost nothing or wiped > 94% (single-color silhouette), keep original
        val denom = totalOpaqueInBounds.coerceAtLeast(1).toFloat()
        val removedFraction = removedOpaqueCount.toFloat() / denom
        if (removedFraction < 0.08f || removedFraction > 0.94f) {
            return source
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, w, 0, 0, w, h)
        return result
    }

    /**
     * Optical Bounding-Box Normalization:
     * Computes the tight bounding rectangle around visible pixels (alpha >= 28) so tiny or
     * oversized icons can be normalized to identical optical weight.
     */
    fun computeOpticalBounds(bitmap: Bitmap, alphaThreshold: Int = 28): Rect {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                if (ColorHarmony.alpha(pixels[rowOffset + x]) >= alphaThreshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX < minX || maxY < minY) {
            return Rect(0, 0, w, h)
        }
        return Rect(minX, minY, maxX + 1, maxY + 1)
    }

    /**
     * Extracts crisp Sobel edge-outline luminance alpha bitmap from complex/busy icons
     * (great for games or photographic app icons in Edge Outline mode!).
     */
    fun createEdgeOutlineBitmap(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val luma = FloatArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = ColorHarmony.alpha(p) / 255f
            val r = ColorHarmony.red(p)
            val g = ColorHarmony.green(p)
            val b = ColorHarmony.blue(p)
            luma[i] = (0.299f * r + 0.587f * g + 0.114f * b) * a
        }

        val out = IntArray(w * h)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val tl = luma[(y - 1) * w + (x - 1)]
                val tc = luma[(y - 1) * w + x]
                val tr = luma[(y - 1) * w + (x + 1)]
                val ml = luma[y * w + (x - 1)]
                val mr = luma[y * w + (x + 1)]
                val bl = luma[(y + 1) * w + (x - 1)]
                val bc = luma[(y + 1) * w + x]
                val br = luma[(y + 1) * w + (x + 1)]

                val gx = -tl + tr - 2f * ml + 2f * mr - bl + br
                val gy = -tl - 2f * tc - tr + bl + 2f * bc + br
                val mag = sqrt(gx * gx + gy * gy)
                val edgeAlpha = ((mag * 1.35f).toInt()).coerceIn(0, 255)
                out[y * w + x] = if (edgeAlpha >= 38) {
                    ColorHarmony.argb(edgeAlpha, 255, 255, 255)
                } else {
                    0x00000000
                }
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Converts any colored icon bitmap into a high-contrast monochrome alpha glyph mask
     * preserving internal detail (never turning solid boxed logos into filled white squares!).
     */
    fun createSmartMonochromeMask(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val bounds = computeOpticalBounds(source)
        val boxArea = (bounds.width() * bounds.height()).coerceAtLeast(1)
        var opaqueInBox = 0
        for (y in bounds.top until bounds.bottom) {
            val row = y * w
            for (x in bounds.left until bounds.right) {
                if (ColorHarmony.alpha(pixels[row + x]) > 200) opaqueInBox++
            }
        }
        val boxFillRatio = opaqueInBox.toFloat() / boxArea.toFloat()

        // If the visible shape has real transparency cutouts (e.g., < 76% of its tight bounding box),
        // preserve its clean alpha silhouette directly.
        if (boxFillRatio < 0.76f) {
            val out = IntArray(w * h)
            for (i in pixels.indices) {
                val a = ColorHarmony.alpha(pixels[i])
                out[i] = if (a > 12) ColorHarmony.argb(a, 255, 255, 255) else 0
            }
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(out, 0, w, 0, 0, w, h)
            }
        }

        // Dense solid square/circle graphic: separate foreground symbol from border background color
        val insetX = (bounds.width() * 0.08f).toInt().coerceAtLeast(1)
        val insetY = (bounds.height() * 0.08f).toInt().coerceAtLeast(1)
        val refBg = pixels[(bounds.top + insetY).coerceIn(0, h - 1) * w + (bounds.left + insetX).coerceIn(0, w - 1)]

        val out = IntArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = ColorHarmony.alpha(p)
            if (a < 20) continue
            val dist = colorDistance(p, refBg)
            val maskAlpha = ((dist - 24) * 3.2f).toInt().coerceIn(0, 255)
            out[i] = if (maskAlpha > 32) ColorHarmony.argb(min(a, maskAlpha), 255, 255, 255) else 0
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    private fun colorDistance(c1: Int, c2: Int): Int {
        val dr = ColorHarmony.red(c1) - ColorHarmony.red(c2)
        val dg = ColorHarmony.green(c1) - ColorHarmony.green(c2)
        val db = ColorHarmony.blue(c1) - ColorHarmony.blue(c2)
        return max(abs(dr), max(abs(dg), abs(db)))
    }
}

private fun CuratedPalettes.pickFallbackByHash(key: String): Int {
    val idx = abs(key.hashCode()) % quickSwatches.size
    return quickSwatches[idx]
}
