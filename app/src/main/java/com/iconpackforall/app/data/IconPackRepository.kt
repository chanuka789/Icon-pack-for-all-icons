package com.iconpackforall.app.data

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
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
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.DynamicPaletteTokens
import com.iconpackforall.app.engine.ExtractedIconSource
import com.iconpackforall.app.engine.IconBitmapCache
import com.iconpackforall.app.engine.IconEditorRecipe
import com.iconpackforall.app.engine.IconExtractor
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.engine.PreviewWallpaper
import com.iconpackforall.app.engine.AppUiThemeMode
import com.iconpackforall.app.engine.SavedPresetRecipe
import com.iconpackforall.app.engine.ThemeRecipeBundle
import com.iconpackforall.app.launcher.widget.AppIconWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate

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

    private val _packageChanges = MutableStateFlow(0)

    /** Ticks whenever an app (or the built icon pack) is installed, updated or removed. */
    val packageChanges: StateFlow<Int> = _packageChanges

    suspend fun onPackageChanged(packageName: String) {
        appsRepository.invalidatePackage(packageName)
        bitmapCache.clear()
        refreshInstalledApps()
        _packageChanges.value++
        AppIconWidgetProvider.requestSyncAllWidgets(appContext)
    }

    suspend fun refreshInstalledApps(forceReloadIcons: Boolean = false) {
        if (forceReloadIcons) bitmapCache.clear()
        appsRepository.refreshApps(forceReloadIcons)
    }

    suspend fun updateActiveTheme(config: IconThemeConfig, syncWidgets: Boolean = true) {
        settingsStore.saveActiveTheme(config)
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
        AppIconWidgetProvider.requestSyncAllWidgets(appContext)
    }

    suspend fun clearPerAppOverride(packageName: String) {
        database.appOverrideDao().deleteByPackage(packageName)
        AppIconWidgetProvider.requestSyncAllWidgets(appContext)
    }

    suspend fun getPerAppOverrideSync(packageName: String): PerAppOverride? {
        val raw = database.appOverrideDao().getByPackage(packageName) ?: return null
        return runCatching { json.decodeFromString<PerAppOverride>(raw.overrideJson) }.getOrNull()
    }

    suspend fun saveCustomIcon(
        recipe: IconEditorRecipe,
        renderedBitmap: Bitmap,
        isFavorite: Boolean = false,
        existingId: Long? = null
    ): Long {
        val path = IconExporter.saveInternalIconPng(appContext, renderedBitmap, recipe.label)
        val now = System.currentTimeMillis()
        val previous = existingId?.let { database.customIconDao().getById(it) }
        val id = database.customIconDao().upsert(
            CustomIconEntity(
                id = previous?.id ?: 0L,
                targetPackageName = recipe.targetPackageName,
                targetActivityName = recipe.targetActivityName,
                label = recipe.label,
                recipeJson = json.encodeToString(recipe),
                renderedPngPath = path,
                isFavorite = previous?.isFavorite ?: isFavorite,
                createdAt = previous?.createdAt ?: now,
                updatedAt = now
            )
        )
        if (previous != null) {
            deleteIconFile(previous)
            // Widgets showing this saved icon pick up the edit
            AppIconWidgetProvider.requestSyncAllWidgets(appContext)
        }
        return id
    }

    suspend fun toggleFavorite(id: Long, isFavorite: Boolean) {
        database.customIconDao().setFavorite(id, isFavorite)
    }

    /** Removes the icon from the library but keeps its picture, so the removal can still be undone. */
    suspend fun removeCustomIcon(entity: CustomIconEntity) {
        database.customIconDao().deleteById(entity.id)
    }

    suspend fun restoreCustomIcon(entity: CustomIconEntity) {
        database.customIconDao().upsert(entity)
    }

    suspend fun deleteIconFile(entity: CustomIconEntity) {
        withContext(Dispatchers.IO) {
            runCatching { File(entity.renderedPngPath).delete() }
        }
    }

    /** Saves a named look. Saving under a name that already exists updates it instead of adding a twin. */
    suspend fun saveThemePreset(name: String, config: IconThemeConfig): Long {
        val cleanName = name.trim().ifBlank { "My pack" }
        val existing = database.themePresetDao().findByName(cleanName)
        return database.themePresetDao().insert(
            ThemePresetEntity(
                id = existing?.id ?: 0L,
                name = cleanName,
                configJson = json.encodeToString(config)
            )
        )
    }

    suspend fun restoreThemePreset(entity: ThemePresetEntity) {
        database.themePresetDao().insert(entity)
    }

    suspend fun saveLastBuiltTheme(config: IconThemeConfig) = settingsStore.saveLastBuiltTheme(config)

    /**
     * Copies a picked photo into app storage (upright and no larger than needed) and returns its path.
     * Picker links expire, so keeping only the link would lose the picture the next time it is edited.
     */
    suspend fun importPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodePhoto(uri) ?: return@runCatching null
            val dir = File(appContext.filesDir, "editor_photos").apply { mkdirs() }
            val file = File(dir, "photo_${System.currentTimeMillis()}.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            file.absolutePath
        }.getOrNull()
    }

    private fun decodePhoto(uri: Uri): Bitmap? {
        val target = 1024
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(appContext.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > target) {
                    val scale = target.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        appContext.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return appContext.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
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
        val tokens = resolveDynamicPaletteTokens(isSystemDark)
        val key = cacheKey(
            app.packageName, config, override, isSystemDark, sizePx, tokens,
            showsDate = override?.useDynamicCalendar == true || IconRenderer.isLikelyCalendarPackage(app.packageName)
        )
        bitmapCache.get(key)?.let { return it }

        val source = sourceFor(app, sizePx) ?: return null
        return withContext(Dispatchers.Default) {
            val rendered = IconRenderer.renderAppIcon(
                source = source,
                config = config,
                dynamicTokens = tokens,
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
        val source = sourceFor(app, sizePx) ?: return null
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
        val tokens = resolveDynamicPaletteTokens(isSystemDark)
        val key = cacheKey(item.id, config, null, isSystemDark, sizePx, tokens, showsDate = item.isDynamicCalendar)
        bitmapCache.get(key)?.let { return it }
        return withContext(Dispatchers.Default) {
            val rendered = IconRenderer.renderBuiltinUtilityIcon(
                symbolId = item.symbolId,
                label = item.label,
                config = config,
                dynamicTokens = tokens,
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

    private suspend fun sourceFor(app: InstalledAppInfo, sizePx: Int): ExtractedIconSource? =
        if (sizePx > IconExtractor.PREVIEW_SIZE) {
            appsRepository.getExportSource(app.packageName, app.label)
        } else {
            appsRepository.getExtractedSource(app)
        }

    private fun cacheKey(
        id: String,
        config: IconThemeConfig,
        override: PerAppOverride?,
        isDark: Boolean,
        sizePx: Int,
        tokens: DynamicPaletteTokens,
        showsDate: Boolean
    ) = IconBitmapCache.Key(
        iconId = id,
        config = config,
        override = override,
        isSystemDark = isDark,
        sizePx = sizePx,
        date = if (showsDate) LocalDate.now() else null,
        palette = tokens.takeIf {
            config.colorMode == AutoColorMode.MATERIAL_YOU || config.nightColorMode == AutoColorMode.MATERIAL_YOU
        }
    )

    /** Renders an edited icon at full detail, for saving, pinning and exporting. */
    suspend fun renderRecipe(recipe: IconEditorRecipe, isDark: Boolean, sizePx: Int = 512): Bitmap {
        val source = recipeSource(recipe, export = sizePx > IconExtractor.PREVIEW_SIZE * 2)
        val photo = recipe.photoUriString?.let { loadSavedBitmap(it) }
        return withContext(Dispatchers.Default) {
            IconRenderer.renderEditorRecipe(recipe, source, photo, resolveDynamicPaletteTokens(isDark), isDark, sizePx)
        }
    }

    suspend fun renderRecipeLayers(recipe: IconEditorRecipe, isDark: Boolean, sizePx: Int = 512): AdaptiveIconLayers {
        val source = recipeSource(recipe, export = true)
        val photo = recipe.photoUriString?.let { loadSavedBitmap(it) }
        return withContext(Dispatchers.Default) {
            IconRenderer.renderEditorAdaptiveLayers(
                recipe, source, photo, resolveDynamicPaletteTokens(isDark), isDark, sizePx
            )
        }
    }

    private suspend fun recipeSource(recipe: IconEditorRecipe, export: Boolean): ExtractedIconSource? {
        val pkg = recipe.targetPackageName
        if (pkg.isBlank() || pkg.startsWith("utility.")) return null
        return if (export) appsRepository.getExportSource(pkg, recipe.label) else getExtractedSource(pkg, recipe.label)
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
        val presets = database.themePresetDao().getAllSync().mapNotNull { entity ->
            decodeThemePreset(entity)?.let { SavedPresetRecipe(entity.name, it) }
        }
        val bundle = ThemeRecipeBundle(
            exportedAtEpochMs = System.currentTimeMillis(),
            activeTheme = activeTheme,
            perAppOverrides = overrides,
            savedRecipes = recipes,
            savedPresets = presets
        )
        return IconExporter.serializeRecipeBundle(bundle)
    }

    /**
     * Imports a `.ipfa` JSON recipe bundle: theme, per-app overrides, saved packs and saved icons.
     * Things that are already in the library are left alone, so importing twice does not create copies.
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
            bundle.savedPresets.forEach { saveThemePreset(it.name, it.config) }
            val alreadySaved = database.customIconDao().getAllSync().mapNotNull { decodeRecipe(it) }.toSet()
            val isDark = isDeviceDarkMode()
            // Oldest first, so the library keeps its original order
            bundle.savedRecipes.asReversed().filterNot { it in alreadySaved }.forEach { recipe ->
                saveCustomIcon(recipe, renderRecipe(recipe, isDark))
            }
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
