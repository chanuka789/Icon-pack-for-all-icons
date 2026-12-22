package com.iconpackforall.app.engine

import android.graphics.Bitmap
import android.util.LruCache

/**
 * Thread-safe memory cache for rendered themed icon bitmaps to keep scrolling 60/120fps smooth.
 */
class IconBitmapCache(maxSizeKb: Int = 24 * 1024) {

    private val cache = object : LruCache<String, Bitmap>(maxSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }

    fun clear() {
        cache.evictAll()
    }

    fun buildKey(
        packageName: String,
        config: IconThemeConfig,
        override: PerAppOverride?,
        isSystemDark: Boolean,
        sizePx: Int
    ): String {
        return "$packageName|${config.hashCode()}|${override.hashCode()}|$isSystemDark|$sizePx"
    }
}
