package com.iconpackforall.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.iconpackforall.app.data.local.AppSettingsState
import com.iconpackforall.app.engine.ForegroundSourceType
import com.iconpackforall.app.engine.IconEditorRecipe
import com.iconpackforall.app.ui.apply.ApplyExportScreen
import com.iconpackforall.app.ui.editor.IconEditorScreen
import com.iconpackforall.app.ui.home.PackStudioScreen
import com.iconpackforall.app.ui.library.SavedLibraryScreen
import com.iconpackforall.app.ui.theme.IconPackTheme

private data class NavTab(
    val label: String,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val repository = (application as IconPackApplication).repository

        setContent {
            val settings by repository.settingsFlow.collectAsState(initial = AppSettingsState())
            var selectedTab by remember { mutableIntStateOf(0) }
            var editorSeedRecipe by remember { mutableStateOf(IconEditorRecipe()) }

            val tabs = remember {
                listOf(
                    NavTab("Studio", Icons.Rounded.AutoAwesome),
                    NavTab("Editor", Icons.Rounded.Brush),
                    NavTab("Library", Icons.Rounded.Bookmarks),
                    NavTab("Apply", Icons.Rounded.RocketLaunch)
                )
            }

            IconPackTheme(
                uiThemeMode = settings.uiThemeMode,
                useDynamicColor = settings.useDynamicColorUi
            ) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        NavigationBar {
                            tabs.forEachIndexed { index, tab ->
                                NavigationBarItem(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (selectedTab) {
                            0 -> PackStudioScreen(
                                repository = repository,
                                onOpenEditorForApp = { app ->
                                    val cfg = settings.activeTheme
                                    editorSeedRecipe = IconEditorRecipe(
                                        targetPackageName = app.packageName,
                                        targetActivityName = app.activityName,
                                        label = app.label,
                                        sourceType = ForegroundSourceType.REAL_APP_ICON,
                                        colorMode = cfg.colorMode,
                                        variant = cfg.variant,
                                        shape = cfg.shape,
                                        finish = cfg.finish,
                                        extractionMode = cfg.extractionMode,
                                        bgFillMode = cfg.bgFillMode,
                                        bgColor = cfg.customBgColor,
                                        bgGradientEnd = cfg.customBgGradientEnd,
                                        gradientAngleDeg = cfg.gradientAngleDeg,
                                        fgColor = cfg.customFgColor,
                                        fgScale = cfg.fgScale,
                                        enableGlow = cfg.enableGlow,
                                        enableBorder = cfg.enableBorder,
                                        stripLegacyBackground = cfg.stripLegacyBackground,
                                        opticalNormalize = cfg.opticalNormalize,
                                        autoContrastGuard = cfg.autoContrastGuard
                                    )
                                    selectedTab = 1
                                },
                                onOpenEditorForUtility = { item ->
                                    val cfg = settings.activeTheme
                                    editorSeedRecipe = IconEditorRecipe(
                                        targetPackageName = item.id,
                                        label = item.label,
                                        sourceType = if (item.isDynamicCalendar) {
                                            ForegroundSourceType.DYNAMIC_CALENDAR
                                        } else {
                                            ForegroundSourceType.BUILTIN_SYMBOL
                                        },
                                        symbolId = item.symbolId,
                                        colorMode = cfg.colorMode,
                                        variant = cfg.variant,
                                        shape = cfg.shape,
                                        finish = cfg.finish,
                                        bgFillMode = cfg.bgFillMode,
                                        bgColor = cfg.customBgColor,
                                        bgGradientEnd = cfg.customBgGradientEnd,
                                        fgColor = cfg.customFgColor,
                                        fgScale = cfg.fgScale,
                                        enableGlow = cfg.enableGlow,
                                        enableBorder = cfg.enableBorder
                                    )
                                    selectedTab = 1
                                }
                            )

                            1 -> IconEditorScreen(
                                repository = repository,
                                initialRecipe = editorSeedRecipe
                            )

                            2 -> SavedLibraryScreen(
                                repository = repository,
                                onEditSavedRecipe = { recipe ->
                                    editorSeedRecipe = recipe
                                    selectedTab = 1
                                }
                            )

                            else -> ApplyExportScreen(repository = repository)
                        }
                    }
                }
            }
        }
    }
}
