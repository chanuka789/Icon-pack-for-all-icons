package com.iconpackforall.app.launcher.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.iconpackforall.app.IconPackApplication
import com.iconpackforall.app.data.local.WidgetBindingEntity
import com.iconpackforall.app.ui.components.IconChooserScreen
import com.iconpackforall.app.ui.components.ToggleRow
import kotlinx.coroutines.launch

/** Setup shown when an icon widget is placed: choose an app, a saved icon, or a live calendar/symbol. */
class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        enableEdgeToEdge()

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val repo = (application as IconPackApplication).repository
        setContent {
            var showLabel by rememberSaveable { mutableStateOf(true) }
            IconChooserScreen(
                repository = repo,
                title = "Icon widget",
                onClose = { finish() },
                onPickApp = { app ->
                    save(
                        WidgetBindingEntity(
                            appWidgetId = appWidgetId,
                            targetPackageName = app.packageName,
                            targetActivityName = app.activityName,
                            label = app.label,
                            showLabel = showLabel
                        )
                    )
                },
                onPickSaved = { entity ->
                    save(
                        WidgetBindingEntity(
                            appWidgetId = appWidgetId,
                            targetPackageName = entity.targetPackageName,
                            targetActivityName = entity.targetActivityName,
                            label = entity.label,
                            customIconId = entity.id,
                            showLabel = showLabel
                        )
                    )
                },
                onPickSystem = { item ->
                    save(
                        WidgetBindingEntity(
                            appWidgetId = appWidgetId,
                            targetPackageName = item.id,
                            targetActivityName = "",
                            label = item.label,
                            isDynamicCalendar = item.isDynamicCalendar,
                            symbolId = item.symbolId,
                            showLabel = showLabel
                        )
                    )
                },
                header = { ToggleRow("Show the name under the icon", showLabel, { showLabel = it }) }
            )
        }
    }

    private fun save(binding: WidgetBindingEntity) {
        lifecycleScope.launch { saveAndFinish(binding) }
    }

    private suspend fun saveAndFinish(binding: WidgetBindingEntity) {
        val repo = (application as IconPackApplication).repository
        repo.database.widgetBindingDao().upsert(binding)
        AppIconWidgetProvider.updateSingleWidget(
            this,
            AppWidgetManager.getInstance(this),
            appWidgetId
        )
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_OK, result)
        finish()
    }
}
