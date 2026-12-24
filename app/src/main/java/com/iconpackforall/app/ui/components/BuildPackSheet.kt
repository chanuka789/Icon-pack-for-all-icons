package com.iconpackforall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.apkbuilder.DynamicIconPackApkBuilder
import com.iconpackforall.app.launcher.LauncherDetector
import com.iconpackforall.app.ui.BuildState
import com.iconpackforall.app.ui.StudioViewModel
import com.iconpackforall.app.ui.theme.LocalPackShape

/** Names the pack, builds it, and walks through installing and applying it. */
@Composable
fun BuildPackSheet(vm: StudioViewModel, onDismiss: () -> Unit) {
    val state by vm.build.collectAsStateWithLifecycle()
    val installed by vm.installedPack.collectAsStateWithLifecycle()
    val theme by vm.theme.collectAsStateWithLifecycle()
    val previewNight by vm.previewNight.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var name by rememberSaveable { mutableStateOf(installed?.label ?: "My ${theme.colorMode.displayName} pack") }
    var night by rememberSaveable { mutableStateOf(previewNight) }
    val close = { vm.dismissBuild(); onDismiss() }
    val conflict = installed?.canUpdate == false

    // Swiping the sheet away while building is fine: the build goes on and opens the installer when done
    EnamelSheet(onDismiss = close) {
        when (val s = state) {
            is BuildState.Idle, is BuildState.Failed -> {
                Text("Build your icon pack", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Theme Park and most launchers read icons from an installed pack. " +
                        "This makes one with all ${apps.size} of your icons, right on this phone.",
                    style = MaterialTheme.typography.bodyMedium
                )
                EnamelTextField(value = name, onChange = { name = it.take(32) }, label = "Pack name")

                val nightDiffers = when (theme.colorMode) {
                    AutoColorMode.DARK_OLED -> false
                    AutoColorMode.CUSTOM_COLORS -> theme.autoDayNightSync
                    else -> true
                }
                if (nightDiffers) {
                    SegmentedChoice(listOf(false to "Day look", true to "Night look"), night, { night = it })
                    Hint("An installed pack keeps one look. Icon widgets switch between day and night by themselves.")
                }
                if (conflict) ConflictNote()
                if (s is BuildState.Failed) {
                    Text(s.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                SignalButton(
                    if (installed == null) "Build and install" else "Build and update",
                    onClick = { vm.buildPack(name, night) },
                    enabled = apps.isNotEmpty(),
                    icon = Icons.Rounded.InstallMobile,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            is BuildState.Running -> {
                Text("Building \"${name.ifBlank { "My pack" }}\"", style = MaterialTheme.typography.titleLarge)
                LinearProgressIndicator(
                    progress = { s.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.tertiary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    drawStopIndicator = {}
                )
                Text(
                    s.step,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                QuietButton("Stop", { vm.cancelBuild() }, Modifier.fillMaxWidth())
            }

            is BuildState.Ready -> {
                Text("\"${s.pack.packName}\" is ready", style = MaterialTheme.typography.titleLarge)
                if (conflict) {
                    ConflictNote()
                    InkButton(
                        "Remove the old pack",
                        { DynamicIconPackApkBuilder.requestUninstallPack(context) },
                        Modifier.fillMaxWidth()
                    )
                }
                StepRow(1, "Install it", "Tap Install in the Android window. If nothing opened, use the button below.")
                StepRow(2, "Choose it", "In Theme Park: Icon, Create new, Iconpack, then \"${s.pack.packName}\". Other launchers have it in their icon settings.")
                SignalButton(
                    "Install pack", { vm.install(s.pack) }, Modifier.fillMaxWidth(),
                    Icons.Rounded.InstallMobile, enabled = !conflict
                )
                if (LauncherDetector.isSamsungThemeParkInstalled(context)) {
                    QuietButton("Open Theme Park", { LauncherDetector.openSamsungThemePark(context) }, Modifier.fillMaxWidth())
                }
                QuietButton("Done", close, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ConflictNote() {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(PlateShape)
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            "Remove the old pack first",
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer
        )
        Text(
            "The pack on this phone was made before the app was reinstalled, so Android won't update it. " +
                "Uninstall it once and new builds will update normally again.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
}

@Composable
fun StepRow(number: Int, title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .size(34.dp)
                .clip(LocalPackShape.current)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) { Text("$number", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Hint(body)
        }
    }
}
