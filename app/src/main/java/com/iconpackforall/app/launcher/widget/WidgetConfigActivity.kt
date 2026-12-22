package com.iconpackforall.app.launcher.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.IconPackApplication
import com.iconpackforall.app.data.local.WidgetBindingEntity
import com.iconpackforall.app.ui.theme.IconPackTheme
import kotlinx.coroutines.launch

/**
 * Configuration activity shown when placing a 1x1 Badge-Free Home Screen Icon Widget.
 * Allows selecting any installed app, a Dynamic Live Calendar, or a matching Folder/Utility icon.
 */
class WidgetConfigActivity : ComponentActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)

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
            val settings by repo.settingsFlow.collectAsState(initial = com.iconpackforall.app.data.local.AppSettingsState())
            val apps by repo.installedApps.collectAsState()
            val overrides by repo.perAppOverridesFlow.collectAsState(initial = emptyMap())
            val scope = rememberCoroutineScope()

            var query by remember { mutableStateOf("") }
            var showLabel by remember { mutableStateOf(true) }
            var selectedTab by remember { mutableStateOf(0) } // 0 = Installed Apps, 1 = Dynamic & Folders

            LaunchedEffect(Unit) {
                if (apps.isEmpty()) repo.refreshInstalledApps()
            }

            IconPackTheme(
                uiThemeMode = settings.uiThemeMode,
                useDynamicColor = settings.useDynamicColorUi
            ) {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("Configure 1×1 Badge-Free Icon") }
                        )
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Show app name under icon",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Switch(checked = showLabel, onCheckedChange = { showLabel = it })
                        }

                        Spacer(Modifier.height(8.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                label = { Text("Installed Apps (${apps.size})") }
                            )
                            FilterChip(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                label = { Text("Dynamic Calendar & Folders") }
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            placeholder = { Text("Search apps or utility icons…") }
                        )

                        Spacer(Modifier.height(12.dp))

                        if (selectedTab == 0) {
                            val filtered = remember(apps, query) {
                                if (query.isBlank()) apps
                                else apps.filter {
                                    it.label.contains(query, ignoreCase = true) ||
                                        it.packageName.contains(query, ignoreCase = true)
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 84.dp),
                                contentPadding = PaddingValues(bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filtered, key = { it.packageName }) { appInfo ->
                                    var bmp by remember(appInfo.packageName, settings.activeTheme, overrides[appInfo.packageName]) {
                                        mutableStateOf<Bitmap?>(null)
                                    }
                                    LaunchedEffect(appInfo.packageName, settings.activeTheme, overrides[appInfo.packageName]) {
                                        bmp = repo.renderInstalledAppIcon(
                                            app = appInfo,
                                            config = settings.activeTheme,
                                            override = overrides[appInfo.packageName],
                                            sizePx = 160
                                        )
                                    }
                                    WidgetPickCell(
                                        bitmap = bmp,
                                        label = appInfo.label,
                                        onClick = {
                                            scope.launch {
                                                saveAndFinish(
                                                    WidgetBindingEntity(
                                                        appWidgetId = appWidgetId,
                                                        targetPackageName = appInfo.packageName,
                                                        targetActivityName = appInfo.activityName,
                                                        label = appInfo.label,
                                                        showLabel = showLabel
                                                    )
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        } else {
                            val filtered = remember(query) {
                                if (query.isBlank()) repo.utilityIcons
                                else repo.utilityIcons.filter {
                                    it.label.contains(query, ignoreCase = true) ||
                                        it.category.contains(query, ignoreCase = true)
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 84.dp),
                                contentPadding = PaddingValues(bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filtered, key = { it.id }) { item ->
                                    var bmp by remember(item.id, settings.activeTheme) {
                                        mutableStateOf<Bitmap?>(null)
                                    }
                                    LaunchedEffect(item.id, settings.activeTheme) {
                                        bmp = repo.renderUtilityIcon(item, settings.activeTheme, sizePx = 160)
                                    }
                                    WidgetPickCell(
                                        bitmap = bmp,
                                        label = item.label,
                                        onClick = {
                                            scope.launch {
                                                saveAndFinish(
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
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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

@Composable
private fun WidgetPickCell(
    bitmap: Bitmap?,
    label: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = label,
                modifier = Modifier.size(56.dp)
            )
        } else {
            Spacer(Modifier.size(56.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
