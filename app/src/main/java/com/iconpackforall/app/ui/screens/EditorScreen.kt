package com.iconpackforall.app.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.BackgroundFillMode
import com.iconpackforall.app.engine.BuiltinSymbols
import com.iconpackforall.app.engine.ExtractedIconSource
import com.iconpackforall.app.engine.ForegroundExtractionMode
import com.iconpackforall.app.engine.ForegroundSourceType
import com.iconpackforall.app.engine.Graphemes
import com.iconpackforall.app.engine.IconEditorRecipe
import com.iconpackforall.app.engine.IconFinish
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconShape
import com.iconpackforall.app.engine.PreviewWallpaper
import com.iconpackforall.app.engine.StyleVariant
import com.iconpackforall.app.ui.EditorSession
import com.iconpackforall.app.ui.StudioViewModel
import com.iconpackforall.app.ui.components.AppIcon
import com.iconpackforall.app.ui.components.ColorSheet
import com.iconpackforall.app.ui.components.ColorWell
import com.iconpackforall.app.ui.components.DeckTabs
import com.iconpackforall.app.ui.components.EnamelSheet
import com.iconpackforall.app.ui.components.EnamelTextField
import com.iconpackforall.app.ui.components.Hint
import com.iconpackforall.app.ui.components.InkButton
import com.iconpackforall.app.ui.components.OptionRow
import com.iconpackforall.app.ui.components.OptionTile
import com.iconpackforall.app.ui.components.PlateShape
import com.iconpackforall.app.ui.components.QuietButton
import com.iconpackforall.app.ui.components.RenderedIcon
import com.iconpackforall.app.ui.components.ScreenHeader
import com.iconpackforall.app.ui.components.SearchField
import com.iconpackforall.app.ui.components.SegmentedChoice
import com.iconpackforall.app.ui.components.SignalButton
import com.iconpackforall.app.ui.components.SliderRow
import com.iconpackforall.app.ui.components.StageButton
import com.iconpackforall.app.ui.components.ToggleRow
import com.iconpackforall.app.ui.components.WallpaperBox
import com.iconpackforall.app.ui.components.matches
import com.iconpackforall.app.ui.components.rememberGalleryAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class EditorDeck(val label: String) { PICTURE("Picture"), COLOR("Color"), SHAPE("Shape"), FINISH("Finish"), NAME("Name") }

