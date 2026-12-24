package com.iconpackforall.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.iconpackforall.app.engine.AppUiThemeMode
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PreviewWallpaper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.iconPackDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "icon_pack_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

data class AppSettingsState(
    val activeTheme: IconThemeConfig = IconThemeConfig(),
    val previewWallpaper: PreviewWallpaper = PreviewWallpaper.DARK_AURORA,
    val uiThemeMode: AppUiThemeMode = AppUiThemeMode.SYSTEM,
    val useDynamicColorUi: Boolean = false,
    /** The style the last pack APK was built from, so the app can say when the installed pack is behind. */
    val lastBuiltTheme: IconThemeConfig? = null
)

class ThemeSettingsStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val ACTIVE_THEME_JSON = stringPreferencesKey("active_theme_json")
        val PREVIEW_WALLPAPER = stringPreferencesKey("preview_wallpaper")
        val UI_THEME_MODE = stringPreferencesKey("ui_theme_mode")
        val LAST_BUILT_THEME_JSON = stringPreferencesKey("last_built_theme_json")
        val USE_DYNAMIC_COLOR_UI = booleanPreferencesKey("use_dynamic_color_ui")
    }

    val settingsFlow: Flow<AppSettingsState> = context.iconPackDataStore.data.map { prefs ->
        val config = prefs[Keys.ACTIVE_THEME_JSON]?.let { raw ->
            runCatching { json.decodeFromString<IconThemeConfig>(raw) }.getOrNull()
        } ?: IconThemeConfig()

        val wallpaper = prefs[Keys.PREVIEW_WALLPAPER]?.let { name ->
            PreviewWallpaper.entries.firstOrNull { it.name == name }
        } ?: PreviewWallpaper.DARK_AURORA

        val uiMode = prefs[Keys.UI_THEME_MODE]?.let { name ->
            AppUiThemeMode.entries.firstOrNull { it.name == name }
        } ?: AppUiThemeMode.SYSTEM

        AppSettingsState(
            activeTheme = config,
            previewWallpaper = wallpaper,
            uiThemeMode = uiMode,
            useDynamicColorUi = prefs[Keys.USE_DYNAMIC_COLOR_UI] ?: false,
            lastBuiltTheme = prefs[Keys.LAST_BUILT_THEME_JSON]?.let { raw ->
                runCatching { json.decodeFromString<IconThemeConfig>(raw) }.getOrNull()
            }
        )
    }

    suspend fun getActiveThemeSync(): IconThemeConfig = settingsFlow.first().activeTheme

    suspend fun saveActiveTheme(config: IconThemeConfig) {
        context.iconPackDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_THEME_JSON] = json.encodeToString(config)
        }
    }

    suspend fun saveLastBuiltTheme(config: IconThemeConfig) {
        context.iconPackDataStore.edit { prefs ->
            prefs[Keys.LAST_BUILT_THEME_JSON] = json.encodeToString(config)
        }
    }

    suspend fun setPreviewWallpaper(wallpaper: PreviewWallpaper) {
        context.iconPackDataStore.edit { prefs ->
            prefs[Keys.PREVIEW_WALLPAPER] = wallpaper.name
        }
    }

    suspend fun setUiThemeMode(mode: AppUiThemeMode) {
        context.iconPackDataStore.edit { prefs ->
            prefs[Keys.UI_THEME_MODE] = mode.name
        }
    }

    suspend fun setUseDynamicColorUi(enabled: Boolean) {
        context.iconPackDataStore.edit { prefs ->
            prefs[Keys.USE_DYNAMIC_COLOR_UI] = enabled
        }
    }
}
