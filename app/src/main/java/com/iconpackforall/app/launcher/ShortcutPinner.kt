package com.iconpackforall.app.launcher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/**
 * Pins any dynamically generated or edited icon onto ANY Android home screen launcher
 * (Samsung One UI Home, Pixel Launcher, Nova, Lawnchair, Niagara, Smart Launcher, etc.).
 */
object ShortcutPinner {

    fun isPinningSupported(context: Context): Boolean {
        return ShortcutManagerCompat.isRequestPinShortcutSupported(context)
    }

    fun pinAppShortcut(
        context: Context,
        targetPackageName: String,
        targetActivityName: String,
        label: String,
        iconBitmap: Bitmap
    ): Boolean {
        if (!isPinningSupported(context)) return false

        val trampolineIntent = Intent(context, LaunchTrampolineActivity::class.java).apply {
            action = LaunchTrampolineActivity.ACTION_LAUNCH_TARGET
            putExtra(LaunchTrampolineActivity.EXTRA_TARGET_PACKAGE, targetPackageName)
            putExtra(LaunchTrampolineActivity.EXTRA_TARGET_ACTIVITY, targetActivityName)
            putExtra(LaunchTrampolineActivity.EXTRA_TARGET_LABEL, label)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val shortcutId = "ipfa_${targetPackageName.ifBlank { "custom" }}_${System.currentTimeMillis()}"
        val shortcutInfo = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(label.ifBlank { "App" })
            .setLongLabel(label.ifBlank { "App" })
            .setIcon(IconCompat.createWithBitmap(iconBitmap))
            .setIntent(trampolineIntent)
            .build()

        return runCatching { ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null) }.getOrDefault(false)
    }
}
