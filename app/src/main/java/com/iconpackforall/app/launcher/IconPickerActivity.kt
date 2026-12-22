package com.iconpackforall.app.launcher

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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.core.content.FileProvider
import com.iconpackforall.app.IconPackApplication
import com.iconpackforall.app.data.local.AppSettingsState
import com.iconpackforall.app.ui.theme.IconPackTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Dynamic Launcher Icon Picker responding to `ACTION_PICK_ICON`, `ACTION_PICK`, and `ACTION_GET_CONTENT`.
 * Allows Nova, Lawnchair, Niagara, Smart Launcher, and Samsung Theme Park to pick any live
 * runtime-generated icon (from all installed apps, Dynamic Calendar, Folders, or Saved Library!).
 */
class IconPickerActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = (application as IconPackApplication).repository

        setContent {
            val settings by repo.settingsFlow.collectAsState(initial = AppSettingsState())
            val apps by repo.installedApps.collectAsState()
            val overrides by repo.perAppOverridesFlow.collectAsState(initial = emptyMap())
            val savedIcons by repo.savedIconsFlow.collectAsState(initial = emptyList())
            val scope = rememberCoroutineScope()

            var query by remember { mutableStateOf("") }
            var selectedTab by remember { mutableStateOf(0) } // 0 = All Apps, 1 = Saved, 2 = Folders & Utilities

            LaunchedEffect(Unit) {
                if (apps.isEmpty()) repo.refreshInstalledApps()
            }

            IconPackTheme(
                uiThemeMode = settings.uiThemeMode,
                useDynamicColor = settings.useDynamicColorUi
            ) {
                Scaffold(
                    topBar = {
                        TopAppBar(title = { Text("Pick Live Themed Icon") })
                    }
                ) { padding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                label = { Text("All Apps") }
                            )
                            FilterChip(
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                label = { Text("Saved (${savedIcons.size})") }
                            )
                            FilterChip(
                                selected = selectedTab == 2,
                                onClick = { selectedTab = 2 },
                                label = { Text("Folders & Utils") }
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            placeholder = { Text("Search icon…") }
                        )

                        Spacer(Modifier.height(12.dp))

                        when (selectedTab) {
                            0 -> {
                                val filtered = remember(apps, query) {
                                    if (query.isBlank()) apps
                                    else apps.filter { it.label.contains(query, ignoreCase = true) }
                                }
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(84.dp),
                                    contentPadding = PaddingValues(bottom = 24.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(filtered, key = { it.packageName }) { appInfo ->
                                        var bmp by remember(appInfo.packageName, settings.activeTheme) {
                                            mutableStateOf<Bitmap?>(null)
                                        }
                                        LaunchedEffect(appInfo.packageName, settings.activeTheme) {
                                            bmp = repo.renderInstalledAppIcon(
                                                app = appInfo,
                                                config = settings.activeTheme,
                                                override = overrides[appInfo.packageName],
                                                sizePx = 192
                                            )
                                        }
                                        PickerCell(bmp, appInfo.label) {
                                            scope.launch {
                                                val hiRes = repo.renderInstalledAppIcon(
                                                    app = appInfo,
                                                    config = settings.activeTheme,
                                                    override = overrides[appInfo.packageName],
                                                    sizePx = 256
                                                )
                                                if (hiRes != null) returnPickedBitmap(hiRes, appInfo.packageName)
                                            }
                                        }
                                    }
                                }
                            }

                            1 -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(84.dp),
                                    contentPadding = PaddingValues(bottom = 24.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(savedIcons, key = { it.id }) { entity ->
                                        var bmp by remember(entity.renderedPngPath) { mutableStateOf<Bitmap?>(null) }
                                        LaunchedEffect(entity.renderedPngPath) {
                                            bmp = repo.loadSavedBitmap(entity.renderedPngPath)
                                        }
                                        PickerCell(bmp, entity.label) {
                                            bmp?.let { picked ->
                                                scope.launch { returnPickedBitmap(picked, entity.label) }
                                            }
                                        }
                                    }
                                }
                            }

                            else -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(84.dp),
                                    contentPadding = PaddingValues(bottom = 24.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(repo.utilityIcons, key = { it.id }) { item ->
                                        var bmp by remember(item.id, settings.activeTheme) { mutableStateOf<Bitmap?>(null) }
                                        LaunchedEffect(item.id, settings.activeTheme) {
                                            bmp = repo.renderUtilityIcon(item, settings.activeTheme, sizePx = 192)
                                        }
                                        PickerCell(bmp, item.label) {
                                            scope.launch {
                                                val hiRes = repo.renderUtilityIcon(item, settings.activeTheme, sizePx = 256)
                                                returnPickedBitmap(hiRes, item.id)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun returnPickedBitmap(bitmap: Bitmap, nameHint: String) {
        val uri = withContext(Dispatchers.IO) {
            val exportDir = File(cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, "picked_${nameHint.hashCode()}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(this@IconPickerActivity, "$packageName.fileprovider", file)
        }

        val scaledForIntent = Bitmap.createScaledBitmap(bitmap, 192, 192, true)
        val resultIntent = Intent().apply {
            data = uri
            putExtra("icon", scaledForIntent)
            @Suppress("DEPRECATION")
            putExtra(Intent.EXTRA_SHORTCUT_ICON, scaledForIntent)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        setResult(RESULT_OK, resultIntent)
        finish()
    }
}

@androidx.compose.runtime.Composable
private fun PickerCell(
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
