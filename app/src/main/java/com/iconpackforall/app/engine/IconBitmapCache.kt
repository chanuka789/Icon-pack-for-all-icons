package com.iconpackforall.app.engine

import android.graphics.Bitmap
import android.util.LruCache
import java.time.LocalDate

/**
 * Thread-safe memory cache for rendered themed icon bitmaps to keep scrolling smooth.
 *
 * Every input that changes the picture is part of the key (including today's date for live calendars
 * and the wallpaper palette for Material You), so nothing has to be flushed when the style changes and
 * two different styles can never be mixed up by a hash collision.
 */
class IconBitmapCache(maxSizeKb: Int = 32 * 1024) {

    data class Key(
        val iconId: String,
        val config: IconThemeConfig,
        val override: PerAppOverride?,
        val isSystemDark: Boolean,
        val sizePx: Int,
        val date: LocalDate?,
        val palette: DynamicPaletteTokens?
    )

    private val cache = object : LruCache<Key, Bitmap>(maxSizeKb) {
        override fun sizeOf(key: Key, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    fun get(key: Key): Bitmap? = cache.get(key)

    fun put(key: Key, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }

    fun clear() {
        cache.evictAll()
    }
}
