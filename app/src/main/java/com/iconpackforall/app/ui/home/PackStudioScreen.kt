package com.iconpackforall.app.ui.home

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.data.apps.InstalledAppInfo
import com.iconpackforall.app.data.apps.UtilityIconItem
import com.iconpackforall.app.data.export.IconExporter
import com.iconpackforall.app.data.local.AppSettingsState
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.BackgroundFillMode
import com.iconpackforall.app.engine.CuratedPalettes
import com.iconpackforall.app.engine.ForegroundExtractionMode
import com.iconpackforall.app.engine.ForegroundSourceType
import com.iconpackforall.app.engine.IconEditorRecipe
import com.iconpackforall.app.engine.IconFinish
import com.iconpackforall.app.engine.IconShape
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.engine.StyleVariant
import com.iconpackforall.app.launcher.ShortcutPinner
import com.iconpackforall.app.ui.components.AppIconQuickActionSheet
import com.iconpackforall.app.ui.components.BuildThemeParkPackDialog
import com.iconpackforall.app.ui.components.ColorPickerBottomSheet
import com.iconpackforall.app.ui.components.LiveHomeScreenPreview
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackStudioScreen(
    repository: IconPackRepository,
    onOpenEditorForApp: (InstalledAppInfo) -> Unit,
    onOpenEditorForUtility: (UtilityIconItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by repository.settingsFlow.collectAsState(initial = AppSettingsState())
    val apps by repository.installedApps.collectAsState()
    val isLoading by repository.isLoadingApps.collectAsState()
    val overrides by repository.perAppOverridesFlow.collectAsState(initial = emptyMap())

    val config = settings.activeTheme
    var previewDarkIcons by remember { mutableStateOf(repository.isDeviceDarkMode()) }
    var searchQuery by remember { mutableStateOf("") }
    var showUtilityTab by remember { mutableStateOf(false) }
    var showAdvancedEngine by remember { mutableStateOf(false) }
    var selectedAppForSheet by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var activeColorPickerTarget by remember { mutableStateOf<String?>(null) } // "bg", "bgEnd", "fg"
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showBuildPackDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (apps.isEmpty()) {
            repository.refreshInstalledApps()
        }
    }

    val filteredApps = remember(apps, searchQuery) {
        if (searchQuery.isBlank()) apps
        else apps.filter {
            it.label.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true)
        }
    }

    val filteredUtilities = remember(searchQuery) {
        if (searchQuery.isBlank()) repository.utilityIcons
        else repository.utilityIcons.filter {
            it.label.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true)
        }
    }

    fun updateConfig(transform: (IconThemeConfig) -> IconThemeConfig) {
        scope.launch { repository.updateActiveTheme(transform(config)) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Icon Pack For All Icons", fontWeight = FontWeight.Bold)
                    Text(
                        "${apps.size} apps auto-themed • ${config.colorMode.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                IconButton(onClick = { showSavePresetDialog = true }) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save Preset")
                }
                IconButton(onClick = { scope.launch { repository.refreshInstalledApps(forceReloadIcons = true) } }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Apps")
                }
            }
        )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 86.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Live Home Screen Preview
            item(span = { GridItemSpan(maxLineSpan) }) {
                LiveHomeScreenPreview(
                    repository = repository,
                    apps = apps,
                    config = config,
                    overrides = overrides,
                    wallpaper = settings.previewWallpaper,
                    previewDarkIcons = previewDarkIcons,
                    onTogglePreviewDark = { previewDarkIcons = !previewDarkIcons },
                    onSelectWallpaper = { wp -> scope.launch { repository.setPreviewWallpaper(wp) } }
                )
            }

            // 1b. Primary One-Tap CTA to compile & install this custom icon pack for Samsung Theme Park & Launchers
            item(span = { GridItemSpan(maxLineSpan) }) {
                Button(
                    onClick = { showBuildPackDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save & Build Pack for Theme Park (${apps.size} icons)")
                }
            }

            // 2. Curated Palettes Carousel
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Quick Curated Packs",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CuratedPalettes.presets.forEach { preset ->
                            Card(
                                modifier = Modifier
                                    .width(148.dp)
                                    .clickable {
                                        scope.launch {
                                            repository.updateActiveTheme(preset.config)
                                            Toast.makeText(context, "Applied ${preset.name}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                )
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        preset.previewSwatches.forEach { swatch ->
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(swatch))
                                                    .border(0.5.dp, Color.Gray.copy(alpha = 0.35f), CircleShape)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        preset.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                    Text(
                                        preset.description,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Auto-Generation Color Modes + Sub-Variants + Custom Colors
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Auto Icon Color Engine",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AutoColorMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = config.colorMode == mode,
                                    onClick = {
                                        val defaultVariant = when (mode) {
                                            AutoColorMode.GOOGLE_COLORS -> StyleVariant.GOOGLE_SWEEP
                                            AutoColorMode.DARK_OLED -> StyleVariant.OLED_BRAND_GLOW
                                            else -> StyleVariant.TONAL_CONTAINER
                                        }
                                        updateConfig {
                                            it.copy(
                                                colorMode = mode,
                                                variant = defaultVariant,
                                                enableGlow = mode == AutoColorMode.DARK_OLED
                                            )
                                        }
                                    },
                                    label = { Text(mode.displayName) }
                                )
                            }
                        }

                        // Contextual Sub-variants for the selected color mode
                        val variants = when (config.colorMode) {
                            AutoColorMode.AUTO_APP_DOMINANT, AutoColorMode.MATERIAL_YOU ->
                                listOf(StyleVariant.TONAL_CONTAINER, StyleVariant.VIBRANT_FILLED)
                            AutoColorMode.GOOGLE_COLORS ->
                                listOf(StyleVariant.GOOGLE_SWEEP, StyleVariant.GOOGLE_RING, StyleVariant.GOOGLE_TONAL)
                            AutoColorMode.DARK_OLED ->
                                listOf(StyleVariant.OLED_BRAND_GLOW, StyleVariant.OLED_ACCENT_GLOW)
                            AutoColorMode.CUSTOM_COLORS -> emptyList()
                        }
                        if (variants.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                variants.forEach { variant ->
                                    FilterChip(
                                        selected = config.variant == variant,
                                        onClick = { updateConfig { it.copy(variant = variant) } },
                                        label = { Text(variant.displayName) }
                                    )
                                }
                            }
                        }

                        // Custom color swatches when in Custom Colors or OLED Accent Glow mode
                        if (config.colorMode == AutoColorMode.CUSTOM_COLORS ||
                            (config.colorMode == AutoColorMode.DARK_OLED && config.variant == StyleVariant.OLED_ACCENT_GLOW)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (config.colorMode == AutoColorMode.CUSTOM_COLORS) {
                                    ColorButtonPill(
                                        label = "BG Color",
                                        color = config.customBgColor,
                                        onClick = { activeColorPickerTarget = "bg" },
                                        modifier = Modifier.weight(1f)
                                    )
                                    ColorButtonPill(
                                        label = "Gradient",
                                        color = config.customBgGradientEnd,
                                        onClick = { activeColorPickerTarget = "bgEnd" },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                ColorButtonPill(
                                    label = "Icon Tint",
                                    color = config.customFgColor,
                                    onClick = { activeColorPickerTarget = "fg" },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (config.colorMode == AutoColorMode.CUSTOM_COLORS) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(BackgroundFillMode.SOLID, BackgroundFillMode.LINEAR_GRADIENT, BackgroundFillMode.RADIAL_GRADIENT).forEach { fill ->
                                        FilterChip(
                                            selected = config.bgFillMode == fill,
                                            onClick = { updateConfig { it.copy(bgFillMode = fill) } },
                                            label = { Text(fill.displayName) }
                                        )
                                    }
                                }
                            }
                        }

                        // Icon Shape Row
                        Text("Shape & Surface Finish", style = MaterialTheme.typography.labelMedium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconShape.entries.forEach { shape ->
                                FilterChip(
                                    selected = config.shape == shape,
                                    onClick = { updateConfig { it.copy(shape = shape) } },
                                    label = { Text(shape.displayName) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconFinish.entries.forEach { finish ->
                                FilterChip(
                                    selected = config.finish == finish,
                                    onClick = { updateConfig { it.copy(finish = finish) } },
                                    label = { Text(finish.displayName) }
                                )
                            }
                        }

                        // Expandable Universal "All Icons" Compatibility Controls
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showAdvancedEngine = !showAdvancedEngine }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Universal All-Icons Engine & Day/Night Sync",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Icon(
                                if (showAdvancedEngine) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null
                            )
                        }

                        if (showAdvancedEngine) {
                            Text("Foreground Extraction Mode", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ForegroundExtractionMode.entries.forEach { ext ->
                                    FilterChip(
                                        selected = config.extractionMode == ext,
                                        onClick = { updateConfig { it.copy(extractionMode = ext) } },
                                        label = { Text(ext.displayName) }
                                    )
                                }
                            }

                            Text(
                                "Icon Glyph Scale (${(config.fgScale * 100).toInt()}%)",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Slider(
                                value = config.fgScale,
                                onValueChange = { v -> updateConfig { it.copy(fgScale = v) } },
                                valueRange = 0.52f..0.92f
                            )

                            EngineToggleRow(
                                title = "Strip Legacy Solid Backgrounds",
                                subtitle = "Removes solid square boxes on older & game icons",
                                checked = config.stripLegacyBackground,
                                onCheckedChange = { c -> updateConfig { it.copy(stripLegacyBackground = c) } }
                            )
                            EngineToggleRow(
                                title = "Optical Size Normalization",
                                subtitle = "Balances tiny & oversized logos to uniform weight",
                                checked = config.opticalNormalize,
                                onCheckedChange = { c -> updateConfig { it.copy(opticalNormalize = c) } }
                            )
                            EngineToggleRow(
                                title = "Auto Contrast Guardian",
                                subtitle = "Prevents low-contrast invisible foreground glyphs",
                                checked = config.autoContrastGuard,
                                onCheckedChange = { c -> updateConfig { it.copy(autoContrastGuard = c) } }
                            )
                            EngineToggleRow(
                                title = "Auto Day / Night Icon Pack Sync",
                                subtitle = "Automatically switches to OLED Dark at night",
                                checked = config.autoDayNightSync,
                                onCheckedChange = { c -> updateConfig { it.copy(autoDayNightSync = c) } }
                            )
                            EngineToggleRow(
                                title = "Subtle Rim Border & Glow",
                                subtitle = "Adds crisp border highlight",
                                checked = config.enableBorder,
                                onCheckedChange = { c -> updateConfig { it.copy(enableBorder = c) } }
                            )
                            EngineToggleRow(
                                title = "Neon Glow Backdrop",
                                subtitle = "Soft halo behind foreground glyph",
                                checked = config.enableGlow,
                                onCheckedChange = { c -> updateConfig { it.copy(enableGlow = c) } }
                            )
                        }
                    }
                }
            }

            // 4. Search Bar & Installed Apps / Folders Tabs
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showUtilityTab,
                            onClick = { showUtilityTab = false },
                            label = { Text("Installed Apps (${apps.size})") }
                        )
                        FilterChip(
                            selected = showUtilityTab,
                            onClick = { showUtilityTab = true },
                            label = { Text("Folders & System (${repository.utilityIcons.size})") }
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        placeholder = {
                            Text(if (showUtilityTab) "Search folders & system icons…" else "Search any installed app…")
                        }
                    )
                }
            }

            // 5. Loading / Grid Items
            if (isLoading && apps.isEmpty() && !showUtilityTab) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (!showUtilityTab) {
                items(filteredApps, key = { it.packageName }) { appInfo ->
                    var themedBmp by remember(appInfo.packageName, config, overrides[appInfo.packageName], previewDarkIcons) {
                        mutableStateOf<Bitmap?>(null)
                    }
                    LaunchedEffect(appInfo.packageName, config, overrides[appInfo.packageName], previewDarkIcons) {
                        themedBmp = repository.renderInstalledAppIcon(
                            app = appInfo,
                            config = config,
                            override = overrides[appInfo.packageName],
                            isSystemDark = previewDarkIcons,
                            sizePx = 176
                        )
                    }
                    val hasOverride = overrides.containsKey(appInfo.packageName)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedAppForSheet = appInfo }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            if (themedBmp != null) {
                                Image(
                                    bitmap = themedBmp!!.asImageBitmap(),
                                    contentDescription = appInfo.label,
                                    modifier = Modifier.size(58.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                            }
                            if (hasOverride) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = appInfo.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(filteredUtilities, key = { it.id }) { item ->
                    var utilBmp by remember(item.id, config, previewDarkIcons) {
                        mutableStateOf<Bitmap?>(null)
                    }
                    LaunchedEffect(item.id, config, previewDarkIcons) {
                        utilBmp = repository.renderUtilityIcon(item, config, previewDarkIcons, sizePx = 176)
                    }
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenEditorForUtility(item) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (utilBmp != null) {
                            Image(
                                bitmap = utilBmp!!.asImageBitmap(),
                                contentDescription = item.label,
                                modifier = Modifier.size(58.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    // Color Picker Modal Sheet
    activeColorPickerTarget?.let { target ->
        val (title, initColor) = when (target) {
            "bg" -> "Choose Background Color" to config.customBgColor
            "bgEnd" -> "Choose Gradient End Color" to config.customBgGradientEnd
            else -> "Choose Icon Tint Color" to config.customFgColor
        }
        ColorPickerBottomSheet(
            title = title,
            initialColor = initColor,
            onColorSelected = { chosen ->
                updateConfig {
                    when (target) {
                        "bg" -> it.copy(customBgColor = chosen)
                        "bgEnd" -> it.copy(customBgGradientEnd = chosen)
                        else -> it.copy(customFgColor = chosen)
                    }
                }
            },
            onDismiss = { activeColorPickerTarget = null }
        )
    }

    // App Quick Action + 1-Tap Override Bottom Sheet
    selectedAppForSheet?.let { app ->
        var originalBmp by remember(app.packageName) { mutableStateOf<Bitmap?>(null) }
        var themedBmp by remember(app.packageName, config, overrides[app.packageName], previewDarkIcons) {
            mutableStateOf<Bitmap?>(null)
        }
        LaunchedEffect(app.packageName, config, overrides[app.packageName], previewDarkIcons) {
            originalBmp = repository.getExtractedSource(app.packageName, app.label)?.fullBitmap
            themedBmp = repository.renderInstalledAppIcon(
                app = app,
                config = config,
                override = overrides[app.packageName],
                isSystemDark = previewDarkIcons,
                sizePx = 256
            )
        }
        AppIconQuickActionSheet(
            app = app,
            originalBitmap = originalBmp,
            themedBitmap = themedBmp,
            currentOverride = overrides[app.packageName],
            onUpdateOverride = { ov -> scope.launch { repository.savePerAppOverride(ov) } },
            onClearOverride = { scope.launch { repository.clearPerAppOverride(app.packageName) } },
            onOpenInEditor = {
                selectedAppForSheet = null
                onOpenEditorForApp(app)
            },
            onPinShortcut = {
                val bmp = themedBmp ?: return@AppIconQuickActionSheet
                val ok = ShortcutPinner.pinAppShortcut(
                    context = context,
                    targetPackageName = app.packageName,
                    targetActivityName = app.activityName,
                    label = app.label,
                    iconBitmap = bmp
                )
                Toast.makeText(
                    context,
                    if (ok) "Pinned ${app.label} to Home Screen!" else "Launcher declined shortcut pinning — try 1×1 Widget!",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onSaveFavorite = {
                val bmp = themedBmp ?: return@AppIconQuickActionSheet
                scope.launch {
                    val recipe = IconEditorRecipe(
                        targetPackageName = app.packageName,
                        targetActivityName = app.activityName,
                        label = app.label,
                        sourceType = ForegroundSourceType.REAL_APP_ICON,
                        colorMode = config.colorMode,
                        variant = config.variant,
                        shape = config.shape,
                        finish = config.finish,
                        extractionMode = overrides[app.packageName]?.extractionMode ?: config.extractionMode,
                        bgFillMode = config.bgFillMode,
                        bgColor = config.customBgColor,
                        bgGradientEnd = config.customBgGradientEnd,
                        fgColor = config.customFgColor,
                        fgScale = config.fgScale,
                        enableGlow = config.enableGlow,
                        enableBorder = config.enableBorder
                    )
                    repository.saveCustomIcon(recipe, bmp, isFavorite = true)
                    Toast.makeText(context, "Saved ${app.label} to Library!", Toast.LENGTH_SHORT).show()
                }
            },
            onExportPng = {
                scope.launch {
                    val hiRes = repository.renderInstalledAppIcon(
                        app = app,
                        config = config,
                        override = overrides[app.packageName],
                        isSystemDark = previewDarkIcons,
                        sizePx = 512
                    ) ?: return@launch
                    val res = IconExporter.savePngToGallery(context, hiRes, "${app.label}_icon.png")
                    Toast.makeText(
                        context,
                        if (res.isSuccess) "Saved 512px PNG to Pictures/IconPackForAllIcons" else "Export failed",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onDismiss = { selectedAppForSheet = null }
        )
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Save Current Pack Preset") },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { presetNameInput = it },
                    singleLine = true,
                    label = { Text("Preset Name") },
                    placeholder = { Text("e.g., My Google Pastel Pack") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = presetNameInput.ifBlank { "${config.colorMode.displayName} Pack" }
                        scope.launch {
                            repository.saveThemePreset(name, config)
                            Toast.makeText(context, "Saved preset \"$name\"", Toast.LENGTH_SHORT).show()
                        }
                        presetNameInput = ""
                        showSavePresetDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBuildPackDialog) {
        BuildThemeParkPackDialog(
            repository = repository,
            config = config,
            overrides = overrides,
            isDarkPreview = previewDarkIcons,
            appCount = apps.size,
            onDismiss = { showBuildPackDialog = false }
        )
    }
}

@Composable
private fun ColorButtonPill(
    label: String,
    color: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(color))
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

@Composable
private fun EngineToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
