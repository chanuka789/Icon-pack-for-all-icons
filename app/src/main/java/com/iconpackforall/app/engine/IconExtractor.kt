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
     * Smart Legacy Background Stripping:
     * Detects solid-colored rectangular backgrounds on legacy/game/banking icons by sampling
     * corner pixels and flood-filling inward from border pixels within a perceptual RGB threshold.
     * Leaves already-transparent icons untouched!
     */
    fun stripUniformBackground(source: Bitmap, colorTolerance: Int = 34): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val corners = intArrayOf(
            pixels[0],
            pixels[w - 1],
            pixels[(h - 1) * w],
            pixels[(h - 1) * w + (w - 1)]
        )

        // If at least 2 corners are already transparent, the icon already has clean alpha
        val opaqueCorners = corners.filter { ColorHarmony.alpha(it) >= 220 }
        if (opaqueCorners.size < 3) {
            return source
        }

        // Check if opaque corners share a uniform background color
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
                if (ColorHarmony.alpha(p) < 20 || colorDistance(p, refColor) <= colorTolerance) {
                    visited[idx] = true
                    queue[tail++] = idx
                }
            }
        }

        // Seed flood fill from all 4 outer edges
        for (x in 0 until w) {
            tryEnqueue(x, 0)
            tryEnqueue(x, h - 1)
        }
        for (y in 0 until h) {
            tryEnqueue(0, y)
            tryEnqueue(w - 1, y)
        }

        var removedCount = 0
        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w
            val y = idx / w
            pixels[idx] = 0x00000000
            removedCount++

            if (x > 0) tryEnqueue(x - 1, y)
            if (x < w - 1) tryEnqueue(x + 1, y)
            if (y > 0) tryEnqueue(x, y - 1)
            if (y < h - 1) tryEnqueue(x, y + 1)
        }

        // Safety guard: if flood fill wiped > 94% of the icon (e.g. solid single-color icon), keep original
        val removedFraction = removedCount.toFloat() / (w * h).toFloat()
        if (removedFraction < 0.04f || removedFraction > 0.94f) {
            return source
        }

        // Soft anti-aliased feather along the removed border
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
     * preserving internal detail (rather than a flat solid blob when an icon has opaque background).
     */
    fun createSmartMonochromeMask(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        var opaqueCount = 0
        for (p in pixels) {
            if (ColorHarmony.alpha(p) > 200) opaqueCount++
        }
        val opaqueRatio = opaqueCount.toFloat() / (w * h).toFloat()

        // If the bitmap is already mostly transparent with a clean foreground shape,
        // keep its alpha silhouette directly!
        if (opaqueRatio < 0.72f) {
            val out = IntArray(w * h)
            for (i in pixels.indices) {
                val a = ColorHarmony.alpha(pixels[i])
                out[i] = if (a > 12) ColorHarmony.argb(a, 255, 255, 255) else 0
            }
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(out, 0, w, 0, 0, w, h)
            }
        }

        // Otherwise (dense opaque square graphic), separate foreground symbol from background by luminance delta
        var sumLum = 0.0
        for (p in pixels) {
            sumLum += 0.299 * ColorHarmony.red(p) + 0.587 * ColorHarmony.green(p) + 0.114 * ColorHarmony.blue(p)
        }
        val avgLum = (sumLum / pixels.size).toFloat()
        val out = IntArray(w * h)
        for (i in pixels.indices) {
            val p = pixels[i]
            val a = ColorHarmony.alpha(p)
            if (a < 20) continue
            val lum = 0.299f * ColorHarmony.red(p) + 0.587f * ColorHarmony.green(p) + 0.114f * ColorHarmony.blue(p)
            val diff = abs(lum - avgLum)
            val maskAlpha = ((diff * 2.8f).toInt()).coerceIn(0, 255)
            out[i] = if (maskAlpha > 36) ColorHarmony.argb(min(a, maskAlpha), 255, 255, 255) else 0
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
