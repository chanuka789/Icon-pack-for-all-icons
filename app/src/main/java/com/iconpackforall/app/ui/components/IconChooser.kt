package com.iconpackforall.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.data.apps.InstalledAppInfo
import com.iconpackforall.app.data.apps.UtilityIconItem
import com.iconpackforall.app.data.local.CustomIconEntity
import com.iconpackforall.app.ui.theme.IconPackTheme

val IconGridCells = GridCells.Adaptive(minSize = 80.dp)

/**
 * Full-screen icon chooser shown to launchers and to the widget setup. Same search, tabs and grid as the
 * main app, so picking an icon feels the same wherever it starts.
 */
@Composable
fun IconChooserScreen(
    repository: IconPackRepository,
    title: String,
    onClose: () -> Unit,
    onPickApp: (InstalledAppInfo) -> Unit,
    onPickSaved: (CustomIconEntity) -> Unit,
    onPickSystem: (UtilityIconItem) -> Unit,
    header: @Composable () -> Unit = {}
) {
    val stored by repository.settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    val settings = stored ?: return
    val apps by repository.installedApps.collectAsStateWithLifecycle()
    val overrides by repository.perAppOverridesFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val saved by repository.savedIconsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val night = repository.isDeviceDarkMode()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { if (apps.isEmpty()) repository.refreshInstalledApps() }

    IconPackTheme(settings.uiThemeMode, settings.useDynamicColorUi, settings.activeTheme.shape) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                ScreenHeader(title, onBack = onClose, backIcon = Icons.Rounded.Close)
                Column(
                    Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    header()
                    SegmentedChoice(listOf(0 to "Apps", 1 to "Saved", 2 to "Folders and system"), tab, { tab = it })
                    SearchField(query, { query = it }, "Search icons")
                }
                Spacer(Modifier.height(6.dp))

                val shownApps = remember(apps, query) { apps.filter { it.matches(query) } }
                val shownSaved = remember(saved, query) { saved.filter { it.label.contains(query.trim(), true) } }
                val shownSystem = remember(query) { repository.utilityIcons.filter { it.matches(query) } }
                val nothing = when (tab) {
                    0 -> shownApps.isEmpty() && apps.isNotEmpty()
                    1 -> shownSaved.isEmpty()
                    else -> shownSystem.isEmpty()
                }
                LazyVerticalGrid(
                    columns = IconGridCells,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 12.dp, end = 12.dp,
                        bottom = 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    )
                ) {
                    if (nothing) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            if (tab == 1 && query.isBlank()) {
                                EmptyState("No saved icons yet", "Icons you save in the app show up here.")
                            } else {
                                EmptyState("Nothing found", "No icon matches \"${query.trim()}\".")
                            }
                        }
                    }
                    when (tab) {
                        0 -> items(shownApps, key = { it.packageName }) { app ->
                            IconCell(app.label, { onPickApp(app) }) {
                                AppIcon(repository, app, settings.activeTheme, overrides[app.packageName], night, Modifier.size(58.dp))
                            }
                        }
                        1 -> items(shownSaved, key = { it.id }) { entity ->
                            IconCell(entity.label, { onPickSaved(entity) }) { SavedIcon(repository, entity, Modifier.size(58.dp)) }
                        }
                        else -> items(shownSystem, key = { it.id }) { item ->
                            IconCell(item.label, { onPickSystem(item) }) {
                                UtilityIcon(repository, item, settings.activeTheme, night, Modifier.size(58.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SavedIcon(
    repository: IconPackRepository,
    entity: CustomIconEntity,
    modifier: Modifier = Modifier,
    onLoaded: (Bitmap) -> Unit = {}
) = RenderedIcon(entity.renderedPngPath, contentDescription = null, modifier = modifier) {
    repository.loadSavedBitmap(entity.renderedPngPath)?.also(onLoaded)
}

fun InstalledAppInfo.matches(query: String): Boolean {
    val q = query.trim()
    return q.isEmpty() || label.contains(q, ignoreCase = true) || packageName.contains(q, ignoreCase = true)
}

fun UtilityIconItem.matches(query: String): Boolean {
    val q = query.trim()
    return q.isEmpty() || label.contains(q, ignoreCase = true) || category.contains(q, ignoreCase = true)
}