/** Designs a single icon. Same stage and deck as the Style screen, with one big icon on stage. */
@Composable
fun EditorScreen(vm: StudioViewModel, session: EditorSession, wallpaper: PreviewWallpaper) {
    val recipe = session.recipe
    val night by vm.previewNight.collectAsStateWithLifecycle()
    val withGallery = rememberGalleryAccess(vm::notify)

    var deck by rememberSaveable { mutableStateOf(EditorDeck.PICTURE) }
    var colorSlot by rememberSaveable { mutableStateOf<ColorSlot?>(null) }
    var choosingApp by rememberSaveable { mutableStateOf(false) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    var source by remember { mutableStateOf<ExtractedIconSource?>(null) }
    LaunchedEffect(recipe.targetPackageName) {
        val pkg = recipe.targetPackageName
        source = if (pkg.isBlank() || pkg.startsWith("utility.")) null else vm.repository.getExtractedSource(pkg, recipe.label)
    }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(recipe.photoUriString) {
        photo = recipe.photoUriString?.let { vm.repository.loadSavedBitmap(it) }
    }
    suspend fun draw(option: IconEditorRecipe, sizePx: Int): Bitmap = withContext(Dispatchers.Default) {
        IconRenderer.renderEditorRecipe(
            option, source, photo, vm.repository.resolveDynamicPaletteTokens(night), night, sizePx
        )
    }

    val leave = { if (session.hasChanges) confirmLeave = true else vm.closeEditor() }
    BackHandler(onBack = leave)

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(if (session.savedId == null) "New icon" else "Edit icon", onBack = leave) {
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More") }
                DropdownMenu(menuOpen, { menuOpen = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    DropdownMenuItem(
                        { Text("Export as PNG") }, { menuOpen = false; withGallery { vm.exportIconPng(recipe, night) } },
                        leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, contentDescription = null) }
                    )
                    DropdownMenuItem(
                        { Text("Export adaptive layers") }, { menuOpen = false; withGallery { vm.exportIconLayers(recipe, night) } },
                        leadingIcon = { Icon(Icons.Rounded.Layers, contentDescription = null) }
                    )
                }
            }
        }
        StageScaffold(
            deckKey = deck,
            stage = { modifier ->
                WallpaperBox(wallpaper, modifier.clip(PlateShape)) { tint ->
                    Row(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                        StageButton(
                            if (night) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            if (night) "Show the day look" else "Show the night look", tint
                        ) { vm.setPreviewNight(!night) }
                        StageButton(Icons.Rounded.Wallpaper, "Next wallpaper", tint, vm::nextWallpaper)
                    }
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        RenderedIcon(
                            recipe, source, photo, night, contentDescription = "Preview of ${recipe.label}",
                            modifier = Modifier.size(136.dp)
                        ) { draw(recipe, 420) }
                        Text(
                            recipe.label, color = tint, style = MaterialTheme.typography.titleSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            },
            tabs = { DeckTabs(EditorDeck.entries.map { it to it.label }, deck, { deck = it }, Modifier.padding(top = 6.dp)) },
            action = {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .navigationBarsPadding(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuietButton("Pin to home", { vm.pinIcon(recipe, night) }, Modifier.weight(1f), Icons.Rounded.PushPin)
                    SignalButton("Save", { vm.saveEditedIcon(night) }, Modifier.weight(1f), Icons.Rounded.Save)
                }
            }
        ) {
            val sample: @Composable (IconEditorRecipe) -> Unit = { option ->
                RenderedIcon(option, source, photo, night, contentDescription = null, modifier = Modifier.fillMaxSize()) { draw(option, 144) }
            }
            when (deck) {
                EditorDeck.PICTURE -> PictureDeck(vm, recipe, sample) { choosingApp = true }
                EditorDeck.COLOR -> EditorColorDeck(vm, recipe, sample) { colorSlot = it }
                EditorDeck.SHAPE -> {
                    OptionRow(IconShape.entries, recipe.shape, { it.displayName }, { s -> vm.editRecipe { it.copy(shape = s) } }) {
                        sample(recipe.copy(shape = it))
                    }
                    PictureSizeRow(vm, recipe)
                }
                EditorDeck.FINISH -> {
                    OptionRow(IconFinish.entries, recipe.finish, { it.displayName }, { f -> vm.editRecipe { it.copy(finish = f) } }) {
                        sample(recipe.copy(finish = it))
                    }
                    ToggleRow("Rim", recipe.enableBorder, { on -> vm.editRecipe { it.copy(enableBorder = on) } })
                    ToggleRow("Glow", recipe.enableGlow, { on -> vm.editRecipe { it.copy(enableGlow = on) } })
                    ToggleRow("Swap colors", recipe.invertContrast, { on -> vm.editRecipe { it.copy(invertContrast = on) } })
                    ToggleRow(
                        "Keep symbols readable", recipe.autoContrastGuard,
                        { on -> vm.editRecipe { it.copy(autoContrastGuard = on) } }
                    )
                }
                EditorDeck.NAME -> {
                    EnamelTextField(recipe.label, { name -> vm.editRecipe { it.copy(label = name.take(40)) } }, label = "Name under the icon")
                    val target = recipe.targetPackageName
                    val opens = vm.apps.collectAsStateWithLifecycle().value.firstOrNull { it.packageName == target }
                    Hint(
                        when {
                            opens != null -> "When pinned, it opens ${opens.label}."
                            target.startsWith("utility.dynamic_calendar") -> "When pinned, it opens your calendar."
                            else -> "It doesn't open an app yet. Choose which one it should open."
                        }
                    )
                    QuietButton(if (opens == null) "Choose an app" else "Choose another app", { choosingApp = true }, Modifier.fillMaxWidth(), Icons.Rounded.Apps)
                }
            }
        }
    }

    colorSlot?.let { slot ->
        ColorSheet(
            "${slot.title} color",
            when (slot) {
                ColorSlot.BACKGROUND -> recipe.bgColor
                ColorSlot.BLEND -> recipe.bgGradientEnd
                ColorSlot.SYMBOL -> recipe.fgColor
            },
            onPick = { color ->
                vm.editRecipe {
                    when (slot) {
                        ColorSlot.BACKGROUND -> it.copy(bgColor = color)
                        ColorSlot.BLEND -> it.copy(bgGradientEnd = color)
                        ColorSlot.SYMBOL -> it.copy(fgColor = color)
                    }
                }
            },
            onDismiss = { colorSlot = null }
        )
    }
    if (choosingApp) {
        AppChooserSheet(vm, onDismiss = { choosingApp = false }) { pkg, activity, label ->
            vm.editRecipe {
                it.copy(
                    targetPackageName = pkg,
                    targetActivityName = activity,
                    label = label,
                    // From the Picture tab the app is the artwork; from the Name tab it is only what opens
                    sourceType = if (deck == EditorDeck.PICTURE) ForegroundSourceType.REAL_APP_ICON else it.sourceType
                )
            }
            choosingApp = false
        }
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Discard changes?") },
            text = { Text("${recipe.label} has changes you haven't saved.") },
            confirmButton = { TextButton({ confirmLeave = false; vm.closeEditor() }) { Text("Discard") } },
            dismissButton = { TextButton({ confirmLeave = false }) { Text("Keep editing") } }
        )
    }
}

