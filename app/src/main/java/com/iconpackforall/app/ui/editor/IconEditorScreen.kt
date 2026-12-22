package com.iconpackforall.app.ui.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.data.apps.InstalledAppInfo
import com.iconpackforall.app.data.export.IconExporter
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.BackgroundFillMode
import com.iconpackforall.app.engine.BuiltinSymbols
import com.iconpackforall.app.engine.ExtractedIconSource
import com.iconpackforall.app.engine.ForegroundExtractionMode
import com.iconpackforall.app.engine.ForegroundSourceType
import com.iconpackforall.app.engine.IconEditorRecipe
import com.iconpackforall.app.engine.IconFinish
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconShape
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.StyleVariant
import com.iconpackforall.app.launcher.ShortcutPinner
import com.iconpackforall.app.ui.components.ColorPickerBottomSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconEditorScreen(
    repository: IconPackRepository,
    initialRecipe: IconEditorRecipe
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val apps by repository.installedApps.collectAsState()

    var recipe by remember(initialRecipe) { mutableStateOf(initialRecipe) }
    var extractedSource by remember { mutableStateOf<ExtractedIconSource?>(null) }
    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBackdropIndex by remember { mutableStateOf(0) } // 0 = Dark, 1 = Light, 2 = Vibrant
    var showAppPickerSheet by remember { mutableStateOf(false) }
    var activeColorTarget by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            recipe = recipe.copy(
                sourceType = ForegroundSourceType.GALLERY_PHOTO,
                photoUriString = uri.toString()
            )
            scope.launch {
                photoBitmap = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            BitmapFactory.decodeStream(stream)
                        }
                    }.getOrNull()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (apps.isEmpty()) repository.refreshInstalledApps()
    }

    LaunchedEffect(recipe.targetPackageName) {
        extractedSource = if (recipe.targetPackageName.isNotBlank() && !recipe.targetPackageName.startsWith("utility.")) {
            repository.getExtractedSource(recipe.targetPackageName, recipe.label)
        } else {
            null
        }
    }

    LaunchedEffect(recipe, extractedSource, photoBitmap, previewBackdropIndex) {
        val isDark = previewBackdropIndex != 1
        previewBitmap = withContext(Dispatchers.Default) {
            IconRenderer.renderEditorRecipe(
                recipe = recipe,
                extractedSource = extractedSource,
                photoBitmap = photoBitmap,
                dynamicTokens = repository.resolveDynamicPaletteTokens(isDark),
                isSystemDark = isDark,
                sizePx = 320
            )
        }
    }

    val backdropBrush = when (previewBackdropIndex) {
        1 -> Brush.linearGradient(listOf(Color(0xFFF1F5F9), Color(0xFFE0E7FF)))
        2 -> Brush.linearGradient(listOf(Color(0xFF0EA5E9), Color(0xFF6366F1), Color(0xFFEC4899)))
        else -> Brush.linearGradient(listOf(Color(0xFF090B10), Color(0xFF1E293B)))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Icon Editor", fontWeight = FontWeight.Bold)
                    Text(
                        recipe.label.ifBlank { "Custom Icon" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                FilledTonalButton(
                    onClick = { showAppPickerSheet = true },
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick App")
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Live Preview Stage
            Card(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(backdropBrush)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = "Icon Preview",
                            modifier = Modifier.size(128.dp)
                        )
                    } else {
                        Box(modifier = Modifier.size(128.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = recipe.label.ifBlank { "Custom Icon" },
                        color = if (previewBackdropIndex == 1) Color(0xFF0F172A) else Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Dark", "Light", "Gradient").forEachIndexed { idx, name ->
                            FilterChip(
                                selected = previewBackdropIndex == idx,
                                onClick = { previewBackdropIndex = idx },
                                label = { Text(name) }
                            )
                        }
                    }
                }
            }

            // 2. Shortcut Label
            OutlinedTextField(
                value = recipe.label,
                onValueChange = { recipe = recipe.copy(label = it) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                label = { Text("Icon Label") }
            )

            // 3. Foreground Source Selector
            EditorSectionCard("Foreground Layer") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ForegroundSourceType.entries.forEach { src ->
                        FilterChip(
                            selected = recipe.sourceType == src,
                            onClick = { recipe = recipe.copy(sourceType = src) },
                            label = { Text(src.displayName) }
                        )
                    }
                }

                when (recipe.sourceType) {
                    ForegroundSourceType.REAL_APP_ICON -> {
                        if (recipe.targetPackageName.isBlank()) {
                            OutlinedButton(
                                onClick = { showAppPickerSheet = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Apps, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Select an Installed App to Theme")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ForegroundExtractionMode.entries.forEach { ext ->
                                FilterChip(
                                    selected = recipe.extractionMode == ext,
                                    onClick = { recipe = recipe.copy(extractionMode = ext) },
                                    label = { Text(ext.displayName) }
                                )
                            }
                        }
                    }

                    ForegroundSourceType.BUILTIN_SYMBOL -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BuiltinSymbols.all.forEach { sym ->
                                FilterChip(
                                    selected = recipe.symbolId == sym.id,
                                    onClick = { recipe = recipe.copy(symbolId = sym.id) },
                                    label = { Text(sym.label) }
                                )
                            }
                        }
                    }

                    ForegroundSourceType.EMOJI_OR_TEXT -> {
                        OutlinedTextField(
                            value = recipe.emojiOrText,
                            onValueChange = { recipe = recipe.copy(emojiOrText = it.take(3)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Emoji or 1–3 Letter Monogram") },
                            placeholder = { Text("★, 🚀, or AB") }
                        )
                    }

                    ForegroundSourceType.GALLERY_PHOTO -> {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (photoBitmap == null) "Pick Photo from Gallery" else "Change Selected Photo")
                        }
                    }

                    ForegroundSourceType.DYNAMIC_CALENDAR -> {
                        Text(
                            "Automatically draws today's live day of week & date number in your chosen shape and colors.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    "Foreground Scale / Padding (${(recipe.fgScale * 100).toInt()}%)",
                    style = MaterialTheme.typography.labelMedium
                )
                Slider(
                    value = recipe.fgScale,
                    onValueChange = { recipe = recipe.copy(fgScale = it) },
                    valueRange = 0.45f..0.95f
                )
            }

            // 4. Color Mode, Background & Gradient
            EditorSectionCard("Colors & Background") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AutoColorMode.entries.forEach { mode ->
                        FilterChip(
                            selected = recipe.colorMode == mode,
                            onClick = {
                                val variant = when (mode) {
                                    AutoColorMode.GOOGLE_COLORS -> StyleVariant.GOOGLE_SWEEP
                                    AutoColorMode.DARK_OLED -> StyleVariant.OLED_BRAND_GLOW
                                    else -> StyleVariant.TONAL_CONTAINER
                                }
                                recipe = recipe.copy(colorMode = mode, variant = variant)
                            },
                            label = { Text(mode.displayName) }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BackgroundFillMode.entries.forEach { fill ->
                        FilterChip(
                            selected = recipe.bgFillMode == fill,
                            onClick = { recipe = recipe.copy(bgFillMode = fill) },
                            label = { Text(fill.displayName) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditorColorSwatch("BG Start", recipe.bgColor, Modifier.weight(1f)) {
                        activeColorTarget = "bg"
                    }
                    if (recipe.bgFillMode == BackgroundFillMode.LINEAR_GRADIENT ||
                        recipe.bgFillMode == BackgroundFillMode.RADIAL_GRADIENT
                    ) {
                        EditorColorSwatch("BG End", recipe.bgGradientEnd, Modifier.weight(1f)) {
                            activeColorTarget = "bgEnd"
                        }
                    }
                    EditorColorSwatch("Icon Tint", recipe.fgColor, Modifier.weight(1f)) {
                        activeColorTarget = "fg"
                    }
                }

                if (recipe.bgFillMode == BackgroundFillMode.LINEAR_GRADIENT) {
                    Text(
                        "Gradient Angle (${recipe.gradientAngleDeg.toInt()}°)",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = recipe.gradientAngleDeg,
                        onValueChange = { recipe = recipe.copy(gradientAngleDeg = it) },
                        valueRange = 0f..360f
                    )
                }
            }

            // 5. Shape, Surface Finish & Compatibility Toggles
            EditorSectionCard("Shape, Finish & Compatibility") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconShape.entries.forEach { shape ->
                        FilterChip(
                            selected = recipe.shape == shape,
                            onClick = { recipe = recipe.copy(shape = shape) },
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
                            selected = recipe.finish == finish,
                            onClick = { recipe = recipe.copy(finish = finish) },
                            label = { Text(finish.displayName) }
                        )
                    }
                }

                EditorSwitchRow("Strip Legacy Solid Box", recipe.stripLegacyBackground) {
                    recipe = recipe.copy(stripLegacyBackground = it)
                }
                EditorSwitchRow("Optical Size Normalization", recipe.opticalNormalize) {
                    recipe = recipe.copy(opticalNormalize = it)
                }
                EditorSwitchRow("Auto Contrast Guardian", recipe.autoContrastGuard) {
                    recipe = recipe.copy(autoContrastGuard = it)
                }
                EditorSwitchRow("Invert Foreground / Background", recipe.invertContrast) {
                    recipe = recipe.copy(invertContrast = it)
                }
                EditorSwitchRow("Subtle Rim Border", recipe.enableBorder) {
                    recipe = recipe.copy(enableBorder = it)
                }
                EditorSwitchRow("Soft Glow Backdrop", recipe.enableGlow) {
                    recipe = recipe.copy(enableGlow = it)
                }
            }

            // 6. Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            val hiRes = withContext(Dispatchers.Default) {
                                IconRenderer.renderEditorRecipe(
                                    recipe = recipe,
                                    extractedSource = extractedSource,
                                    photoBitmap = photoBitmap,
                                    dynamicTokens = repository.resolveDynamicPaletteTokens(previewBackdropIndex != 1),
                                    isSystemDark = previewBackdropIndex != 1,
                                    sizePx = 512
                                )
                            }
                            repository.saveCustomIcon(recipe, hiRes, isFavorite = true)
                            Toast.makeText(context, "Saved \"${recipe.label}\" to Library!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Icon")
                }

                FilledTonalButton(
                    onClick = {
                        val bmp = previewBitmap ?: return@FilledTonalButton
                        val ok = ShortcutPinner.pinAppShortcut(
                            context = context,
                            targetPackageName = recipe.targetPackageName,
                            targetActivityName = recipe.targetActivityName,
                            label = recipe.label,
                            iconBitmap = bmp
                        )
                        Toast.makeText(
                            context,
                            if (ok) "Pinned shortcut to Home Screen!" else "Launcher blocked pinning — try 1×1 Widget!",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pin Shortcut")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val hiRes = withContext(Dispatchers.Default) {
                                IconRenderer.renderEditorRecipe(
                                    recipe = recipe,
                                    extractedSource = extractedSource,
                                    photoBitmap = photoBitmap,
                                    dynamicTokens = repository.resolveDynamicPaletteTokens(previewBackdropIndex != 1),
                                    isSystemDark = previewBackdropIndex != 1,
                                    sizePx = 512
                                )
                            }
                            val res = IconExporter.savePngToGallery(context, hiRes, "${recipe.label}_512.png")
                            Toast.makeText(
                                context,
                                if (res.isSuccess) "Exported 512px PNG to Pictures/IconPackForAllIcons" else "Export failed",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export PNG")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val isDark = previewBackdropIndex != 1
                            val tempConfig = IconThemeConfig(
                                colorMode = recipe.colorMode,
                                variant = recipe.variant,
                                shape = recipe.shape,
                                finish = recipe.finish,
                                extractionMode = recipe.extractionMode,
                                bgFillMode = recipe.bgFillMode,
                                customBgColor = recipe.bgColor,
                                customBgGradientEnd = recipe.bgGradientEnd,
                                gradientAngleDeg = recipe.gradientAngleDeg,
                                customFgColor = recipe.fgColor,
                                fgScale = recipe.fgScale,
                                enableGlow = recipe.enableGlow,
                                enableBorder = recipe.enableBorder,
                                stripLegacyBackground = recipe.stripLegacyBackground,
                                opticalNormalize = recipe.opticalNormalize,
                                autoContrastGuard = recipe.autoContrastGuard,
                                autoDayNightSync = false
                            )
                            val layers = withContext(Dispatchers.Default) {
                                IconRenderer.renderAdaptiveLayers(
                                    source = extractedSource,
                                    config = tempConfig,
                                    dynamicTokens = repository.resolveDynamicPaletteTokens(isDark),
                                    isSystemDark = isDark,
                                    sizePx = 512,
                                    symbolId = if (recipe.sourceType == ForegroundSourceType.BUILTIN_SYMBOL) recipe.symbolId else null
                                )
                            }
                            val res = IconExporter.saveAdaptiveSetToGallery(context, layers, recipe.label)
                            Toast.makeText(
                                context,
                                if (res.isSuccess) "Exported Adaptive Layers (FG + BG + Preview)!" else "Export failed",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Adaptive Set")
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    // Color picker modal
    activeColorTarget?.let { target ->
        val (title, initColor) = when (target) {
            "bg" -> "Background Start Color" to recipe.bgColor
            "bgEnd" -> "Gradient End Color" to recipe.bgGradientEnd
            else -> "Foreground Tint Color" to recipe.fgColor
        }
        ColorPickerBottomSheet(
            title = title,
            initialColor = initColor,
            onColorSelected = { color ->
                recipe = when (target) {
                    "bg" -> recipe.copy(bgColor = color, colorMode = AutoColorMode.CUSTOM_COLORS)
                    "bgEnd" -> recipe.copy(bgGradientEnd = color, colorMode = AutoColorMode.CUSTOM_COLORS)
                    else -> recipe.copy(fgColor = color, colorMode = AutoColorMode.CUSTOM_COLORS)
                }
            },
            onDismiss = { activeColorTarget = null }
        )
    }

    // Target App Picker Sheet
    if (showAppPickerSheet) {
        AppPickerModalSheet(
            apps = apps,
            onSelect = { app ->
                recipe = recipe.copy(
                    targetPackageName = app.packageName,
                    targetActivityName = app.activityName,
                    label = app.label,
                    sourceType = ForegroundSourceType.REAL_APP_ICON
                )
                showAppPickerSheet = false
            },
            onDismiss = { showAppPickerSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerModalSheet(
    apps: List<InstalledAppInfo>,
    onSelect: (InstalledAppInfo) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter { it.label.contains(query, ignoreCase = true) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("Choose Installed App", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Search apps…") }
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.height(340.dp)) {
                items(filtered, key = { it.packageName }) { app ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(app) }
                            .padding(vertical = 10.dp, horizontal = 8.dp)
                    ) {
                        Text(app.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun EditorColorSwatch(
    label: String,
    color: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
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
private fun EditorSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
