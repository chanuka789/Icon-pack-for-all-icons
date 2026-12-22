package com.iconpackforall.app.data

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import com.iconpackforall.app.data.apps.InstalledAppInfo
import com.iconpackforall.app.data.apps.InstalledAppsRepository
import com.iconpackforall.app.data.apps.UtilityIconItem
import com.iconpackforall.app.data.export.IconExporter
import com.iconpackforall.app.data.local.AppOverrideEntity
import com.iconpackforall.app.data.local.AppSettingsState
import com.iconpackforall.app.data.local.CustomIconEntity
import com.iconpackforall.app.data.local.IconPackDatabase
import com.iconpackforall.app.data.local.ThemePresetEntity
import com.iconpackforall.app.data.local.ThemeSettingsStore
import com.iconpackforall.app.data.local.WidgetBindingEntity
import com.iconpackforall.app.engine.AdaptiveIconLayers
import com.iconpackforall.app.engine.DynamicPaletteTokens
import com.iconpackforall.app.engine.ExtractedIconSource
import com.iconpackforall.app.engine.IconBitmapCache
import com.iconpackforall.app.engine.IconEditorRecipe
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.engine.PreviewWallpaper
import com.iconpackforall.app.engine.AppUiThemeMode
import com.iconpackforall.app.engine.ThemeRecipeBundle
import com.iconpackforall.app.launcher.widget.AppIconWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class IconPackRepository(private val appContext: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val database: IconPackDatabase = IconPackDatabase.getInstance(appContext)
    val settingsStore: ThemeSettingsStore = ThemeSettingsStore(appContext)
    val appsRepository: InstalledAppsRepository = InstalledAppsRepository(appContext)
    val bitmapCache: IconBitmapCache = IconBitmapCache()

    val settingsFlow: Flow<AppSettingsState> = settingsStore.settingsFlow
    val installedApps: StateFlow<List<InstalledAppInfo>> = appsRepository.apps
    val isLoadingApps: StateFlow<Boolean> = appsRepository.isLoading
    val utilityIcons: List<UtilityIconItem> = appsRepository.utilityIcons

    val savedIconsFlow: Flow<List<CustomIconEntity>> = database.customIconDao().observeAll()
    val favoriteIconsFlow: Flow<List<CustomIconEntity>> = database.customIconDao().observeFavorites()
    val themePresetsFlow: Flow<List<ThemePresetEntity>> = database.themePresetDao().observeAll()
    val widgetBindingsFlow: Flow<List<WidgetBindingEntity>> = database.widgetBindingDao().observeAll()

    val perAppOverridesFlow: Flow<Map<String, PerAppOverride>> =
        database.appOverrideDao().observeAll().map { rows ->
            rows.mapNotNull { row ->
                runCatching { json.decodeFromString<PerAppOverride>(row.overrideJson) }.getOrNull()
                    ?.let { row.packageName to it }
            }.toMap()
        }

    suspend fun refreshInstalledApps(forceReloadIcons: Boolean = false) {
        if (forceReloadIcons) bitmapCache.clear()
        appsRepository.refreshApps(forceReloadIcons)
    }

    suspend fun updateActiveTheme(config: IconThemeConfig, syncWidgets: Boolean = true) {
        settingsStore.saveActiveTheme(config)
        bitmapCache.clear()
        if (syncWidgets) {
            AppIconWidgetProvider.requestSyncAllWidgets(appContext)
        }
    }

    suspend fun setPreviewWallpaper(wallpaper: PreviewWallpaper) {
        settingsStore.setPreviewWallpaper(wallpaper)
    }

    suspend fun setUiThemeMode(mode: AppUiThemeMode) {
        settingsStore.setUiThemeMode(mode)
    }

    suspend fun setUseDynamicColorUi(enabled: Boolean) {
        settingsStore.setUseDynamicColorUi(enabled)
    }

    suspend fun savePerAppOverride(override: PerAppOverride) {
        database.appOverrideDao().upsert(
            AppOverrideEntity(
                packageName = override.packageName,
                overrideJson = json.encodeToString(override)
            )
        )
        bitmapCache.clear()
        AppIconWidgetProvider.requestSyncAllWidgets(appContext)
    }

    suspend fun clearPerAppOverride(packageName: String) {
        database.appOverrideDao().deleteByPackage(packageName)
        bitmapCache.clear()
        AppIconWidgetProvider.requestSyncAllWidgets(appContext)
    }

    suspend fun getPerAppOverrideSync(packageName: String): PerAppOverride? {
        val raw = database.appOverrideDao().getByPackage(packageName) ?: return null
        return runCatching { json.decodeFromString<PerAppOverride>(raw.overrideJson) }.getOrNull()
    }

    suspend fun saveCustomIcon(
        recipe: IconEditorRecipe,
        renderedBitmap: Bitmap,
        isFavorite: Boolean = true
    ): Long {
        val path = IconExporter.saveInternalIconPng(appContext, renderedBitmap, recipe.label)
        val now = System.currentTimeMillis()
        return database.customIconDao().upsert(
            CustomIconEntity(
                targetPackageName = recipe.targetPackageName,
                targetActivityName = recipe.targetActivityName,
                label = recipe.label,
                recipeJson = json.encodeToString(recipe),
                renderedPngPath = path,
                isFavorite = isFavorite,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun toggleFavorite(id: Long, isFavorite: Boolean) {
        database.customIconDao().setFavorite(id, isFavorite)
    }

    suspend fun deleteCustomIcon(entity: CustomIconEntity) {
        database.customIconDao().deleteById(entity.id)
        withContext(Dispatchers.IO) {
            runCatching { File(entity.renderedPngPath).delete() }
        }
    }

    suspend fun saveThemePreset(name: String, config: IconThemeConfig): Long {
        return database.themePresetDao().insert(
            ThemePresetEntity(
                name = name.ifBlank { "Custom Preset" },
                configJson = json.encodeToString(config)
            )
        )
    }

    suspend fun deleteThemePreset(id: Long) {
        database.themePresetDao().deleteById(id)
    }

    fun decodeThemePreset(entity: ThemePresetEntity): IconThemeConfig? {
        return runCatching { json.decodeFromString<IconThemeConfig>(entity.configJson) }.getOrNull()
    }

    fun decodeRecipe(entity: CustomIconEntity): IconEditorRecipe? {
        return runCatching { json.decodeFromString<IconEditorRecipe>(entity.recipeJson) }.getOrNull()
    }

    suspend fun loadSavedBitmap(path: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists()) return@withContext null
        runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    suspend fun renderInstalledAppIcon(
        app: InstalledAppInfo,
        config: IconThemeConfig,
        override: PerAppOverride?,
        isSystemDark: Boolean = isDeviceDarkMode(),
        sizePx: Int = 192
    ): Bitmap? {
        val key = bitmapCache.buildKey(app.packageName, config, override, isSystemDark, sizePx)
        bitmapCache.get(key)?.let { return it }

        val source = appsRepository.getExtractedSource(app) ?: return null
        return withContext(Dispatchers.Default) {
            val rendered = IconRenderer.renderAppIcon(
                source = source,
                config = config,
                dynamicTokens = resolveDynamicPaletteTokens(isSystemDark),
                isSystemDark = isSystemDark,
                override = override,
                sizePx = sizePx
            )
            bitmapCache.put(key, rendered)
            rendered
        }
    }

    suspend fun renderInstalledAppAdaptiveLayers(
        app: InstalledAppInfo,
        config: IconThemeConfig,
        override: PerAppOverride?,
        isSystemDark: Boolean = isDeviceDarkMode(),
        sizePx: Int = 512
    ): AdaptiveIconLayers? {
        val source = appsRepository.getExtractedSource(app) ?: return null
        return withContext(Dispatchers.Default) {
            IconRenderer.renderAdaptiveLayers(
                source = source,
                config = config,
                dynamicTokens = resolveDynamicPaletteTokens(isSystemDark),
                isSystemDark = isSystemDark,
                override = override,
                sizePx = sizePx
            )
        }
    }

    suspend fun renderUtilityIcon(
        item: UtilityIconItem,
        config: IconThemeConfig,
        isSystemDark: Boolean = isDeviceDarkMode(),
        sizePx: Int = 192
    ): Bitmap {
        val key = bitmapCache.buildKey(item.id, config, null, isSystemDark, sizePx)
        bitmapCache.get(key)?.let { return it }
        return withContext(Dispatchers.Default) {
            val rendered = IconRenderer.renderBuiltinUtilityIcon(
                symbolId = item.symbolId,
                label = item.label,
                config = config,
                dynamicTokens = resolveDynamicPaletteTokens(isSystemDark),
                isSystemDark = isSystemDark,
                sizePx = sizePx,
                isDynamicCalendar = item.isDynamicCalendar
            )
            bitmapCache.put(key, rendered)
            rendered
        }
    }

    suspend fun getExtractedSource(packageName: String, fallbackLabel: String = packageName): ExtractedIconSource? {
        return appsRepository.getExtractedSource(packageName, fallbackLabel)
    }

    /**
     * Exports the active theme, per-app overrides, and saved custom icon recipes as an offline `.ipfa` JSON bundle.
     */
    suspend fun exportThemeRecipeBundleJson(): String {
        val activeTheme = settingsStore.getActiveThemeSync()
        val overrides = database.appOverrideDao().getAllSync().mapNotNull {
            runCatching { json.decodeFromString<PerAppOverride>(it.overrideJson) }.getOrNull()
        }
        val recipes = database.customIconDao().getAllSync().mapNotNull { decodeRecipe(it) }
        val bundle = ThemeRecipeBundle(
            exportedAtEpochMs = System.currentTimeMillis(),
            activeTheme = activeTheme,
            perAppOverrides = overrides,
            savedRecipes = recipes
        )
        return IconExporter.serializeRecipeBundle(bundle)
    }

    /**
     * Imports a `.ipfa` JSON recipe bundle and restores theme settings + per-app overrides offline.
     */
    suspend fun importThemeRecipeBundleJson(rawJson: String): Result<ThemeRecipeBundle> {
        val parsed = IconExporter.deserializeRecipeBundle(rawJson)
        parsed.onSuccess { bundle ->
            updateActiveTheme(bundle.activeTheme, syncWidgets = false)
            bundle.perAppOverrides.forEach { override ->
                database.appOverrideDao().upsert(
                    AppOverrideEntity(
                        packageName = override.packageName,
                        overrideJson = json.encodeToString(override)
                    )
                )
            }
            bitmapCache.clear()
            AppIconWidgetProvider.requestSyncAllWidgets(appContext)
        }
        return parsed
    }

    fun isDeviceDarkMode(): Boolean {
        val mask = appContext.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mask == Configuration.UI_MODE_NIGHT_YES
    }

    /**
     * Reads live Android 12+ Material You wallpaper dynamic color tokens (with clean Material 3 fallback on Android 8–11).
     */
    fun resolveDynamicPaletteTokens(isDark: Boolean = isDeviceDarkMode()): DynamicPaletteTokens {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return runCatching {
                val res = appContext.resources
                val theme = appContext.theme
                if (isDark) {
                    DynamicPaletteTokens(
                        primary = res.getColor(android.R.color.system_accent1_200, theme),
                        onPrimary = res.getColor(android.R.color.system_accent1_800, theme),
                        primaryContainer = res.getColor(android.R.color.system_accent1_700, theme),
                        onPrimaryContainer = res.getColor(android.R.color.system_accent1_100, theme),
                        secondaryContainer = res.getColor(android.R.color.system_accent2_700, theme),
                        onSecondaryContainer = res.getColor(android.R.color.system_accent2_100, theme),
                        surfaceContainerHigh = res.getColor(android.R.color.system_neutral1_800, theme),
                        onSurface = res.getColor(android.R.color.system_neutral1_100, theme)
                    )
                } else {
                    DynamicPaletteTokens(
                        primary = res.getColor(android.R.color.system_accent1_600, theme),
                        onPrimary = res.getColor(android.R.color.system_accent1_0, theme),
                        primaryContainer = res.getColor(android.R.color.system_accent1_100, theme),
                        onPrimaryContainer = res.getColor(android.R.color.system_accent1_900, theme),
                        secondaryContainer = res.getColor(android.R.color.system_accent2_100, theme),
                        onSecondaryContainer = res.getColor(android.R.color.system_accent2_900, theme),
                        surfaceContainerHigh = res.getColor(android.R.color.system_neutral1_100, theme),
                        onSurface = res.getColor(android.R.color.system_neutral1_900, theme)
                    )
                }
            }.getOrElse { fallbackDynamicTokens(isDark) }
        }
        return fallbackDynamicTokens(isDark)
    }

    private fun fallbackDynamicTokens(isDark: Boolean): DynamicPaletteTokens {
        return if (isDark) {
            DynamicPaletteTokens(
                primary = 0xFFA8C7FA.toInt(),
                onPrimary = 0xFF062E6F.toInt(),
                primaryContainer = 0xFF0842A0.toInt(),
                onPrimaryContainer = 0xFFD3E3FD.toInt(),
                secondaryContainer = 0xFF004A77.toInt(),
                onSecondaryContainer = 0xFFC2E7FF.toInt(),
                surfaceContainerHigh = 0xFF282A2C.toInt(),
                onSurface = 0xFFE3E3E3.toInt()
            )
        } else {
            DynamicPaletteTokens()
        }
    }
}
