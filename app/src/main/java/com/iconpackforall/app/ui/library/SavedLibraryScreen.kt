package com.iconpackforall.app.ui.library

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.data.local.CustomIconEntity
import com.iconpackforall.app.engine.IconEditorRecipe
import com.iconpackforall.app.launcher.ShortcutPinner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedLibraryScreen(
    repository: IconPackRepository,
    onEditSavedRecipe: (IconEditorRecipe) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val savedIcons by repository.savedIconsFlow.collectAsState(initial = emptyList())
    val favorites by repository.favoriteIconsFlow.collectAsState(initial = emptyList())
    val presets by repository.themePresetsFlow.collectAsState(initial = emptyList())
    val overrides by repository.perAppOverridesFlow.collectAsState(initial = emptyMap())

    var selectedTab by remember { mutableStateOf(0) } // 0=Saved, 1=Favorites, 2=Presets, 3=Overrides

    val exportRecipeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = repository.exportThemeRecipeBundleJson()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        }
                        true
                    }.getOrDefault(false)
                }
                Toast.makeText(
                    context,
                    if (ok) "Exported .ipfa Theme Recipe Backup!" else "Export failed",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val importRecipeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                }
                if (raw != null) {
                    val result = repository.importThemeRecipeBundleJson(raw)
                    Toast.makeText(
                        context,
                        if (result.isSuccess) "Imported Theme Recipe & Overrides!" else "Invalid .ipfa recipe file",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Saved Library", fontWeight = FontWeight.Bold)
                    Text(
                        "${savedIcons.size} icons • ${presets.size} presets • ${overrides.size} overrides",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Offline .ipfa Recipe Backup / Import Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { exportRecipeLauncher.launch("icon_pack_theme.ipfa.json") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Backup Recipe")
                    }
                    FilledTonalButton(
                        onClick = { importRecipeLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import Recipe")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = selectedTab == 0, onClick = { selectedTab = 0 }, label = { Text("Icons") })
                FilterChip(selected = selectedTab == 1, onClick = { selectedTab = 1 }, label = { Text("Favorites") })
                FilterChip(selected = selectedTab == 2, onClick = { selectedTab = 2 }, label = { Text("Presets") })
                FilterChip(selected = selectedTab == 3, onClick = { selectedTab = 3 }, label = { Text("Overrides") })
            }

            when (selectedTab) {
                0, 1 -> {
                    val list = if (selectedTab == 0) savedIcons else favorites
                    if (list.isEmpty()) {
                        EmptyLibraryBanner(
                            if (selectedTab == 0) "No saved icons yet. Save icons from Pack Studio or Icon Editor!"
                            else "No favorite icons yet. Tap the heart on any saved icon."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(list, key = { it.id }) { entity ->
                                SavedIconRow(
                                    repository = repository,
                                    entity = entity,
                                    onEdit = {
                                        repository.decodeRecipe(entity)?.let(onEditSavedRecipe)
                                    },
                                    onPin = { bmp ->
                                        val ok = ShortcutPinner.pinAppShortcut(
                                            context = context,
                                            targetPackageName = entity.targetPackageName,
                                            targetActivityName = entity.targetActivityName,
                                            label = entity.label,
                                            iconBitmap = bmp
                                        )
                                        Toast.makeText(
                                            context,
                                            if (ok) "Pinned ${entity.label}!" else "Pin declined by launcher",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onToggleFav = {
                                        scope.launch { repository.toggleFavorite(entity.id, !entity.isFavorite) }
                                    },
                                    onDelete = {
                                        scope.launch { repository.deleteCustomIcon(entity) }
                                    }
                                )
                            }
                        }
                    }
                }

                2 -> {
                    if (presets.isEmpty()) {
                        EmptyLibraryBanner("No saved theme presets yet. Tap the Bookmark icon in Pack Studio to save your favorite styles!")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(presets, key = { it.id }) { preset ->
                                val decoded = remember(preset.configJson) { repository.decodeThemePreset(preset) }
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(preset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            if (decoded != null) {
                                                Text(
                                                    "${decoded.colorMode.displayName} • ${decoded.shape.displayName} • ${decoded.finish.displayName}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Row {
                                            FilledTonalButton(
                                                onClick = {
                                                    if (decoded != null) {
                                                        scope.launch {
                                                            repository.updateActiveTheme(decoded)
                                                            Toast.makeText(
                                                                context,
                                                                "Applied \"${preset.name}\" & synced widgets!",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Apply")
                                            }
                                            IconButton(onClick = { scope.launch { repository.deleteThemePreset(preset.id) } }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    val overrideList = overrides.values.toList()
                    if (overrideList.isEmpty()) {
                        EmptyLibraryBanner("No per-app overrides yet. Tap any app in Pack Studio to apply a 1-tap fix (e.g., Original Color, Edge Outline, Invert Contrast).")
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(overrideList, key = { it.packageName }) { ov ->
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ov.packageName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                            val summary = buildList {
                                                ov.extractionMode?.let { add(it.displayName) }
                                                if (ov.invertContrast) add("Inverted")
                                                if (ov.useDynamicCalendar) add("Live Calendar")
                                            }.joinToString(" • ").ifBlank { "Custom tweak" }
                                            Text(
                                                summary,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { scope.launch { repository.clearPerAppOverride(ov.packageName) } }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Remove Override")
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

@Composable
private fun SavedIconRow(
    repository: IconPackRepository,
    entity: CustomIconEntity,
    onEdit: () -> Unit,
    onPin: (Bitmap) -> Unit,
    onToggleFav: () -> Unit,
    onDelete: () -> Unit
) {
    var bmp by remember(entity.renderedPngPath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(entity.renderedPngPath) {
        bmp = repository.loadSavedBitmap(entity.renderedPngPath)
    }

    Card(shape = RoundedCornerShape(16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp!!.asImageBitmap(),
                    contentDescription = entity.label,
                    modifier = Modifier.size(52.dp)
                )
            } else {
                Spacer(Modifier.size(52.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(entity.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    entity.targetPackageName.ifBlank { "Standalone Icon" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onToggleFav) {
                Icon(
                    if (entity.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (entity.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit")
            }
            IconButton(onClick = { bmp?.let(onPin) }) {
                Icon(Icons.Rounded.PushPin, contentDescription = "Pin")
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete")
            }
        }
    }
}

@Composable
private fun EmptyLibraryBanner(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
