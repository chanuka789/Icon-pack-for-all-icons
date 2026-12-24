package com.iconpackforall.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.ColorHarmony
import com.iconpackforall.app.engine.CuratedPalettes
import com.iconpackforall.app.engine.DynamicPaletteTokens
import com.iconpackforall.app.engine.ForegroundSourceType
import com.iconpackforall.app.engine.Graphemes
import com.iconpackforall.app.engine.IconEditorRecipe
import com.iconpackforall.app.engine.IconExtractor
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/** Pins down how individual icons come out of the engine. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconQualityTest {

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val tokens = DynamicPaletteTokens()

    private fun drawable(size: Int = 192, draw: Canvas.(Paint) -> Unit): Drawable {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).draw(Paint(Paint.ANTI_ALIAS_FLAG))
        return BitmapDrawable(context.resources, bitmap)
    }

    private fun Bitmap.count(test: (Int) -> Boolean): Int {
        val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        return pixels.count(test)
    }

    @Test
    fun aSolidOneColorLogoDoesNotDisappear() {
        val block = drawable { p -> p.color = -1; drawRoundRect(RectF(50f, 50f, 142f, 142f), 8f, 8f, p) }
        val source = IconExtractor.extract("com.example.block", "Block", block)
        val mask = source.masks(stripped = true).smart
        assertTrue("The whole logo must survive", mask.count { ColorHarmony.alpha(it) > 200 } > 7000)
        assertTrue(source.masks(stripped = true).smartIsLegible)
    }

    @Test
    fun colorfulArtworkKeepsItsColorsInAutomaticMode() {
        val pie = drawable { p ->
            listOf(0xFFEA4335, 0xFFFBBC05, 0xFF34A853, 0xFF4285F4).forEachIndexed { i, c ->
                p.color = c.toInt(); drawArc(RectF(40f, 40f, 152f, 152f), i * 90f, 90f, true, p)
            }
        }
        val source = IconExtractor.extract("com.example.pie", "Pie", pie)
        assertFalse("A one-color disc would hide the logo", source.masks(stripped = true).smartIsLegible)
        val icon = IconRenderer.renderAppIcon(source, IconThemeConfig(autoDayNightSync = false), tokens, false, sizePx = 192)
        assertTrue(icon.count { ColorHarmony.red(it) > 220 && ColorHarmony.green(it) < 90 } > 500)
        assertTrue(icon.count { ColorHarmony.blue(it) > 220 && ColorHarmony.red(it) < 90 } > 500)
    }

    @Test
    fun exportsUseTheSameBrandColorAsThePreview() {
        val logo = drawable(432) { p -> p.color = 0xFFE91E63.toInt(); drawCircle(216f, 216f, 150f, p) }
        val preview = IconExtractor.extract("a", "A", logo)
        val export = IconExtractor.extract("a", "A", logo, IconExtractor.EXPORT_SIZE)
        assertEquals(preview.dominantBrandColor, export.dominantBrandColor)
        assertEquals(IconExtractor.EXPORT_SIZE, export.foregroundBitmap.width)
    }

    @Test
    fun emojiAreNeverCutInHalf() {
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
        val rocket = "\uD83D\uDE80"
        assertEquals(listOf(family), Graphemes.split(family))
        assertEquals("$rocket$rocket$rocket", Graphemes.take("$rocket$rocket$rocket$rocket", 3))
        assertEquals("ක", Graphemes.take("කැමරාව", 1).take(1))
        assertEquals("", Graphemes.take("", 3))
    }

    @Test
    fun editorOpensWithExactlyWhatThePackShows() {
        val config = IconThemeConfig(colorMode = AutoColorMode.CUSTOM_COLORS, gradientAngleDeg = 200f, stripLegacyBackground = false)
        val override = PerAppOverride("com.example.a", scaleBoost = 1.2f, invertContrast = true)
        val logo = drawable { p -> p.color = 0xFF1DB954.toInt(); drawCircle(96f, 96f, 50f, p) }
        val source = IconExtractor.extract("com.example.a", "A", logo)
        for (night in listOf(false, true)) {
            val recipe = IconEditorRecipe.fromTheme(config, night, "com.example.a", "x", "A", override)
            val inPack = IconRenderer.renderAppIcon(source, config, tokens, night, override, 192)
            val inEditor = IconRenderer.renderEditorRecipe(recipe, source, null, tokens, night, 192)
            assertTrue("night=$night", inPack.sameAs(inEditor))
        }
    }

    @Test
    fun adaptiveLayersKeepTextAndPhotos() {
        val photo = Bitmap.createBitmap(60, 60, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF12AB34.toInt()) }
        val photoLayers = IconRenderer.renderEditorAdaptiveLayers(
            IconEditorRecipe(sourceType = ForegroundSourceType.GALLERY_PHOTO), null, photo, tokens, false, 108
        )
        assertEquals(0xFF12AB34.toInt(), photoLayers.foreground.getPixel(54, 54))
        assertEquals("A photo reaches the edge", 0xFF12AB34.toInt(), photoLayers.foreground.getPixel(1, 1))

        fun layer(text: String) = IconRenderer.renderEditorAdaptiveLayers(
            IconEditorRecipe(sourceType = ForegroundSourceType.EMOJI_OR_TEXT, emojiOrText = text), null, null, tokens, false, 108
        ).foreground
        assertFalse("The typed letters must be drawn", layer("I").sameAs(layer("W")))
    }

    @Test
    fun packCalendarDoesNotClaimAWeekday() {
        fun day(date: LocalDate) = IconRenderer.renderBuiltinUtilityIcon(
            "calendar", "Calendar", IconThemeConfig(autoDayNightSync = false), tokens, false, 192,
            isDynamicCalendar = true, calendarDate = date, showWeekday = false
        )
        // The 5th is a different weekday in these two months, but a pack has only one picture for it
        assertTrue(day(LocalDate.of(2026, 1, 5)).sameAs(day(LocalDate.of(2026, 2, 5))))
    }

    @Test
    fun shuffledStylesAreReadable() {
        repeat(200) { seed ->
            val config = CuratedPalettes.shuffled(Random(seed))
            val colors = ColorHarmony.resolveColors("x", 0xFF1A73E8.toInt(), config, tokens, false)
            val middle = ColorHarmony.blend(colors.backgroundStart, colors.backgroundEnd, 0.5f)
            assertTrue("seed $seed", ColorHarmony.contrastRatio(colors.foregroundTint, middle) >= 4.0)
        }
    }

    @Test
    fun launcherIconDraws() {
        val icon = ContextCompat.getDrawable(context, R.mipmap.ic_launcher)!!
        val picture = IconExtractor.drawableToBitmap(icon, 432)
        assertTrue(picture.count { it == 0xFFFFB224.toInt() } > 1000)
        System.getProperty("screens.dir")?.let { dir ->
            File(dir).mkdirs()
            File(dir, "launcher.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
