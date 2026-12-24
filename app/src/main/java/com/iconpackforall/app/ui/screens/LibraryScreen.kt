package com.iconpackforall.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iconpackforall.app.data.local.CustomIconEntity
import com.iconpackforall.app.engine.PreviewWallpaper
import com.iconpackforall.app.ui.StudioViewModel
import com.iconpackforall.app.ui.components.EmptyState
import com.iconpackforall.app.ui.components.EnamelSheet
import com.iconpackforall.app.ui.components.FilterPill
import com.iconpackforall.app.ui.components.Hint
import com.iconpackforall.app.ui.components.IconCell
import com.iconpackforall.app.ui.components.IconGridCells
import com.iconpackforall.app.ui.components.InkButton
import com.iconpackforall.app.ui.components.PlateShape
import com.iconpackforall.app.ui.components.QuietButton
import com.iconpackforall.app.ui.components.SavedIcon
import com.iconpackforall.app.ui.components.ScreenHeader
import com.iconpackforall.app.ui.components.SegmentedChoice
import com.iconpackforall.app.ui.components.WallpaperBox
import com.iconpackforall.app.ui.components.pickPreviewApps
import com.iconpackforall.app.ui.components.rememberGalleryAccess
import java.time.LocalDate

@Composable
fun LibraryScreen(vm: StudioViewModel, wallpaper: PreviewWallpaper, onGoToStyle: () -> Unit) {
    val icons by vm.repository.savedIconsFlow.collectAsStateWithLifecycle(initialValue = null)
    val packs by vm.repository.themePresetsFlow.collectAsStateWithLifecycle(initialValue = null)
    val theme by vm.theme.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val night by vm.previewNight.collectAsStateWithLifecycle()
    val samples = remember(apps) { pickPreviewApps(apps, count = 4) }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showBackup by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Library") {
            IconButton(onClick = { showBackup = true }) {
                Icon(Icons.Rounded.ImportExport, contentDescription = "Back up and restore")
            }
            IconButton(onClick = vm::openBlankEditor) { Icon(Icons.Rounded.Add, contentDescription = "Create an icon") }
        }
        SegmentedChoice(
            listOf(0 to "Icons (${icons?.size ?: 0})", 1 to "Packs (${packs?.size ?: 0})"),
            tab, { tab = it }, Modifier.padding(horizontal = 16.dp)
        )

        if (tab == 0) {
            val all = icons
            if (all != null) {
                if (all.any { it.isFavorite }) {
                    FilterPill("Favorites", favoritesOnly, { favoritesOnly = !favoritesOnly }, Modifier.padding(horizontal = 16.dp), Role.Checkbox)
                }
                val shown = if (favoritesOnly && all.any { it.isFavorite }) all.filter { it.isFavorite } else all
                LazyVerticalGrid(
                    columns = IconGridCells,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 20.dp)
                ) {
                    items(shown, key = { it.id }) { entity ->
                        IconCell(entity.label, { openId = entity.id }, marked = entity.isFavorite) {
                            SavedIcon(vm.repository, entity, Modifier.size(58.dp))
                        }
                    }
                    if (shown.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(
                                "No saved icons yet",
                                "Make one from a photo, a symbol or a few letters, or save any app's icon from the Icons tab.",
                                actionLabel = "Create an icon", onAction = vm::openBlankEditor
                            )
                        }
                    }
                }
            }
        } else {
            val all = packs
            if (all != null) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(all, key = { it.id }) { entity ->
                        val config = remember(entity.configJson) { vm.repository.decodeThemePreset(entity) }
                        if (config != null) {
                            Box {
                                PackCard(
                                    vm, entity.name, config, config == theme, samples, night,
                                    onClick = { vm.usePack(config) }, modifier = Modifier.fillMaxWidth()
                                )
                                if (config != theme) {
                                    IconButton(onClick = { vm.deletePack(entity) }, modifier = Modifier.align(Alignment.BottomEnd)) {
                                        Icon(
                                            Icons.Rounded.Delete, contentDescription = "Delete ${entity.name}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (all.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyState(
                                "No saved packs yet",
                                "Design a style and save it here, so you can switch back to it with one tap.",
                                actionLabel = "Go to Style", onAction = onGoToStyle
                            )
                        }
                    }
                }
            }
        }
    }

    icons?.firstOrNull { it.id == openId }?.let { entity ->
        SavedIconSheet(vm, entity, wallpaper) { openId = null }
    }
    if (showBackup) BackupSheet(vm) { showBackup = false }
}

@Composable
private fun SavedIconSheet(
    vm: StudioViewModel,
    entity: CustomIconEntity,
    wallpaper: PreviewWallpaper,
    onDismiss: () -> Unit
) {
    val recipe = remember(entity.recipeJson) { vm.repository.decodeRecipe(entity) }
    val withGallery = rememberGalleryAccess(vm::notify)
    EnamelSheet(onDismiss) {
        WallpaperBox(wallpaper, Modifier.fillMaxWidth().height(160.dp).clip(PlateShape)) {
            SavedIcon(vm.repository, entity, Modifier.size(112.dp).align(Alignment.Center))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(entity.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.toggleFavorite(entity) }) {
                Icon(
                    if (entity.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (entity.isFavorite) "Remove from favorites" else "Add to favorites",
                    tint = if (entity.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (recipe != null) {
                InkButton("Edit", { onDismiss(); vm.openEditor(recipe, entity.id) }, Modifier.weight(1f), Icons.Rounded.Tune)
            }
            QuietButton("Pin to home", { vm.pinSavedIcon(entity); onDismiss() }, Modifier.weight(1f), Icons.Rounded.PushPin)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton(
                "Export PNG", { withGallery { vm.exportSavedIcon(entity); onDismiss() } },
                Modifier.weight(1f), Icons.Rounded.Download
            )
            QuietButton("Delete", { vm.deleteIcon(entity); onDismiss() }, Modifier.weight(1f), Icons.Rounded.Delete)
        }
    }
}

@Composable
private fun BackupSheet(vm: StudioViewModel, onDismiss: () -> Unit) {
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.backUp(uri)
        onDismiss()
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.restore(uri)
        onDismiss()
    }
    EnamelSheet(onDismiss) {
        Text("Back up and restore", style = MaterialTheme.typography.titleLarge)
        Text(
            "One file with your style, saved packs, saved icons and changed apps. Move it to a new phone or share it with a friend.",
            style = MaterialTheme.typography.bodyMedium
        )
        InkButton(
            "Save a backup", { create.launch("icon-pack-backup-${LocalDate.now()}.ipfa.json") },
            Modifier.fillMaxWidth(), Icons.Rounded.Save
        )
        QuietButton(
            "Restore from a file", { open.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
            Modifier.fillMaxWidth(), Icons.Rounded.FileOpen
        )
        Hint("Restoring replaces your current style and adds the rest. Photos used in icons are not part of the file.")
    }
}
