package com.iconpackforall.app

import android.graphics.Bitmap
import android.graphics.Canvas
import com.iconpackforall.app.engine.BuiltinSymbols
import com.iconpackforall.app.engine.DynamicPaletteTokens
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconThemeConfig
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SymbolSheetTest {

    @Test
    fun everySymbolIsAPictureOfItsOwn() {
        val size = 160
        val sheet = Bitmap.createBitmap(size * 8, size * 3, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(0xFF7C8D84.toInt()) }
        val pictures = BuiltinSymbols.all.mapIndexed { index, symbol ->
            // Same colors for all, so only the drawing can differ
            val config = IconThemeConfig(colorMode = com.iconpackforall.app.engine.AutoColorMode.CUSTOM_COLORS, autoDayNightSync = false)
            val picture = IconRenderer.renderBuiltinUtilityIcon(symbol.id, symbol.label, config, DynamicPaletteTokens(), false, size)
            canvas.drawBitmap(picture, (index % 8 * size).toFloat(), (index / 8 * size).toFloat(), null)
            val pixels = IntArray(size * size).also { picture.getPixels(it, 0, size, 0, 0, size, size) }
            symbol.id to pixels.contentHashCode()
        }
        System.getProperty("screens.dir")?.let { dir ->
            File(dir).mkdirs()
            File(dir, "symbols.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val twins = pictures.groupBy { it.second }.values.filter { it.size > 1 }.map { group -> group.map { it.first } }
        assertEquals("Symbols that look identical", emptyList<List<String>>(), twins)
    }
}
