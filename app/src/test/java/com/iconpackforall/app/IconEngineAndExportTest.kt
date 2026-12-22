package com.iconpackforall.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.iconpackforall.app.data.export.IconExporter
import com.iconpackforall.app.data.export.ZipIconEntry
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.DynamicPaletteTokens
import com.iconpackforall.app.engine.ExtractedIconSource
import com.iconpackforall.app.engine.ForegroundExtractionMode
import com.iconpackforall.app.engine.IconExtractor
import com.iconpackforall.app.engine.IconFinish
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconShape
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.engine.ThemeRecipeBundle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconEngineAndExportTest {

    private fun createLegacyBoxedIcon(): Bitmap {
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Solid white outer box (classic legacy app icon problem)
        canvas.drawColor(0xFFFFFFFF.toInt())
        // Centered blue circle logo
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A73E8.toInt() }
        canvas.drawCircle(48f, 48f, 22f, paint)
        return bmp
    }

    private fun createSampleSource(): ExtractedIconSource {
        val legacy = createLegacyBoxedIcon()
        val stripped = IconExtractor.stripUniformBackground(legacy)
        return ExtractedIconSource(
            packageName = "com.example.sample",
            label = "Sample App",
            fullBitmap = legacy,
            foregroundBitmap = legacy,
            strippedForegroundBitmap = stripped,
            monochromeBitmap = null,
            dominantBrandColor = 0xFF1A73E8.toInt(),
            hasAdaptiveLayers = false,
            opticalBoundsRaw = Rect(0, 0, 96, 96),
            opticalBoundsStripped = IconExtractor.computeOpticalBounds(stripped)
        )
    }

    @Test
    fun legacyBackgroundStrippingRemovesSolidOuterBoxAndNormalizesOpticalBounds() {
        val legacy = createLegacyBoxedIcon()
        val stripped = IconExtractor.stripUniformBackground(legacy)

        // Corner pixels must now be transparent
        assertEquals(0, (stripped.getPixel(0, 0) ushr 24) and 0xFF)
        assertEquals(0, (stripped.getPixel(95, 95) ushr 24) and 0xFF)

        // Center blue logo pixel must remain opaque
        assertEquals(255, (stripped.getPixel(48, 48) ushr 24) and 0xFF)

        // Optical bounding box must tightly hug the 44px-diameter center circle (~26..70)
        val bounds = IconExtractor.computeOpticalBounds(stripped)
        assertTrue("Expected tight left bound > 20, got ${bounds.left}", bounds.left in 22..30)
        assertTrue("Expected tight right bound < 76, got ${bounds.right}", bounds.right in 66..75)
    }

    @Test
    fun rendererProducesValidBitmapsAcrossAllShapesFinishesAndModes() {
        val source = createSampleSource()
        val tokens = DynamicPaletteTokens()

        for (shape in IconShape.entries) {
            for (finish in IconFinish.entries) {
                val cfg = IconThemeConfig(
                    colorMode = AutoColorMode.GOOGLE_COLORS,
                    shape = shape,
                    finish = finish,
                    autoDayNightSync = false
                )
                val out = IconRenderer.renderAppIcon(
                    source = source,
                    config = cfg,
                    dynamicTokens = tokens,
                    isSystemDark = false,
                    sizePx = 128
                )
                assertEquals(128, out.width)
                assertEquals(128, out.height)
                assertTrue(
                    "Center should be opaque for shape=$shape finish=$finish",
                    ((out.getPixel(64, 64) ushr 24) and 0xFF) > 0
                )
            }
        }

        // Edge-outline, Monogram, and Dynamic Calendar overrides
        for (ext in ForegroundExtractionMode.entries) {
            val out = IconRenderer.renderAppIcon(
                source = source,
                config = IconThemeConfig(extractionMode = ext, autoDayNightSync = false),
                dynamicTokens = tokens,
                isSystemDark = false,
                sizePx = 128
            )
            assertEquals(128, out.width)
        }

        val calIcon = IconRenderer.renderAppIcon(
            source = source,
            config = IconThemeConfig(autoDayNightSync = false),
            dynamicTokens = tokens,
            isSystemDark = false,
            override = PerAppOverride(packageName = source.packageName, useDynamicCalendar = true),
            sizePx = 128,
            calendarDate = LocalDate.of(2026, 12, 22)
        )
        assertEquals(128, calIcon.width)
    }

    @Test
    fun zipBatchExportContainsPreviewAndAdaptiveLayers() = runTest {
        val source = createSampleSource()
        val layers = IconRenderer.renderAdaptiveLayers(
            source = source,
            config = IconThemeConfig(autoDayNightSync = false),
            dynamicTokens = DynamicPaletteTokens(),
            isSystemDark = false,
            sizePx = 128
        )

        val baos = ByteArrayOutputStream()
        val written = IconExporter.writeZipArchive(
            outputStream = baos,
            entries = listOf(ZipIconEntry("Sample App", layers.preview, layers)),
            includeAdaptiveLayers = true
        )
        assertEquals(3, written)

        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                names.add(entry.name)
                entry = zis.nextEntry
            }
        }
        assertTrue(names.contains("icons/sample_app.png"))
        assertTrue(names.contains("adaptive/sample_app/foreground.png"))
        assertTrue(names.contains("adaptive/sample_app/background.png"))
    }

    @Test
    fun themeRecipeBundleRoundTripPreservesSettingsAndOverrides() {
        val bundle = ThemeRecipeBundle(
            exportedAtEpochMs = 1700000000000L,
            activeTheme = IconThemeConfig(
                colorMode = AutoColorMode.GOOGLE_COLORS,
                shape = IconShape.TEARDROP,
                finish = IconFinish.FROSTED_GLASS,
                autoDayNightSync = true
            ),
            perAppOverrides = listOf(
                PerAppOverride(
                    packageName = "com.game.example",
                    extractionMode = ForegroundExtractionMode.ORIGINAL_FOREGROUND,
                    invertContrast = true
                )
            )
        )

        val json = IconExporter.serializeRecipeBundle(bundle)
        val restored = IconExporter.deserializeRecipeBundle(json).getOrNull()
        assertNotNull(restored)
        assertEquals(AutoColorMode.GOOGLE_COLORS, restored!!.activeTheme.colorMode)
        assertEquals(IconShape.TEARDROP, restored.activeTheme.shape)
        assertEquals(IconFinish.FROSTED_GLASS, restored.activeTheme.finish)
        assertEquals(1, restored.perAppOverrides.size)
        assertEquals(ForegroundExtractionMode.ORIGINAL_FOREGROUND, restored.perAppOverrides.first().extractionMode)
    }
}
