package com.iconpackforall.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iconpackforall.app.ui.components.BuildPackSheet
import com.iconpackforall.app.ui.screens.ApplyScreen
import com.iconpackforall.app.ui.screens.EditorScreen
import com.iconpackforall.app.ui.screens.IconsScreen
import com.iconpackforall.app.ui.screens.LibraryScreen
import com.iconpackforall.app.ui.screens.SettingsScreen
import com.iconpackforall.app.ui.screens.StyleScreen
import com.iconpackforall.app.ui.theme.IconPackTheme
import com.iconpackforall.app.ui.theme.LocalPackShape

enum class HomeTab(val label: String, val icon: ImageVector) {
    STYLE("Style", Icons.Rounded.Palette),
    ICONS("Icons", Icons.Rounded.Apps),
    LIBRARY("Library", Icons.Rounded.Bookmarks),
    APPLY("Apply", Icons.Rounded.RocketLaunch)
}

private enum class Place { TABS, SETTINGS, EDITOR }

@Composable
fun StudioApp(vm: StudioViewModel) {
    val stored by vm.settings.collectAsStateWithLifecycle()
    val settings = stored ?: return // a few milliseconds; the window background is already the right color
    val theme by vm.theme.collectAsStateWithLifecycle()
    val editor by vm.editor.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(HomeTab.STYLE) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showBuild by rememberSaveable { mutableStateOf(false) }
    val tabStates = rememberSaveableStateHolder()
    val snackbars = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.notices.collect { notice ->
            val result = snackbars.showSnackbar(
                notice.text, notice.actionLabel,
                duration = if (notice.actionLabel == null) SnackbarDuration.Short else SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) notice.onAction() else notice.onDismissed()
        }
    }

    IconPackTheme(settings.uiThemeMode, settings.useDynamicColorUi, theme.shape) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints {
                val rail = maxWidth >= 600.dp
                val place = when {
                    editor != null -> Place.EDITOR
                    showSettings -> Place.SETTINGS
                    else -> Place.TABS
                }
                // Back leads to Style first, instead of closing the app from any tab
                BackHandler(enabled = place == Place.TABS && tab != HomeTab.STYLE) { tab = HomeTab.STYLE }
                BackHandler(enabled = place == Place.SETTINGS) { showSettings = false }

                AnimatedContent(place, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) }, label = "place") { shown ->
                    when (shown) {
                        // The session is gone while this fades out: keep drawing the last one
                        Place.EDITOR -> {
                            val session = remember { mutableStateOf(editor) }
                            editor?.let { session.value = it }
                            session.value?.let { EditorScreen(vm, it, settings.previewWallpaper) }
                        }
                        Place.SETTINGS -> SettingsScreen(vm, settings) { showSettings = false }
                        Place.TABS -> {
                            val content: @Composable (Modifier) -> Unit = { modifier ->
                                AnimatedContent(tab, modifier, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) }, label = "tab") { current ->
                                    tabStates.SaveableStateProvider(current.name) {
                                        when (current) {
                                            HomeTab.STYLE -> StyleScreen(vm, settings.previewWallpaper, { showBuild = true }, { showSettings = true })
                                            HomeTab.ICONS -> IconsScreen(vm, settings.previewWallpaper)
                                            HomeTab.LIBRARY -> LibraryScreen(vm, settings.previewWallpaper) { tab = HomeTab.STYLE }
                                            HomeTab.APPLY -> ApplyScreen(vm, settings) { showBuild = true }
                                        }
                                    }
                                }
                            }
                            if (rail) {
                                Row(Modifier.fillMaxSize()) {
                                    Column(
                                        Modifier
                                            .fillMaxHeight()
                                            .safeDrawingPadding()
                                            .width(88.dp)
                                            .selectableGroup(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) { HomeTab.entries.forEach { NavItem(it, it == tab, { tab = it }) } }
                                    content(Modifier.weight(1f).navigationBarsPadding())
                                }
                            } else {
                                Column(Modifier.fillMaxSize().imePadding()) {
                                    content(Modifier.weight(1f).fillMaxWidth())
                                    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .navigationBarsPadding()
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                                .selectableGroup()
                                        ) { HomeTab.entries.forEach { NavItem(it, it == tab, { tab = it }, Modifier.weight(1f)) } }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showBuild) BuildPackSheet(vm) { showBuild = false }

                SnackbarHost(
                    snackbars,
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(
                            // Clear of the navigation bar and of the main button on the stage screens
                            bottom = when {
                                place == Place.EDITOR -> 78.dp
                                place == Place.SETTINGS || (rail && tab != HomeTab.STYLE) -> 8.dp
                                rail -> 90.dp
                                tab == HomeTab.STYLE -> 146.dp
                                else -> 72.dp
                            }
                        )
                        .widthIn(max = 560.dp)
                ) { data ->
                    Snackbar(data, shape = RoundedCornerShape(16.dp), actionColor = MaterialTheme.colorScheme.inversePrimary)
                }
            }
        }
    }
}

/** The open tab's icon sits on a tile in the pack's own shape. */
@Composable
private fun NavItem(tab: HomeTab, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(LocalPackShape.current)
                .background(if (selected) scheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                tab.icon, contentDescription = null, modifier = Modifier.size(22.dp),
                tint = if (selected) scheme.onPrimary else scheme.onSurfaceVariant
            )
        }
        Text(
            tab.label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp),
            color = if (selected) scheme.onSurface else scheme.onSurfaceVariant
        )
    }
}