@Composable
private fun PictureSizeRow(vm: StudioViewModel, recipe: IconEditorRecipe) {
    if (recipe.sourceType == ForegroundSourceType.GALLERY_PHOTO) return // a photo always fills the icon
    SliderRow("Picture size", "${(recipe.fgScale * 100).toInt()}%", recipe.fgScale, 0.45f..0.98f, { v -> vm.editRecipe { it.copy(fgScale = v) } })
}

@Composable
private fun PictureDeck(
    vm: StudioViewModel,
    recipe: IconEditorRecipe,
    sample: @Composable (IconEditorRecipe) -> Unit,
    onChooseApp: () -> Unit
) {
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.importPhoto(uri)
    }
    val launchPicker = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    OptionRow(
        ForegroundSourceType.entries, recipe.sourceType, { it.displayName },
        { type -> vm.editRecipe { it.copy(sourceType = type) } }
    ) { type ->
        when {
            // Nothing to show yet: hint at what belongs here
            type == ForegroundSourceType.REAL_APP_ICON &&
                (recipe.targetPackageName.isBlank() || recipe.targetPackageName.startsWith("utility.")) ->
                Icon(Icons.Rounded.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            type == ForegroundSourceType.GALLERY_PHOTO && recipe.photoUriString == null ->
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> sample(recipe.copy(sourceType = type))
        }
    }

    when (recipe.sourceType) {
        ForegroundSourceType.REAL_APP_ICON -> {
            val hasApp = recipe.targetPackageName.isNotBlank() && !recipe.targetPackageName.startsWith("utility.")
            if (hasApp) {
                OptionRow(
                    ForegroundExtractionMode.entries, recipe.extractionMode, { it.displayName },
                    { mode -> vm.editRecipe { it.copy(extractionMode = mode) } }
                ) { sample(recipe.copy(extractionMode = it)) }
                QuietButton("Choose another app", onChooseApp, Modifier.fillMaxWidth(), Icons.Rounded.Apps)
                PictureSizeRow(vm, recipe)
                ToggleRow("Remove old background", recipe.stripLegacyBackground, { on -> vm.editRecipe { it.copy(stripLegacyBackground = on) } })
                ToggleRow("Fit to size", recipe.opticalNormalize, { on -> vm.editRecipe { it.copy(opticalNormalize = on) } })
            } else {
                InkButton("Choose an app", onChooseApp, Modifier.fillMaxWidth(), Icons.Rounded.Apps)
            }
        }

        ForegroundSourceType.BUILTIN_SYMBOL -> {
            BuiltinSymbols.all.chunked(5).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { symbol ->
                        OptionTile(
                            symbol.label, recipe.symbolId == symbol.id,
                            { vm.editRecipe { it.copy(symbolId = symbol.id) } }, Modifier.weight(1f)
                        ) { sample(recipe.copy(symbolId = symbol.id)) }
                    }
                    repeat(5 - line.size) { Box(Modifier.weight(1f)) }
                }
            }
            PictureSizeRow(vm, recipe)
        }

        ForegroundSourceType.EMOJI_OR_TEXT -> {
            EnamelTextField(
                recipe.emojiOrText, { typed -> vm.editRecipe { it.copy(emojiOrText = Graphemes.take(typed, 3)) } },
                label = "Up to three letters or emoji"
            )
            PictureSizeRow(vm, recipe)
        }

        ForegroundSourceType.GALLERY_PHOTO -> {
            if (recipe.photoUriString == null) {
                InkButton("Choose a photo", launchPicker, Modifier.fillMaxWidth(), Icons.Rounded.PhotoLibrary)
            } else {
                QuietButton("Choose another photo", launchPicker, Modifier.fillMaxWidth(), Icons.Rounded.PhotoLibrary)
            }
            Hint("The photo is cropped to your icon shape and stays on this phone.")
        }

        ForegroundSourceType.DYNAMIC_CALENDAR -> {
            Hint("Shows today's date here. A saved or pinned picture keeps the day it was made. For a date that changes, add an icon widget and choose Live Calendar.")
            PictureSizeRow(vm, recipe)
        }
    }
}

