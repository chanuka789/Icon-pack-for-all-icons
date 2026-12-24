package com.iconpackforall.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iconpackforall.app.data.apps.InstalledAppInfo
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.BackgroundFillMode
import com.iconpackforall.app.engine.CuratedPalettes
import com.iconpackforall.app.engine.ForegroundExtractionMode
import com.iconpackforall.app.engine.IconFinish
import com.iconpackforall.app.engine.IconShape
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PreviewWallpaper
import com.iconpackforall.app.engine.StyleVariant
import com.iconpackforall.app.ui.StudioViewModel
import com.iconpackforall.app.ui.components.AppIcon
import com.iconpackforall.app.ui.components.ChosenBadge
import com.iconpackforall.app.ui.components.ColorSheet
import com.iconpackforall.app.ui.components.ColorWell
import com.iconpackforall.app.ui.components.DeckTabs
import com.iconpackforall.app.ui.components.EnamelTextField
import com.iconpackforall.app.ui.components.Hint
import com.iconpackforall.app.ui.components.HomeStage
import com.iconpackforall.app.ui.components.OptionRow
import com.iconpackforall.app.ui.components.QuietButton
import com.iconpackforall.app.ui.components.ScreenHeader
import com.iconpackforall.app.ui.components.SectionTitle
import com.iconpackforall.app.ui.components.SegmentedChoice
import com.iconpackforall.app.ui.components.SignalButton
import com.iconpackforall.app.ui.components.SliderRow
import com.iconpackforall.app.ui.components.ToggleRow
import com.iconpackforall.app.ui.components.UtilityIcon
import com.iconpackforall.app.ui.components.pickPreviewApps

private enum class Deck(val label: String) { PACKS("Packs"), COLOR("Color"), SHAPE("Shape"), SYMBOL("Symbol"), FINISH("Finish") }

enum class ColorSlot(val title: String) { BACKGROUND("Background"), BLEND("Blend into"), SYMBOL("Symbol") }

fun variantsFor(mode: AutoColorMode): List<StyleVariant> = when (mode) {
    AutoColorMode.AUTO_APP_DOMINANT, AutoColorMode.MATERIAL_YOU ->
        listOf(StyleVariant.TONAL_CONTAINER, StyleVariant.VIBRANT_FILLED)
    AutoColorMode.GOOGLE_COLORS ->
        listOf(StyleVariant.GOOGLE_SWEEP, StyleVariant.GOOGLE_RING, StyleVariant.GOOGLE_TONAL)
    AutoColorMode.DARK_OLED -> listOf(StyleVariant.OLED_BRAND_GLOW, StyleVariant.OLED_ACCENT_GLOW)
    AutoColorMode.CUSTOM_COLORS -> emptyList()
}

private fun IconThemeConfig.withColorMode(mode: AutoColorMode) = copy(
    colorMode = mode,
    variant = variantsFor(mode).firstOrNull() ?: StyleVariant.TONAL_CONTAINER,
    enableGlow = mode == AutoColorMode.DARK_OLED
)

