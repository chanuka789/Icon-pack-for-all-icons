package com.iconpackforall.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iconpackforall.app.engine.PreviewWallpaper
import com.iconpackforall.app.ui.StudioViewModel
import com.iconpackforall.app.ui.components.AppIcon
import com.iconpackforall.app.ui.components.AppIconSheet
import com.iconpackforall.app.ui.components.EmptyState
import com.iconpackforall.app.ui.components.FilterPill
import com.iconpackforall.app.ui.components.IconCell
import com.iconpackforall.app.ui.components.IconGridCells
import com.iconpackforall.app.ui.components.ScreenHeader
import com.iconpackforall.app.ui.components.SearchField
import com.iconpackforall.app.ui.components.UtilityIcon
import com.iconpackforall.app.ui.components.matches

private enum class IconFilter(val label: String) { ALL("All"), INSTALLED("Installed"), SYSTEM("System apps"), CHANGED("Changed"), SYMBOLS("Folders and symbols") }

@Composable
fun IconsScreen(vm: StudioViewModel, wallpaper: PreviewWallpaper) {
    val config by vm.theme.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val overrides by vm.overrides.collectAsStateWithLifecycle()
    val night by vm.previewNight.collectAsStateWithLifecycle()
    val loading by vm.repository.isLoadingApps.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(IconFilter.ALL) }
    var openPackage by rememberSaveable { mutableStateOf<String?>(null) }

    val shown = remember(apps, query, filter, overrides) {
        apps.filter { app ->
            app.matches(query) && when (filter) {
                IconFilter.INSTALLED -> !app.isSystemApp
                IconFilter.SYSTEM -> app.isSystemApp
                IconFilter.CHANGED -> app.packageName in overrides
                else -> true
            }
        }
    }
    val symbols = remember(query) { vm.repository.utilityIcons.filter { it.matches(query) } }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Icons") {
            IconButton(onClick = vm::reloadApps, enabled = !loading) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload apps")
            }
            IconButton(onClick = vm::openBlankEditor) { Icon(Icons.Rounded.Add, contentDescription = "Create an icon") }
        }
        SearchField(query, { query = it }, "Search ${apps.size} apps", Modifier.padding(horizontal = 16.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconFilter.entries.forEach { option ->
                FilterPill(
                    if (option == IconFilter.CHANGED && overrides.isNotEmpty()) "Changed (${overrides.size})" else option.label,
                    selected = filter == option,
                    onClick = { filter = option }
                )
            }
        }

        LazyVerticalGrid(
            columns = IconGridCells,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp)
        ) {
            if (filter == IconFilter.SYMBOLS) {
                items(symbols, key = { it.id }) { item ->
                    IconCell(item.label, { vm.openEditor(vm.recipeFor(item)) }) {
                        UtilityIcon(vm.repository, item, config, night, Modifier.size(58.dp))
                    }
                }
            } else {
                items(shown, key = { it.packageName }) { app ->
                    IconCell(app.label, { openPackage = app.packageName }, marked = app.packageName in overrides) {
                        AppIcon(vm.repository, app, config, overrides[app.packageName], night, Modifier.size(58.dp))
                    }
                }
            }

            val empty = if (filter == IconFilter.SYMBOLS) symbols.isEmpty() else shown.isEmpty()
            if (empty) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    when {
                        loading && apps.isEmpty() -> Box(
                            Modifier.fillMaxWidth().padding(56.dp), contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }

                        query.isNotBlank() -> EmptyState(
                            "Nothing found", "No icon matches \"${query.trim()}\".", actionLabel = "Clear search",
                            onAction = { query = "" }
                        )

                        filter == IconFilter.CHANGED -> EmptyState(
                            "No changes yet",
                            "Tap any icon to redraw it, resize it or swap its colors. Your changes stay when you switch packs."
                        )

                        else -> EmptyState(
                            "No apps here", "Android didn't list any apps for this filter.", actionLabel = "Reload",
                            onAction = vm::reloadApps
                        )
                    }
                }
            }
        }
    }

    val open = apps.firstOrNull { it.packageName == openPackage }
    if (open != null) {
        AppIconSheet(
            vm = vm,
            app = open,
            config = config,
            override = overrides[open.packageName],
            night = night,
            wallpaper = wallpaper,
            onEdit = { openPackage = null; vm.openEditor(vm.recipeFor(open)) },
            onDismiss = { openPackage = null }
        )
    }
}