@Composable
private fun EditorColorDeck(
    vm: StudioViewModel,
    recipe: IconEditorRecipe,
    sample: @Composable (IconEditorRecipe) -> Unit,
    onPickColor: (ColorSlot) -> Unit
) {
    fun IconEditorRecipe.with(mode: AutoColorMode) = copy(
        colorMode = mode,
        variant = variantsFor(mode).firstOrNull() ?: StyleVariant.TONAL_CONTAINER,
        enableGlow = mode == AutoColorMode.DARK_OLED
    )
    OptionRow(
        AutoColorMode.entries, recipe.colorMode, { if (it == AutoColorMode.AUTO_APP_DOMINANT) "App color" else it.displayName },
        { mode -> vm.editRecipe { it.with(mode) } }
    ) { sample(recipe.with(it)) }

    val variants = variantsFor(recipe.colorMode)
    if (variants.isNotEmpty()) {
        SegmentedChoice(variants.map { it to it.displayName }, recipe.variant, { v -> vm.editRecipe { it.copy(variant = v) } })
    }
    SegmentedChoice(BackgroundFillMode.entries.map { it to it.displayName }, recipe.bgFillMode, { f -> vm.editRecipe { it.copy(bgFillMode = f) } })

    val custom = recipe.colorMode == AutoColorMode.CUSTOM_COLORS
    val blends = recipe.bgFillMode == BackgroundFillMode.LINEAR_GRADIENT || recipe.bgFillMode == BackgroundFillMode.RADIAL_GRADIENT
    if (custom || recipe.variant == StyleVariant.OLED_ACCENT_GLOW) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (custom && recipe.bgFillMode != BackgroundFillMode.TRANSPARENT) {
                ColorWell("Background", recipe.bgColor, { onPickColor(ColorSlot.BACKGROUND) }, Modifier.weight(1f))
            }
            ColorWell("Symbol", recipe.fgColor, { onPickColor(ColorSlot.SYMBOL) }, Modifier.weight(1f))
        }
        if (custom && blends) ColorWell("Blend into", recipe.bgGradientEnd, { onPickColor(ColorSlot.BLEND) }, Modifier.fillMaxWidth())
    }
    if (recipe.bgFillMode == BackgroundFillMode.LINEAR_GRADIENT) {
        SliderRow("Direction", "${recipe.gradientAngleDeg.toInt()}°", recipe.gradientAngleDeg, 0f..360f, { a -> vm.editRecipe { it.copy(gradientAngleDeg = a) } })
    }
}

@Composable
private fun AppChooserSheet(vm: StudioViewModel, onDismiss: () -> Unit, onChoose: (String, String, String) -> Unit) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    val config by vm.theme.collectAsStateWithLifecycle()
    val overrides by vm.overrides.collectAsStateWithLifecycle()
    val night by vm.previewNight.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(apps, query) { apps.filter { it.matches(query) } }

    EnamelSheet(onDismiss) {
        Text("Choose an app", style = MaterialTheme.typography.titleLarge)
        SearchField(query, { query = it }, "Search ${apps.size} apps")
        // Fixed height: the sheet itself scrolls, and the list must not change size while typing
        LazyColumn(Modifier.fillMaxWidth().height(380.dp)) {
            items(shown, key = { it.packageName }) { app ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onChoose(app.packageName, app.activityName, app.label) }
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AppIcon(vm.repository, app, config, overrides[app.packageName], night, Modifier.size(46.dp))
                    Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