@Composable
fun StyleScreen(
    vm: StudioViewModel,
    wallpaper: PreviewWallpaper,
    onBuild: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val config by vm.theme.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val overrides by vm.overrides.collectAsStateWithLifecycle()
    val night by vm.previewNight.collectAsStateWithLifecycle()
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()

    var deck by rememberSaveable { mutableStateOf(Deck.PACKS) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var colorSlot by rememberSaveable { mutableStateOf<ColorSlot?>(null) }

    // Option tiles are drawn with real apps from this phone
    val samples = remember(apps) { pickPreviewApps(apps, count = 4) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Style") {
            IconButton(onClick = vm::undo, enabled = canUndo) {
                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo last change")
            }
            IconButton(onClick = { naming = true }) {
                Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Save this style")
            }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") }
        }
        StageScaffold(
            deckKey = deck,
            stage = { modifier ->
                HomeStage(
                    repository = vm.repository,
                    apps = apps,
                    config = config,
                    overrides = overrides,
                    wallpaper = wallpaper,
                    night = night,
                    onToggleNight = { vm.setPreviewNight(!night) },
                    onNextWallpaper = vm::nextWallpaper,
                    modifier = modifier
                )
            },
            tabs = { DeckTabs(Deck.entries.map { it to it.label }, deck, { deck = it }, Modifier.padding(top = 6.dp)) },
            action = {
                SignalButton(
                    if (apps.isEmpty()) "Build icon pack" else "Build pack with ${apps.size} icons",
                    onClick = onBuild,
                    icon = Icons.Rounded.InstallMobile,
                    enabled = apps.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        ) {
            when (deck) {
                Deck.PACKS -> PacksDeck(vm, config, samples, night)
                Deck.COLOR -> ColorDeck(vm, config, samples, night, onPickColor = { colorSlot = it })
                Deck.SHAPE -> {
                    OptionRow(
                        IconShape.entries, config.shape, { it.displayName },
                        { shape -> vm.edit { it.copy(shape = shape) } }
                    ) { shape -> Sample(vm, samples, config.copy(shape = shape), night) }
                    SymbolSizeRow(vm, config)
                }
                Deck.SYMBOL -> SymbolDeck(vm, config, samples, night)
                Deck.FINISH -> {
                    OptionRow(
                        IconFinish.entries, config.finish, { it.displayName },
                        { finish -> vm.edit { it.copy(finish = finish) } }
                    ) { finish -> Sample(vm, samples, config.copy(finish = finish), night) }
                    ToggleRow("Rim", config.enableBorder, { on -> vm.edit { it.copy(enableBorder = on) } }, detail = "A fine line around each icon")
                    ToggleRow("Glow", config.enableGlow, { on -> vm.edit { it.copy(enableGlow = on) } }, detail = "Soft light behind the symbol")
                }
            }
        }
    }

    colorSlot?.let { slot ->
        ColorSheet(
            title = "${slot.title} color",
            initial = when (slot) {
                ColorSlot.BACKGROUND -> config.customBgColor
                ColorSlot.BLEND -> config.customBgGradientEnd
                ColorSlot.SYMBOL -> config.customFgColor
            },
            onPick = { color ->
                vm.editColors {
                    when (slot) {
                        ColorSlot.BACKGROUND -> it.copy(customBgColor = color)
                        ColorSlot.BLEND -> it.copy(customBgGradientEnd = color)
                        ColorSlot.SYMBOL -> it.copy(customFgColor = color)
                    }
                }
            },
            onDismiss = { colorSlot = null }
        )
    }

    if (naming) {
        NameDialog(
            title = "Save this style",
            label = "Name",
            initial = "",
            confirm = "Save",
            onConfirm = { vm.savePack(it); naming = false },
            onDismiss = { naming = false }
        )
    }
}

/** The icon used to illustrate an option: one of the person's own apps, or a symbol until those load. */
@Composable
private fun Sample(vm: StudioViewModel, samples: List<InstalledAppInfo>, config: IconThemeConfig, night: Boolean, index: Int = 0) {
    val app = samples.getOrNull(index)
    if (app != null) {
        AppIcon(vm.repository, app, config, null, night, Modifier.fillMaxSize(), sizePx = 144)
    } else {
        UtilityIcon(vm.repository, vm.repository.utilityIcons[8 + index], config, night, Modifier.fillMaxSize(), sizePx = 144)
    }
}

@Composable
private fun PacksDeck(vm: StudioViewModel, config: IconThemeConfig, samples: List<InstalledAppInfo>, night: Boolean) {
    val saved by vm.repository.themePresetsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    QuietButton("Surprise me", vm::shuffle, Modifier.fillMaxWidth(), Icons.Rounded.Shuffle)

    val mine = remember(saved) {
        saved.mapNotNull { entity -> vm.repository.decodeThemePreset(entity)?.let { entity.name to it } }
    }
    if (mine.isNotEmpty()) {
        SectionTitle("Yours")
        PackGrid(vm, mine, config, samples, night)
        SectionTitle("Ready-made")
    }
    PackGrid(vm, remember { CuratedPalettes.presets.map { it.name to it.config } }, config, samples, night)
}

@Composable
private fun PackGrid(
    vm: StudioViewModel,
    packs: List<Pair<String, IconThemeConfig>>,
    current: IconThemeConfig,
    samples: List<InstalledAppInfo>,
    night: Boolean
) {
    packs.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { (name, pack) ->
                PackCard(vm, name, pack, pack == current, samples, night, { vm.usePack(pack) }, Modifier.weight(1f))
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** A pack, shown as a strip of three real icons drawn in its style. */
@Composable
fun PackCard(
    vm: StudioViewModel,
    name: String,
    pack: IconThemeConfig,
    selected: Boolean,
    samples: List<InstalledAppInfo>,
    night: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (selected) scheme.tertiaryContainer else scheme.surfaceContainerHighest.copy(alpha = 0.55f))
            .border(if (selected) 2.5.dp else 0.dp, if (selected) scheme.tertiary else androidx.compose.ui.graphics.Color.Transparent, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { index ->
                    Box(Modifier.weight(1f, fill = false).widthIn(max = 48.dp).size(48.dp)) {
                        Sample(vm, samples, pack, night, index)
                    }
                }
            }
            Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected) ChosenBadge(Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun ColorDeck(
    vm: StudioViewModel,
    config: IconThemeConfig,
    samples: List<InstalledAppInfo>,
    night: Boolean,
    onPickColor: (ColorSlot) -> Unit
) {
    // Tiles always show the day look: with day/night switching on, every tile would be the same at night
    OptionRow(
        AutoColorMode.entries, config.colorMode, { it.displayName },
        { mode -> vm.editColors { it.withColorMode(mode) } }
    ) { mode -> Sample(vm, samples, config.withColorMode(mode).copy(autoDayNightSync = false), night = false) }
    Hint(config.colorMode.subtitle)

    val variants = variantsFor(config.colorMode)
    if (variants.isNotEmpty()) {
        SegmentedChoice(
            variants.map { it to it.displayName }, config.variant,
            { variant -> vm.editColors { it.copy(variant = variant) } }
        )
    }

    val custom = config.colorMode == AutoColorMode.CUSTOM_COLORS
    if (custom) {
        SegmentedChoice(
            listOf(BackgroundFillMode.SOLID, BackgroundFillMode.LINEAR_GRADIENT, BackgroundFillMode.RADIAL_GRADIENT)
                .map { it to it.displayName },
            config.bgFillMode,
            { fill -> vm.editColors { it.copy(bgFillMode = fill) } }
        )
    }
    if (custom || config.variant == StyleVariant.OLED_ACCENT_GLOW) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (custom) ColorWell("Background", config.customBgColor, { onPickColor(ColorSlot.BACKGROUND) }, Modifier.weight(1f))
            ColorWell("Symbol", config.customFgColor, { onPickColor(ColorSlot.SYMBOL) }, Modifier.weight(1f))
        }
        if (custom && config.bgFillMode != BackgroundFillMode.SOLID) {
            ColorWell("Blend into", config.customBgGradientEnd, { onPickColor(ColorSlot.BLEND) }, Modifier.fillMaxWidth())
        }
        if (custom && config.bgFillMode == BackgroundFillMode.LINEAR_GRADIENT) {
            SliderRow(
                "Direction", "${config.gradientAngleDeg.toInt()}°", config.gradientAngleDeg, 0f..360f,
                { angle -> vm.editColors("angle") { it.copy(gradientAngleDeg = angle) } }
            )
        }
    }
    if (config.colorMode != AutoColorMode.DARK_OLED) {
        ToggleRow(
            "Go dark at night", config.autoDayNightSync,
            { on -> vm.edit { it.copy(autoDayNightSync = on) } },
            detail = when (config.colorMode) {
                AutoColorMode.GOOGLE_COLORS, AutoColorMode.MATERIAL_YOU -> "Widgets use darker tiles when your phone is in dark mode"
                else -> "Widgets switch to the OLED look when your phone is in dark mode"
            }
        )
    }
}

@Composable
private fun SymbolSizeRow(vm: StudioViewModel, config: IconThemeConfig) {
    SliderRow(
        "Symbol size", "${(config.fgScale * 100).toInt()}%", config.fgScale, 0.52f..0.92f,
        { scale -> vm.edit("scale") { it.copy(fgScale = scale) } }
    )
}

@Composable
private fun SymbolDeck(vm: StudioViewModel, config: IconThemeConfig, samples: List<InstalledAppInfo>, night: Boolean) {
    OptionRow(
        ForegroundExtractionMode.entries, config.extractionMode, { it.displayName },
        { mode -> vm.edit { it.copy(extractionMode = mode) } }
    ) { mode -> Sample(vm, samples, config.copy(extractionMode = mode), night) }
    Hint(config.extractionMode.description)
    SymbolSizeRow(vm, config)
    ToggleRow(
        "Remove old backgrounds", config.stripLegacyBackground,
        { on -> vm.edit { it.copy(stripLegacyBackground = on) } }, detail = "Takes the square box off older and game icons"
    )
    ToggleRow(
        "Even out sizes", config.opticalNormalize,
        { on -> vm.edit { it.copy(opticalNormalize = on) } }, detail = "Makes small and large logos look equally big"
    )
    ToggleRow(
        "Keep symbols readable", config.autoContrastGuard,
        { on -> vm.edit { it.copy(autoContrastGuard = on) } }, detail = "Adjusts the symbol color if it would blend in"
    )
}

@Composable
fun NameDialog(
    title: String,
    label: String,
    initial: String,
    confirm: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(title) },
        text = { EnamelTextField(name, { name = it.take(32) }, label = label) },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onConfirm(name) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
