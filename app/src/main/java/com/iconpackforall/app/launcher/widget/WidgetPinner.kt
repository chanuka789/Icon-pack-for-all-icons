package com.iconpackforall.app.launcher.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** Asks the launcher to place an icon widget, then opens the setup screen for it. */
object WidgetPinner {
    fun requestPin(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context) ?: return false
        if (!manager.isRequestPinAppWidgetSupported) return false
        // The launcher adds the new widget's id to this intent, so it has to stay mutable
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        val onPlaced = PendingIntent.getActivity(
            context, 0,
            Intent(context, WidgetConfigActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            flags
        )
        return runCatching {
            manager.requestPinAppWidget(ComponentName(context, AppIconWidgetProvider::class.java), null, onPlaced)
        }.getOrDefault(false)
    }
}
