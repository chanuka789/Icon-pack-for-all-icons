package com.iconpackforall.app.launcher

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.iconpackforall.app.IconPackApplication
import com.iconpackforall.app.ui.components.IconChooserScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Lets launchers and other apps pick a single themed icon (`ACTION_PICK_ICON`, `ACTION_PICK`,
 * `ACTION_GET_CONTENT`): any app in the current style, a saved icon, or a folder/system symbol.
 */
class IconPickerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = (application as IconPackApplication).repository

        setContent {
            IconChooserScreen(
                repository = repo,
                title = "Pick an icon",
                onClose = { finish() },
                onPickApp = { app ->
                    lifecycleScope.launch {
                        val config = repo.settingsFlow.first().activeTheme
                        val override = repo.getPerAppOverrideSync(app.packageName)
                        repo.renderInstalledAppIcon(app, config, override, sizePx = 256)
                            ?.let { returnPickedBitmap(it, app.packageName) }
                    }
                },
                onPickSaved = { entity ->
                    lifecycleScope.launch {
                        repo.loadSavedBitmap(entity.renderedPngPath)?.let { returnPickedBitmap(it, entity.label) }
                    }
                },
                onPickSystem = { item ->
                    lifecycleScope.launch {
                        val config = repo.settingsFlow.first().activeTheme
                        returnPickedBitmap(repo.renderUtilityIcon(item, config, sizePx = 256), item.id)
                    }
                }
            )
        }
    }

    private suspend fun returnPickedBitmap(bitmap: Bitmap, nameHint: String) {
        val uri = withContext(Dispatchers.IO) {
            val exportDir = File(cacheDir, "exports").apply { mkdirs() }
            // Launchers copy the picture right away: drop what earlier picks left behind
            val yesterday = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            exportDir.listFiles { old -> old.name.startsWith("picked_") && old.lastModified() < yesterday }
                ?.forEach { it.delete() }
            val file = File(exportDir, "picked_${nameHint.hashCode()}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(this@IconPickerActivity, "$packageName.fileprovider", file)
        }

        val scaledForIntent = Bitmap.createScaledBitmap(bitmap, 192, 192, true)
        val resultIntent = Intent().apply {
            data = uri
            putExtra("icon", scaledForIntent)
            @Suppress("DEPRECATION")
            putExtra(Intent.EXTRA_SHORTCUT_ICON, scaledForIntent)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        setResult(RESULT_OK, resultIntent)
        finish()
    }
}
