package com.iconpackforall.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.engine.apkbuilder.DynamicIconPackApkBuilder
import com.iconpackforall.app.engine.apkbuilder.ExportedPackResult
import com.iconpackforall.app.launcher.LauncherDetector
import kotlinx.coroutines.launch

/**
 * Interactive dialog that compiles ALL installed apps rendered in the user's current style
 * into a signed standalone Icon Pack APK (`com.iconpackforall.exported`), launches Android's
 * installer, and guides the user directly into Samsung Good Lock Theme Park!
 */
@Composable
fun BuildThemeParkPackDialog(
    repository: IconPackRepository,
    config: IconThemeConfig,
    overrides: Map<String, PerAppOverride>,
    isDarkPreview: Boolean,
    appCount: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var packName by remember {
        mutableStateOf("My ${config.colorMode.displayName} Pack")
    }
    var isBuilding by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusMessage by remember { mutableStateOf("") }
    var builtResult by remember { mutableStateOf<ExportedPackResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBuilding) onDismiss() },
        icon = {
            Icon(
                imageVector = if (builtResult != null) Icons.Rounded.CheckCircle else Icons.Rounded.InstallMobile,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                if (builtResult != null) "Pack Ready for Theme Park!"
                else "Build Custom Pack for Theme Park",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (builtResult == null) {
                    Text(
                        "Samsung Theme Park reads icons from an installed icon pack APK. This compiles all $appCount of your styled icons (+ 31 live calendar dates & ${config.shape.displayName} mask) into a signed pack APK you can install and apply in Theme Park.",
                        style = MaterialTheme.typography.bodySmall
                    )

                    OutlinedTextField(
                        value = packName,
                        onValueChange = { packName = it.take(32) },
                        enabled = !isBuilding,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        label = { Text("Icon Pack Name (shown in Theme Park)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isBuilding) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            statusMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (errorMessage != null) {
                        Text(
                            errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    val res = builtResult!!
                    Text(
                        "Compiled ${res.iconCount} custom icons into \"${res.packName}\".",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Next steps on your Galaxy S25 Ultra:\n" +
                            "1. Tap Install (or Update) in the Android popup.\n" +
                            "2. Tap Open Theme Park below.\n" +
                            "3. Go to Icon → Create New → Iconpack → choose \"${res.packName}\" → Save & Apply!",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Spacer(Modifier.height(4.dp))

                    Button(
                        onClick = {
                            val ok = DynamicIconPackApkBuilder.launchApkInstaller(context, res.apkFile)
                            if (!ok) {
                                Toast.makeText(context, "Enable 'Install unknown apps' for this app in Settings", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("1. Install / Update Pack APK")
                    }

                    FilledTonalButton(
                        onClick = {
                            val ok = LauncherDetector.openSamsungThemePark(context)
                            if (!ok) {
                                Toast.makeText(context, "Open Good Lock → Theme Park to apply \"${res.packName}\"", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("2. Open Samsung Theme Park")
                    }
                }
            }
        },
        confirmButton = {
            if (builtResult == null) {
                Button(
                    enabled = !isBuilding,
                    onClick = {
                        scope.launch {
                            isBuilding = true
                            errorMessage = null
                            progress = 0.02f
                            statusMessage = "Starting icon pack build…"
                            try {
                                // Also save preset automatically so the user doesn't lose this style
                                repository.saveThemePreset(packName.ifBlank { "My Custom Pack" }, config)
                                val result = DynamicIconPackApkBuilder.buildFromRepository(
                                    context = context,
                                    repository = repository,
                                    packName = packName,
                                    config = config,
                                    overrides = overrides,
                                    isSystemDark = isDarkPreview,
                                    onProgress = { p, msg ->
                                        progress = p
                                        statusMessage = msg
                                    }
                                )
                                builtResult = result
                                // Automatically launch Android's package installer right away!
                                DynamicIconPackApkBuilder.launchApkInstaller(context, result.apkFile)
                            } catch (e: Exception) {
                                errorMessage = "Build failed: ${e.message}"
                            } finally {
                                isBuilding = false
                            }
                        }
                    }
                ) {
                    Text(if (isBuilding) "Building…" else "Build & Install")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            if (builtResult == null && !isBuilding) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
