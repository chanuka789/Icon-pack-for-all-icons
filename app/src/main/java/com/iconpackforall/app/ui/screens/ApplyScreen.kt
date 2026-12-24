package com.iconpackforall.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iconpackforall.app.data.local.AppSettingsState
import com.iconpackforall.app.launcher.DetectedLauncher
import com.iconpackforall.app.launcher.LauncherApplySupport
import com.iconpackforall.app.launcher.LauncherDetector
import com.iconpackforall.app.launcher.widget.WidgetPinner
import com.iconpackforall.app.ui.StudioViewModel
import com.iconpackforall.app.ui.components.AppIcon
import com.iconpackforall.app.ui.components.Hint
import com.iconpackforall.app.ui.components.Plate
import com.iconpackforall.app.ui.components.PlateShape
import com.iconpackforall.app.ui.components.QuietButton
import com.iconpackforall.app.ui.components.ScreenHeader
import com.iconpackforall.app.ui.components.SegmentedChoice
import com.iconpackforall.app.ui.components.SignalButton
import com.iconpackforall.app.ui.components.ToggleRow
import com.iconpackforall.app.ui.components.WallpaperBox
import com.iconpackforall.app.ui.components.pickPreviewApps
import com.iconpackforall.app.ui.components.rememberGalleryAccess

/** Gets the pack from the app onto the home screen: build it, choose it, or take the pictures elsewhere. */
@Composable
fun ApplyScreen(vm: StudioViewModel, settings: AppSettingsState, onBuild: () -> Unit) {
    val context = LocalContext.current
    val theme by vm.theme.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val overrides by vm.overrides.collectAsStateWithLifecycle()
    val night by vm.previewNight.collectAsStateWithLifecycle()
    val installed by vm.installedPack.collectAsStateWithLifecycle()
    val launchers = remember(apps) { LauncherDetector.detectLaunchers(context) }
    val samples = remember(apps) { pickPreviewApps(apps, count = 5) }
    val changed = installed != null && settings.lastBuiltTheme != null && settings.lastBuiltTheme != theme

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenHeader("Apply")
        Column(
            Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Plate {
                WallpaperBox(settings.previewWallpaper, Modifier.fillMaxWidth().height(96.dp).clip(PlateShape)) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        samples.forEach { AppIcon(vm.repository, it, theme, overrides[it.packageName], night, Modifier.size(52.dp)) }
                    }
                }
                val pack = installed
                Text(
                    when {
                        pack == null -> "No pack installed yet"
                        changed -> "\"${pack.label}\" is behind your style"
                        else -> "\"${pack.label}\" is installed"
                    },
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    when {
                        pack == null -> "Build a pack from your style, then choose it in your launcher below."
                        changed -> "You changed the style since the last build. Update the pack to see it on your home screen."
                        else -> "Choose it in your launcher below. After installing new apps, build again to include them."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SignalButton(
                    if (pack == null) "Build icon pack" else "Update pack", onBuild,
                    Modifier.fillMaxWidth(), Icons.Rounded.InstallMobile, enabled = apps.isNotEmpty()
                )
            }

            Plate {
                Text("Your launchers", style = MaterialTheme.typography.titleMedium)
                if (launchers.isEmpty()) Hint("No launcher was detected. Look for an icon pack option in your home screen settings.")
                launchers.forEachIndexed { index, launcher ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LauncherRow(vm, launcher, packInstalled = installed != null, onBuild = onBuild)
                }
            }

            Plate {
                Text("Icon widgets", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Single icons for any launcher, without the small corner badge. They follow your style by " +
                        "themselves, switch at night, and calendars show today's date.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                QuietButton(
                    "Add an icon widget",
                    {
                        if (!WidgetPinner.requestPin(context)) {
                            vm.notify("Long-press your home screen, open Widgets and look for this app.")
                        }
                    },
                    Modifier.fillMaxWidth(), Icons.Rounded.Widgets
                )
            }

            ExportPlate(vm, enabled = apps.isNotEmpty())
        }
    }
}

@Composable
private fun LauncherRow(vm: StudioViewModel, launcher: DetectedLauncher, packInstalled: Boolean, onBuild: () -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(launcher.name, style = MaterialTheme.typography.titleSmall)
                if (launcher.isDefaultHome) {
                    Text("In use now", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            when (launcher.supportType) {
                LauncherApplySupport.DIRECT_ICON_PACK_INTENT -> QuietButton("Apply", {
                    if (!packInstalled) onBuild()
                    else if (!LauncherDetector.tryApplyToLauncher(context, launcher.packageName)) {
                        vm.notify("Open ${launcher.name} settings to choose your pack.")
                    }
                })
                LauncherApplySupport.THEME_PARK_OR_SHORTCUT -> QuietButton("Theme Park", {
                    if (!LauncherDetector.openSamsungThemePark(context)) vm.notify("Install Good Lock and Theme Park from the Galaxy Store.")
                })
                LauncherApplySupport.SHORTCUT_AND_WIDGET -> Unit
            }
        }
        Hint(launcher.instructions)
    }
}

@Composable
private fun ExportPlate(vm: StudioViewModel, enabled: Boolean) {
    val export by vm.export.collectAsStateWithLifecycle()
    val withGallery = rememberGalleryAccess(vm::notify)
    var size by rememberSaveable { mutableIntStateOf(512) }
    var layers by rememberSaveable { mutableStateOf(false) }
    val zip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportZip(uri, size, layers)
    }

    Plate {
        Text("Export pictures", style = MaterialTheme.typography.titleMedium)
        Hint("Every icon as a transparent PNG, for KLWP, other apps or safekeeping.")
        val running = export
        if (running != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(running.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text("${(running.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
            }
            LinearProgressIndicator(
                progress = { running.progress },
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.tertiary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                drawStopIndicator = {}
            )
            QuietButton("Stop", vm::cancelExport, Modifier.fillMaxWidth())
        } else {
            SegmentedChoice(listOf(192 to "192 px", 512 to "512 px"), size, { size = it })
            ToggleRow("Separate layers in the ZIP", layers, { layers = it }, detail = "Adds foreground and background files for each app")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuietButton("Save ZIP", { zip.launch("icon-pack.zip") }, Modifier.weight(1f), Icons.Rounded.FolderZip, enabled)
                QuietButton("To gallery", { withGallery { vm.exportPngs(size) } }, Modifier.weight(1f), Icons.Rounded.PhotoLibrary, enabled)
            }
        }
    }
}
