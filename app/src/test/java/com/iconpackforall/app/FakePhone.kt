package com.iconpackforall.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows.shadowOf

/** Fills Robolectric's package manager with believable apps: adaptive, legacy boxed, and multi-color icons. */
object FakePhone {

    private class Spec(val label: String, val color: Long, val glyph: (Canvas, Paint, Float) -> Unit, val legacy: Boolean = false, val system: Boolean = false)

    private fun poly(vararg points: Float): (Canvas, Paint, Float) -> Unit = { c, p, s ->
        c.drawPath(Path().apply {
            moveTo(points[0] * s, points[1] * s)
            for (i in 2 until points.size step 2) lineTo(points[i] * s, points[i + 1] * s)
            close()
        }, p)
    }

    private val ring: (Canvas, Paint, Float) -> Unit = { c, p, s ->
        c.drawCircle(.5f * s, .5f * s, .2f * s, Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = .08f * s })
        c.drawCircle(.5f * s, .5f * s, .06f * s, p)
    }
    private val bubble: (Canvas, Paint, Float) -> Unit = { c, p, s ->
        c.drawRoundRect(RectF(.28f * s, .32f * s, .72f * s, .62f * s), .1f * s, .1f * s, p)
        poly(.36f, .58f, .36f, .74f, .52f, .6f)(c, p, s)
    }
    private val bars: (Canvas, Paint, Float) -> Unit = { c, p, s ->
        listOf(.3f to .5f, .43f to .3f, .56f to .42f, .69f to .34f).forEach { (x, top) ->
            c.drawRoundRect(RectF(x * s - .03f * s, top * s, x * s + .05f * s, .7f * s), .03f * s, .03f * s, p)
        }
    }
    private val pie: (Canvas, Paint, Float) -> Unit = { c, p, s ->
        val r = RectF(.27f * s, .27f * s, .73f * s, .73f * s)
        listOf(0xFFEA4335, 0xFFFBBC05, 0xFF34A853, 0xFF4285F4).forEachIndexed { i, color ->
            c.drawArc(r, i * 90f, 90f, true, Paint(p).apply { this.color = color.toInt() })
        }
    }
    private val envelope: (Canvas, Paint, Float) -> Unit = { c, p, s ->
        val stroke = Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = .06f * s }
        c.drawRoundRect(RectF(.27f * s, .34f * s, .73f * s, .66f * s), .04f * s, .04f * s, stroke)
        c.drawLine(.28f * s, .36f * s, .5f * s, .53f * s, stroke)
        c.drawLine(.72f * s, .36f * s, .5f * s, .53f * s, stroke)
    }

    private val specs = listOf(
        Spec("Banking", 0xFF0B4EA2, poly(.5f, .26f, .76f, .42f, .24f, .42f), legacy = true),
        Spec("Beats", 0xFF1DB954, bars),
        Spec("Calculator", 0xFF5F6368, { c, p, s -> repeat(9) { c.drawCircle((.36f + it % 3 * .14f) * s, (.36f + it / 3 * .14f) * s, .045f * s, p) } }, system = true),
        Spec("Calendar", 0xFF1A73E8, ring, system = true),
        Spec("Camera", 0xFF9334E6, ring, system = true),
        Spec("Chat", 0xFF25D366, bubble),
        Spec("Farm Heroes", 0xFFE57C00, pie, legacy = true),
        Spec("Fitness", 0xFFE91E63, poly(.52f, .24f, .34f, .54f, .5f, .54f, .46f, .76f, .66f, .44f, .5f, .44f)),
        Spec("Food Now", 0xFFFF5722, poly(.3f, .3f, .7f, .3f, .62f, .72f, .38f, .72f)),
        Spec("Gallery", 0xFFEC4899, poly(.26f, .68f, .44f, .38f, .56f, .56f, .64f, .46f, .76f, .68f), system = true),
        Spec("Mail", 0xFFEA4335, envelope),
        Spec("Maps", 0xFF34A853, poly(.5f, .76f, .32f, .42f, .4f, .28f, .6f, .28f, .68f, .42f)),
        Spec("Messages", 0xFF4285F4, bubble, system = true),
        Spec("Movies", 0xFFB00020, poly(.38f, .3f, .72f, .5f, .38f, .7f)),
        Spec("News", 0xFF202124, bars, legacy = true),
        Spec("Notes", 0xFFF9AB00, { c, p, s -> repeat(4) { c.drawRect(.32f * s, (.34f + it * .1f) * s, (if (it == 3) .54f else .68f) * s, (.38f + it * .1f) * s, p) } }),
        Spec("Phone", 0xFF0F9D58, ring, system = true),
        Spec("Photos", 0xFFFFFFFF, pie),
        Spec("Settings", 0xFF64748B, ring, system = true),
        Spec("Shop", 0xFFFF9900, poly(.3f, .4f, .7f, .4f, .74f, .72f, .26f, .72f)),
        Spec("Social", 0xFF1877F2, poly(.46f, .74f, .46f, .54f, .38f, .54f, .38f, .45f, .46f, .45f, .46f, .3f, .64f, .3f, .64f, .39f, .56f, .39f, .56f, .45f, .64f, .45f, .62f, .54f, .56f, .54f, .56f, .74f)),
        Spec("Taxi", 0xFFFFC107, poly(.28f, .56f, .36f, .4f, .64f, .4f, .72f, .56f, .72f, .66f, .28f, .66f), legacy = true),
        Spec("Travel", 0xFF00897B, poly(.26f, .52f, .74f, .28f, .58f, .74f, .48f, .56f)),
        Spec("Weather", 0xFF0EA5E9, ring, system = true)
    )

    fun packageOf(label: String) = "com.example." + label.lowercase().replace(" ", "")

    fun install() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = shadowOf(context.packageManager)
        for (spec in specs) {
            val pkg = packageOf(spec.label)
            val component = ComponentName(pkg, "$pkg.MainActivity")
            val appInfo = ApplicationInfo().apply {
                packageName = pkg
                name = spec.label
                nonLocalizedLabel = spec.label
                flags = if (spec.system) ApplicationInfo.FLAG_SYSTEM else 0
            }
            pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = appInfo; versionName = "1" })
            pm.addOrUpdateActivity(ActivityInfo().apply {
                packageName = pkg
                name = component.className
                applicationInfo = appInfo
                nonLocalizedLabel = spec.label
                exported = true
            })
            pm.addIntentFilterForActivity(component, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
            pm.setApplicationIcon(pkg, iconOf(context, spec))
        }
    }

    private fun iconOf(context: Context, spec: Spec): Drawable {
        val size = 432
        val glyphColor = if (spec.color == 0xFFFFFFFF) 0xFF202124.toInt() else 0xFFFFFFFF.toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = glyphColor }
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        if (spec.legacy) canvas.drawColor(spec.color.toInt())
        spec.glyph(canvas, paint, size.toFloat())
        val drawable = BitmapDrawable(context.resources, bitmap)
        return if (spec.legacy) drawable else AdaptiveIconDrawable(ColorDrawable(spec.color.toInt()), drawable)
    }
}
