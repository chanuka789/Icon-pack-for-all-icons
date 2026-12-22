package com.iconpackforall.app.launcher.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import com.iconpackforall.app.IconPackApplication
import com.iconpackforall.app.R
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.data.local.WidgetBindingEntity
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.launcher.LaunchTrampolineActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 1x1 Badge-Free Home Screen Icon Widget that works on EVERY launcher (Samsung One UI Home,
 * Pixel Launcher, Nova, Lawnchair, etc.) without showing Android's shortcut corner badge.
 *
 * Automatically updates when:
 * - Global pack theme changes (ACTION_SYNC_ALL_WIDGETS)
 * - System Light/Dark mode switches (CONFIGURATION_CHANGED + Auto Day/Night Sync)
 * - The date changes at midnight (DATE_CHANGED for Dynamic Calendar widgets!)
 */
class AppIconWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for (widgetId in appWidgetIds) {
                    updateSingleWidget(context, appWidgetManager, widgetId)
                }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (
            action == ACTION_SYNC_ALL_WIDGETS ||
            action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_CONFIGURATION_CHANGED
        ) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, AppIconWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        for (id in ids) {
                            updateSingleWidget(context, manager, id)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val app = context.applicationContext as? IconPackApplication ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for (id in appWidgetIds) {
                    app.repository.database.widgetBindingDao().deleteById(id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_SYNC_ALL_WIDGETS = "com.iconpackforall.app.ACTION_SYNC_ALL_WIDGETS"

        fun requestSyncAllWidgets(context: Context) {
            val intent = Intent(context, AppIconWidgetProvider::class.java).apply {
                action = ACTION_SYNC_ALL_WIDGETS
            }
            context.sendBroadcast(intent)
        }

        suspend fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val app = context.applicationContext as? IconPackApplication ?: return
            val repo = app.repository
            val binding = repo.database.widgetBindingDao().getById(appWidgetId) ?: return
            val bitmap = renderBitmapForBinding(repo, binding)
            val views = RemoteViews(context.packageName, R.layout.widget_app_icon)

            if (bitmap != null) {
                views.setImageViewBitmap(R.id.widget_icon, bitmap)
            }
            if (binding.showLabel) {
                views.setViewVisibility(R.id.widget_label, View.VISIBLE)
                views.setTextViewText(R.id.widget_label, binding.label)
            } else {
                views.setViewVisibility(R.id.widget_label, View.GONE)
            }

            val launchIntent = Intent(context, LaunchTrampolineActivity::class.java).apply {
                action = LaunchTrampolineActivity.ACTION_LAUNCH_TARGET
                putExtra(LaunchTrampolineActivity.EXTRA_TARGET_PACKAGE, binding.targetPackageName)
                putExtra(LaunchTrampolineActivity.EXTRA_TARGET_ACTIVITY, binding.targetActivityName)
                putExtra(LaunchTrampolineActivity.EXTRA_TARGET_LABEL, binding.label)
                putExtra(LaunchTrampolineActivity.EXTRA_IS_DYNAMIC_CALENDAR, binding.isDynamicCalendar)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private suspend fun renderBitmapForBinding(
            repo: IconPackRepository,
            binding: WidgetBindingEntity
        ): Bitmap? {
            // If bound to a specific custom icon from library, use its saved bitmap
            if (binding.customIconId != null) {
                val saved = repo.database.customIconDao().getById(binding.customIconId)
                if (saved != null) {
                    repo.loadSavedBitmap(saved.renderedPngPath)?.let { return it }
                }
            }

            val activeTheme = repo.settingsStore.getActiveThemeSync()
            val isDark = repo.isDeviceDarkMode()
            val dynamicTokens = repo.resolveDynamicPaletteTokens(isDark)

            if (binding.isDynamicCalendar || binding.symbolId != null) {
                return IconRenderer.renderBuiltinUtilityIcon(
                    symbolId = binding.symbolId ?: "calendar",
                    label = binding.label,
                    config = activeTheme,
                    dynamicTokens = dynamicTokens,
                    isSystemDark = isDark,
                    sizePx = 224,
                    isDynamicCalendar = binding.isDynamicCalendar
                )
            }

            val source = repo.getExtractedSource(binding.targetPackageName, binding.label)
                ?: return null
            val override = repo.getPerAppOverrideSync(binding.targetPackageName)
            return IconRenderer.renderAppIcon(
                source = source,
                config = activeTheme,
                dynamicTokens = dynamicTokens,
                isSystemDark = isDark,
                override = override,
                sizePx = 224
            )
        }
    }
}
