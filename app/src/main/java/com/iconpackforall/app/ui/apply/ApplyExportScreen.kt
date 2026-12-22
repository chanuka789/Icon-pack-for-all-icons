package com.iconpackforall.app.ui.apply

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.BuildConfig
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.data.export.IconExporter
import com.iconpackforall.app.data.export.ZipIconEntry
import com.iconpackforall.app.data.local.AppSettingsState
import com.iconpackforall.app.data.update.AppUpdateChecker
import com.iconpackforall.app.data.update.UpdateCheckResult
import com.iconpackforall.app.engine.AppUiThemeMode
import com.iconpackforall.app.launcher.LauncherApplySupport
import com.iconpackforall.app.launcher.LauncherDetector
import com.iconpackforall.app.launcher.widget.AppIconWidgetProvider
import com.iconpackforall.app.ui.components.BuildThemeParkPackDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApplyExportScreen(repository: IconPackRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by repository.settingsFlow.collectAsState(initial = AppSettingsState())
    val apps by repository.installedApps.collectAsState()
    val overrides by repository.perAppOverridesFlow.collectAsState(initial = emptyMap())
    val widgetBindings by repository.widgetBindingsFlow.collectAsState(initial = emptyList())

    val launchers = remember(context) { LauncherDetector.detectLaunchers(context) }
    val hasThemePark = remember(context) { LauncherDetector.isSamsungThemeParkInstalled(context) }

    var exportSizePx by remember { mutableIntStateOf(512) }
    var includeAdaptiveLayers by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportStatusText by remember { mutableStateOf("") }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var showPackBuilderDialog by remember { mutableStateOf(false) }

    val zipExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null && !isExporting) {
            scope.launch {
                isExporting = true
                exportProgress = 0f
                exportStatusText = "Rendering ${apps.size} app icons…"
                try {
                    val entries = mutableListOf<ZipIconEntry>()
                    val total = (apps.size + repository.utilityIcons.size).coerceAtLeast(1)
                    var done = 0
                    val isDark = repository.isDeviceDarkMode()

                    for (app in apps) {
                        val preview = repository.renderInstalledAppIcon(
                            app = app,
                            config = settings.activeTheme,
                            override = overrides[app.packageName],
                            isSystemDark = isDark,
                            sizePx = exportSizePx
                        )
                        if (preview != null) {
                            val layers = if (includeAdaptiveLayers) {
                                repository.renderInstalledAppAdaptiveLayers(
                                    app = app,
                                    config = settings.activeTheme,
                                    override = overrides[app.packageName],
                                    isSystemDark = isDark,
                                    sizePx = exportSizePx
                                )
                            } else null
                            entries.add(ZipIconEntry("${app.label}_${app.packageName}", preview, layers))
                        }
                        done++
                        exportProgress = done.toFloat() / total.toFloat()
                    }

                    for (util in repository.utilityIcons) {
                        val preview = repository.renderUtilityIcon(util, settings.activeTheme, isDark, exportSizePx)
                        entries.add(ZipIconEntry("utility_${util.label}", preview, null))
                        done++
                        exportProgress = done.toFloat() / total.toFloat()
                    }

                    exportStatusText = "Writing ZIP archive…"
                    val fileCount = withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            IconExporter.writeZipArchive(out, entries, includeAdaptiveLayers)
                        } ?: 0
                    }
                    Toast.makeText(context, "Exported $fileCount icon PNGs into ZIP pack!", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "ZIP export failed: ${e.message}", Toast.LENGTH_LONG).show()
                } finally {
                    isExporting = false
                    exportStatusText = ""
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text("Apply & Export Hub", fontWeight = FontWeight.Bold)
                    Text(
                        "Works on Samsung One UI, Pixel, Nova & every launcher",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
            // 0. Samsung Galaxy S25 Ultra (One UI Home & Theme Park) Dedicated Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Smartphone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Samsung One UI & Theme Park (S25 Ultra)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        "Because Samsung Theme Park reads icons from an installed icon pack APK, tap Step 1 below to compile ALL ${apps.size} of your custom-styled icons into an installable pack, then select your new pack inside Theme Park → Icon → Create New → Iconpack!",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(
                        onClick = { showPackBuilderDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("1. Build & Install My Custom Pack APK")
                    }
                    FilledTonalButton(
                        onClick = {
                            val ok = LauncherDetector.openSamsungThemePark(context)
                            if (!ok) {
                                Toast.makeText(
                                    context,
                                    "Install Good Lock → Theme Park from Galaxy Store",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (hasThemePark) "2. Open Samsung Theme Park" else "2. Get / Open Theme Park (Good Lock)")
                    }
                }
            }

            // 1. Detected Launchers Card
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Detected Launchers on This Device", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    if (launchers.isEmpty()) {
                        Text(
                            "Use 1×1 Badge-Free Widgets, Pinned Shortcuts, or pick \"Icon Pack For All Icons\" inside your launcher's Icon Theme settings.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        launchers.forEach { launcher ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(launcher.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                                if (launcher.isDefaultHome) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Icon(
                                                        Icons.Rounded.CheckCircle,
                                                        contentDescription = "Default",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                if (launcher.isDefaultHome) "Current Default Home Launcher" else "Installed Launcher",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }

                                        if (launcher.supportType == LauncherApplySupport.DIRECT_ICON_PACK_INTENT ||
                                            (launcher.supportType == LauncherApplySupport.THEME_PARK_OR_SHORTCUT && hasThemePark)
                                        ) {
                                            FilledTonalButton(
                                                onClick = {
                                                    val ok = LauncherDetector.tryApplyToLauncher(context, launcher.packageName)
                                                    if (!ok) {
                                                        Toast.makeText(
                                                            context,
                                                            "Open ${launcher.name} settings to select Icon Pack For All Icons",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                }
                                            ) {
                                                Text(if (launcher.supportType == LauncherApplySupport.THEME_PARK_OR_SHORTCUT) "Open Theme Park" else "Apply")
                                            }
                                        }
                                    }

                                    Text(
                                        launcher.instructions,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. 1x1 Badge-Free Home Screen Widgets Card
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Widgets, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("1×1 Badge-Free Icon Widgets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Works on Samsung One UI, Pixel Launcher, and every launcher WITHOUT Android's small shortcut corner badge. Long-press your home screen → Widgets → Icon Pack For All Icons → Themed App Icon (1×1).",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Active widgets synced to your pack: ${widgetBindings.size}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Button(
                        onClick = {
                            AppIconWidgetProvider.requestSyncAllWidgets(context)
                            Toast.makeText(context, "Synced all 1×1 widgets to your active theme!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sync All Widgets to Current Theme")
                    }
                }
            }

            // 3. Batch Export Pack (PNGs / Adaptive Layers / ZIP for Theme Park)
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Batch Export Icon Pack", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        "Export every installed app + folder & utility icon rendered in your active style. Ideal for Samsung Theme Park, KLWP, or backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = exportSizePx == 192,
                            onClick = { exportSizePx = 192 },
                            label = { Text("192×192 px (Launcher)") }
                        )
                        FilterChip(
                            selected = exportSizePx == 512,
                            onClick = { exportSizePx = 512 },
                            label = { Text("512×512 px (HD)") }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Include Android Adaptive Layers", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Adds separate foreground.png + background.png per app",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = includeAdaptiveLayers, onCheckedChange = { includeAdaptiveLayers = it })
                    }

                    if (isExporting) {
                        LinearProgressIndicator(
                            progress = { exportProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(exportStatusText, style = MaterialTheme.typography.labelSmall)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            enabled = !isExporting && apps.isNotEmpty(),
                            onClick = {
                                zipExportLauncher.launch("IconPackForAll_${settings.activeTheme.colorMode.name.lowercase()}.zip")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export All ZIP")
                        }

                        OutlinedButton(
                            enabled = !isExporting && apps.isNotEmpty(),
                            onClick = {
                                scope.launch {
                                    isExporting = true
                                    exportProgress = 0f
                                    exportStatusText = "Saving PNGs to Pictures/IconPackForAllIcons…"
                                    var saved = 0
                                    val isDark = repository.isDeviceDarkMode()
                                    val batch = apps.take(30)
                                    batch.forEachIndexed { idx, app ->
                                        val bmp = repository.renderInstalledAppIcon(
                                            app = app,
                                            config = settings.activeTheme,
                                            override = overrides[app.packageName],
                                            isSystemDark = isDark,
                                            sizePx = exportSizePx
                                        )
                                        if (bmp != null && IconExporter.savePngToGallery(context, bmp, "${app.label}.png").isSuccess) {
                                            saved++
                                        }
                                        exportProgress = (idx + 1).toFloat() / batch.size.coerceAtLeast(1)
                                    }
                                    isExporting = false
                                    exportStatusText = ""
                                    Toast.makeText(
                                        context,
                                        "Saved $saved PNGs to Pictures/IconPackForAllIcons (use ZIP for all ${apps.size} apps)",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Quick PNGs")
                        }
                    }
                }
            }

            // 4. App Material You Appearance Settings
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("App Appearance (Material You)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppUiThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.uiThemeMode == mode,
                                onClick = { scope.launch { repository.setUiThemeMode(mode) } },
                                label = { Text(mode.displayName) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Material You Dynamic Color UI", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.useDynamicColorUi,
                            onCheckedChange = { enabled -> scope.launch { repository.setUseDynamicColorUi(enabled) } }
                        )
                    }
                }
            }

            // 5. App Updates (GitHub Releases)
            Card(shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("App Updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Installed v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) • chanuka789/Icon-pack-for-all-icons",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    when (val res = updateResult) {
                        is UpdateCheckResult.UpdateAvailable -> {
                            Text(
                                "New version v${res.latestVersion} is available!",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (res.releaseNotes.isNotBlank()) {
                                Text(res.releaseNotes, style = MaterialTheme.typography.bodySmall)
                            }
                            Button(
                                onClick = { AppUpdateChecker.openDownloadUrl(context, res.downloadUrl) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Download Update v${res.latestVersion} APK")
                            }
                        }

                        is UpdateCheckResult.UpToDate -> {
                            Text(
                                "You're on the latest release (v${res.currentVersion}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        is UpdateCheckResult.Error -> {
                            Text(
                                "Update check failed: ${res.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        null -> Unit
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            enabled = !isCheckingUpdate,
                            onClick = {
                                scope.launch {
                                    isCheckingUpdate = true
                                    updateResult = AppUpdateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
                                    isCheckingUpdate = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isCheckingUpdate) "Checking…" else "Check for Updates")
                        }
                        OutlinedButton(
                            onClick = { AppUpdateChecker.openDownloadUrl(context, AppUpdateChecker.RELEASES_PAGE_URL) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("All Releases")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showPackBuilderDialog) {
        BuildThemeParkPackDialog(
            repository = repository,
            config = settings.activeTheme,
            overrides = overrides,
            isDarkPreview = repository.isDeviceDarkMode(),
            appCount = apps.size,
            onDismiss = { showPackBuilderDialog = false }
        )
    }
}
