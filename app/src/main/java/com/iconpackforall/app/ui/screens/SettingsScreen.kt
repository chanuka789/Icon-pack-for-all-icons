package com.iconpackforall.app.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iconpackforall.app.BuildConfig
import com.iconpackforall.app.data.local.AppSettingsState
import com.iconpackforall.app.data.update.AppUpdateChecker
import com.iconpackforall.app.data.update.UpdateCheckResult
import com.iconpackforall.app.engine.AppUiThemeMode
import com.iconpackforall.app.ui.StudioViewModel
import com.iconpackforall.app.ui.components.Hint
import com.iconpackforall.app.ui.components.InkButton
import com.iconpackforall.app.ui.components.PackMark
import com.iconpackforall.app.ui.components.Plate
import com.iconpackforall.app.ui.components.QuietButton
import com.iconpackforall.app.ui.components.ScreenHeader
import com.iconpackforall.app.ui.components.SegmentedChoice
import com.iconpackforall.app.ui.components.ToggleRow

@Composable
fun SettingsScreen(vm: StudioViewModel, settings: AppSettingsState, onBack: () -> Unit) {
    val context = LocalContext.current
    val update by vm.update.collectAsStateWithLifecycle()
    val checking by vm.checkingUpdate.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenHeader("Settings", onBack = onBack)
        Column(
            Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Plate {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                SegmentedChoice(AppUiThemeMode.entries.map { it to it.displayName }, settings.uiThemeMode, vm::setUiTheme)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ToggleRow(
                        "Use wallpaper colors", settings.useDynamicColorUi, vm::setWallpaperColors,
                        detail = "Colors this app from your wallpaper. Your icons are not affected."
                    )
                }
            }

            Plate {
                Text("Updates", style = MaterialTheme.typography.titleMedium)
                when (val result = update) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        Text("Version ${result.latestVersion} is out", style = MaterialTheme.typography.titleSmall)
                        if (result.releaseNotes.isNotBlank()) Hint(result.releaseNotes)
                        InkButton(
                            "Download version ${result.latestVersion}",
                            {
                                if (!AppUpdateChecker.openDownloadUrl(context, result.downloadUrl)) vm.notify("No browser found to open the download.")
                            },
                            Modifier.fillMaxWidth()
                        )
                    }
                    is UpdateCheckResult.UpToDate -> Text("You have the latest version.", style = MaterialTheme.typography.bodyLarge)
                    is UpdateCheckResult.Error -> Text(
                        result.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error
                    )
                    null -> Hint("Checks GitHub only when you ask. Nothing else in this app uses the internet.")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuietButton(if (checking) "Checking" else "Check now", vm::checkForUpdate, Modifier.weight(1f), enabled = !checking)
                    QuietButton(
                        "All versions",
                        {
                            if (!AppUpdateChecker.openDownloadUrl(context, AppUpdateChecker.RELEASES_PAGE_URL)) vm.notify("No browser found.")
                        },
                        Modifier.weight(1f)
                    )
                }
            }

            Plate {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PackMark(Modifier.size(44.dp))
                    Column {
                        Text("Icon Pack For All Icons", style = MaterialTheme.typography.titleMedium)
                        Hint("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    }
                }
                Hint("Set in Unbounded and Onest, both under the SIL Open Font License.")
            }
        }
    }
}
