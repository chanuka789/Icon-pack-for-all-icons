package com.iconpackforall.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.data.apps.InstalledAppInfo
import com.iconpackforall.app.engine.BuiltinSymbols
import com.iconpackforall.app.engine.ForegroundExtractionMode
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.engine.PreviewWallpaper
import com.iconpackforall.app.ui.StudioViewModel

/** Everything you can do with one app's icon: compare, fix it for the pack, or take it elsewhere. */
@Composable
fun AppIconSheet(
    vm: StudioViewModel,
    app: InstalledAppInfo,
    config: IconThemeConfig,
    override: PerAppOverride?,
    night: Boolean,
    wallpaper: PreviewWallpaper,
    onEdit: () -> Unit,
    onDismiss: () -> Unit
) {
    val current = override ?: PerAppOverride(app.packageName)
    val withGallery = rememberGalleryAccess(vm::notify)
    // While dragging, only this sheet's picture follows; the pack is updated on release
    var draftScale by remember(current.scaleBoost) { mutableFloatStateOf(current.scaleBoost) }
    val shown = current.copy(scaleBoost = draftScale)
    var original by remember(app.packageName) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(app.packageName) {
        original = vm.repository.getExtractedSource(app.packageName, app.label)?.fullBitmap?.asImageBitmap()
    }

    EnamelSheet(onDismiss) {
        WallpaperBox(
            wallpaper,
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(PlateShape)
        ) { tint ->
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(64.dp)) {
                    original?.let { Image(it, contentDescription = "Original icon", modifier = Modifier.fillMaxSize()) }
                }
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
                RenderedIcon(
                    app.packageName, config, shown, night,
                    contentDescription = "Icon in your pack",
                    modifier = Modifier.size(104.dp)
                ) { vm.repository.renderInstalledAppIcon(app, config, shown, night, 320) }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Hint(if (override == null) "Follows your pack" else "Changed by you")
            }
            if (override != null) {
                TextButton(onClick = { vm.clearOverride(app.packageName, app.label) }) { Text("Reset") }
            }
        }

        SectionTitle("How it is drawn")
        val calendar = current.useDynamicCalendar || IconRenderer.isLikelyCalendarPackage(app.packageName)
        OptionRow(
            options = ForegroundExtractionMode.entries,
            selected = if (current.customSymbolId != null || calendar) null
            else current.extractionMode ?: config.extractionMode,
            label = { it.displayName },
            onSelect = { mode ->
                vm.setOverride(
                    current.copy(
                        extractionMode = mode.takeIf { it != config.extractionMode },
                        customSymbolId = null,
                        useDynamicCalendar = false
                    )
                )
            }
        ) { mode ->
            val option = PerAppOverride(app.packageName, extractionMode = mode, invertContrast = current.invertContrast)
            AppIcon(vm.repository, app, config, option, night, Modifier.fillMaxSize(), sizePx = 144)
        }

        SectionTitle("Or use a symbol")
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BuiltinSymbols.all.forEach { symbol ->
                OptionTile(
                    label = symbol.label,
                    selected = current.customSymbolId == symbol.id,
                    onClick = {
                        vm.setOverride(
                            current.copy(customSymbolId = symbol.id.takeIf { it != current.customSymbolId })
                        )
                    },
                    modifier = Modifier.width(66.dp)
                ) {
                    val option = PerAppOverride(
                        app.packageName, customSymbolId = symbol.id, invertContrast = current.invertContrast
                    )
                    AppIcon(vm.repository, app, config, option, night, Modifier.fillMaxSize(), sizePx = 144)
                }
            }
        }

        SliderRow(
            title = "Size",
            valueLabel = "${(draftScale * 100).toInt()}%",
            value = draftScale,
            range = 0.7f..1.3f,
            onChange = { draftScale = it },
            onFinished = {
                // Snaps back to "no change" near the middle
                val snapped = if (kotlin.math.abs(draftScale - 1f) < 0.03f) 1f else draftScale
                draftScale = snapped
                vm.setOverride(current.copy(scaleBoost = snapped))
            }
        )
        ToggleRow("Swap colors", current.invertContrast, { vm.setOverride(current.copy(invertContrast = it)) })
        if (!IconRenderer.isLikelyCalendarPackage(app.packageName)) {
            ToggleRow(
                "Show today's date", current.useDynamicCalendar,
                { vm.setOverride(current.copy(useDynamicCalendar = it, customSymbolId = null)) },
                detail = "For calendar apps"
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InkButton("Open in editor", onEdit, Modifier.weight(1f), Icons.Rounded.Tune)
            QuietButton(
                "Pin to home",
                { vm.pinIcon(vm.recipeFor(app), night); onDismiss() },
                Modifier.weight(1f), Icons.Rounded.PushPin
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton(
                "Save",
                { vm.saveIcon(vm.recipeFor(app), night); onDismiss() },
                Modifier.weight(1f), Icons.Rounded.BookmarkAdd
            )
            QuietButton(
                "Export PNG",
                { withGallery { vm.exportIconPng(vm.recipeFor(app), night); onDismiss() } },
                Modifier.weight(1f), Icons.Rounded.Download
            )
        }
    }
}
