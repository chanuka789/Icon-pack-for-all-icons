package com.iconpackforall.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iconpackforall.app.BuildConfig
import com.iconpackforall.app.IconPackApplication
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.data.apps.InstalledAppInfo
import com.iconpackforall.app.data.apps.UtilityIconItem
import com.iconpackforall.app.data.export.IconExporter
import com.iconpackforall.app.data.export.ZipIconEntry
import com.iconpackforall.app.data.local.AppSettingsState
import com.iconpackforall.app.data.local.CustomIconEntity
import com.iconpackforall.app.data.local.ThemePresetEntity
import com.iconpackforall.app.data.update.AppUpdateChecker
import com.iconpackforall.app.data.update.UpdateCheckResult
import com.iconpackforall.app.engine.AppUiThemeMode
import com.iconpackforall.app.engine.ColorHarmony
import com.iconpackforall.app.engine.CuratedPalettes
import com.iconpackforall.app.engine.IconEditorRecipe
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.engine.PreviewWallpaper
import com.iconpackforall.app.engine.apkbuilder.DynamicIconPackApkBuilder
import com.iconpackforall.app.engine.apkbuilder.ExportedPackResult
import com.iconpackforall.app.engine.apkbuilder.InstalledPack
import com.iconpackforall.app.launcher.ShortcutPinner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A short notice at the bottom of the screen, optionally with one action such as Undo. */
class Notice(
    val text: String,
    val actionLabel: String? = null,
    val onAction: () -> Unit = {},
    val onDismissed: () -> Unit = {}
)

sealed interface BuildState {
    data object Idle : BuildState
    data class Running(val progress: Float, val step: String) : BuildState
    data class Ready(val pack: ExportedPackResult) : BuildState
    data class Failed(val message: String) : BuildState
}

data class ExportState(val progress: Float, val label: String)

/** The icon open in the editor. [savedId] is set when it came from the library, so saving updates it. */
data class EditorSession(
    val initial: IconEditorRecipe,
    val recipe: IconEditorRecipe = initial,
    val savedId: Long? = null
) {
    val hasChanges: Boolean get() = recipe != initial
}

/**
 * Holds everything that must outlive a single screen: the style being edited (with undo), the editor
 * session, and long-running builds and exports, which now survive rotation and tab changes.
 */
class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as IconPackApplication
    val repository: IconPackRepository = app.repository

    /** Null until stored settings are read, so the first frame never flashes default colors. */
    val settings: StateFlow<AppSettingsState?> =
        repository.settingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val overrides: StateFlow<Map<String, PerAppOverride>> =
        repository.perAppOverridesFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val apps: StateFlow<List<InstalledAppInfo>> = repository.installedApps

    // ---- Style -------------------------------------------------------------------------------------

    private val _theme = MutableStateFlow(IconThemeConfig())

    /** The style on screen. Updated at once; written to storage shortly after the last change. */
    val theme: StateFlow<IconThemeConfig> = _theme

    private val undoStack = ArrayDeque<IconThemeConfig>()
    private var lastEditKey: String? = null
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo
    private var saveJob: Job? = null

    private val _previewNight = MutableStateFlow(repository.isDeviceDarkMode())
    val previewNight: StateFlow<Boolean> = _previewNight

    // ---- Everything else ---------------------------------------------------------------------------

    private val _editor = MutableStateFlow<EditorSession?>(null)
    val editor: StateFlow<EditorSession?> = _editor

    private var saveIconJob: Job? = null

    private val noticeChannel = Channel<Notice>(Channel.BUFFERED)
    val notices: Flow<Notice> = noticeChannel.receiveAsFlow()

    private val _build = MutableStateFlow<BuildState>(BuildState.Idle)
    val build: StateFlow<BuildState> = _build
    private var buildJob: Job? = null

    private val _export = MutableStateFlow<ExportState?>(null)
    val export: StateFlow<ExportState?> = _export
    private var exportJob: Job? = null

    private val _installedPack = MutableStateFlow<InstalledPack?>(null)
    val installedPack: StateFlow<InstalledPack?> = _installedPack

    private val _update = MutableStateFlow<UpdateCheckResult?>(null)
    val update: StateFlow<UpdateCheckResult?> = _update
    private val _checkingUpdate = MutableStateFlow(false)
    val checkingUpdate: StateFlow<Boolean> = _checkingUpdate

    init {
        viewModelScope.launch { _theme.value = repository.settingsFlow.first().activeTheme }
        viewModelScope.launch { repository.refreshInstalledApps() }
        viewModelScope.launch { repository.packageChanges.collect { refreshInstalledPack() } }
    }

    fun notify(text: String) = notify(Notice(text))

    private fun notify(notice: Notice) {
        noticeChannel.trySend(notice)
    }

    /**
     * Changes the style. Edits that share a [key] (a slider being dragged) collapse into one undo step.
     */
    fun edit(key: String? = null, transform: (IconThemeConfig) -> IconThemeConfig) {
        val before = _theme.value
        val after = transform(before)
        if (after == before) return
        if (key == null || key != lastEditKey) {
            undoStack.addLast(before)
            if (undoStack.size > 40) undoStack.removeFirst()
            _canUndo.value = true
        }
        lastEditKey = key
        apply(after)
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        lastEditKey = null
        _canUndo.value = undoStack.isNotEmpty()
        apply(previous)
    }

    /** Edits a color choice. If the night look is hiding it, the preview flips to day so the change shows. */
    fun editColors(key: String? = null, transform: (IconThemeConfig) -> IconThemeConfig) {
        edit(key, transform)
        if (_previewNight.value && ColorHarmony.resolveEffectiveTheme(_theme.value, true).colorMode != _theme.value.colorMode) {
            _previewNight.value = false
        }
    }

    fun usePack(config: IconThemeConfig) = editColors { config }

    fun shuffle() = editColors { CuratedPalettes.shuffled() }

    private fun apply(config: IconThemeConfig) {
        _theme.value = config
        saveJob?.cancel()
        // appScope: leaving the app right after a change must not lose it
        saveJob = app.appScope.launch {
            delay(350)
            repository.updateActiveTheme(config)
        }
    }

    fun setPreviewNight(night: Boolean) {
        _previewNight.value = night
    }

    fun nextWallpaper() {
        val current = settings.value?.previewWallpaper ?: return
        val all = PreviewWallpaper.entries
        viewModelScope.launch { repository.setPreviewWallpaper(all[(current.ordinal + 1) % all.size]) }
    }

    fun savePack(name: String) {
        val config = _theme.value
        viewModelScope.launch {
            repository.saveThemePreset(name, config)
            notify("Saved \"${name.trim()}\" to your library")
        }
    }

    fun deletePack(entity: ThemePresetEntity) {
        viewModelScope.launch {
            repository.deleteThemePreset(entity.id)
            notify(Notice("Deleted \"${entity.name}\"", "Undo", onAction = {
                viewModelScope.launch { repository.restoreThemePreset(entity) }
            }))
        }
    }

    // ---- Apps --------------------------------------------------------------------------------------

    fun reloadApps() {
        viewModelScope.launch {
            repository.refreshInstalledApps(forceReloadIcons = true)
            notify("Reloaded ${apps.value.size} apps")
        }
    }

    fun setOverride(override: PerAppOverride) {
        viewModelScope.launch {
            if (override == PerAppOverride(override.packageName)) {
                repository.clearPerAppOverride(override.packageName)
            } else {
                repository.savePerAppOverride(override)
            }
        }
    }

    fun clearOverride(packageName: String, label: String) {
        val previous = overrides.value[packageName] ?: return
        viewModelScope.launch {
            repository.clearPerAppOverride(packageName)
            notify(Notice("$label follows the pack again", "Undo", onAction = {
                viewModelScope.launch { repository.savePerAppOverride(previous) }
            }))
        }
    }

    fun recipeFor(target: InstalledAppInfo): IconEditorRecipe = IconEditorRecipe.fromTheme(
        config = _theme.value,
        isSystemDark = _previewNight.value,
        targetPackageName = target.packageName,
        targetActivityName = target.activityName,
        label = target.label,
        override = overrides.value[target.packageName],
        isCalendar = IconRenderer.isLikelyCalendarPackage(target.packageName)
    )

    fun recipeFor(item: UtilityIconItem): IconEditorRecipe = IconEditorRecipe.fromTheme(
        config = _theme.value,
        isSystemDark = _previewNight.value,
        targetPackageName = item.id,
        targetActivityName = "",
        label = item.label,
        symbolId = item.symbolId,
        isCalendar = item.isDynamicCalendar
    )

    // ---- Single icons ------------------------------------------------------------------------------

    fun openEditor(recipe: IconEditorRecipe, savedId: Long? = null) {
        _editor.value = EditorSession(initial = recipe, savedId = savedId)
    }

    fun openBlankEditor() = openEditor(
        IconEditorRecipe.fromTheme(
            config = _theme.value,
            isSystemDark = _previewNight.value,
            targetPackageName = "",
            targetActivityName = "",
            label = "My icon",
            symbolId = "star"
        )
    )

    fun editRecipe(transform: (IconEditorRecipe) -> IconEditorRecipe) {
        _editor.update { session -> session?.copy(recipe = transform(session.recipe)) }
    }

    fun closeEditor() {
        _editor.value = null
    }

    fun importPhoto(uri: Uri) {
        viewModelScope.launch {
            val path = repository.importPhoto(uri)
            if (path == null) {
                notify("That photo couldn't be opened. Try another one.")
            } else {
                editRecipe { it.copy(photoUriString = path) }
            }
        }
    }

    fun saveEditedIcon(isDark: Boolean) {
        val session = _editor.value ?: return
        if (saveIconJob?.isActive == true) return // a double tap must not save two copies
        saveIconJob = viewModelScope.launch {
            val bitmap = repository.renderRecipe(session.recipe, isDark)
            val id = repository.saveCustomIcon(session.recipe, bitmap, existingId = session.savedId)
            // Later saves update this same icon
            _editor.update { it?.copy(initial = session.recipe, savedId = id) }
            notify("Saved ${session.recipe.label} to your library")
        }
    }

    fun saveIcon(recipe: IconEditorRecipe, isDark: Boolean) {
        viewModelScope.launch {
            repository.saveCustomIcon(recipe, repository.renderRecipe(recipe, isDark))
            notify("Saved ${recipe.label} to your library")
        }
    }

    fun pinIcon(recipe: IconEditorRecipe, isDark: Boolean) {
        viewModelScope.launch { pin(recipe, repository.renderRecipe(recipe, isDark, sizePx = 256)) }
    }

    fun exportIconPng(recipe: IconEditorRecipe, isDark: Boolean) {
        viewModelScope.launch { savePng(repository.renderRecipe(recipe, isDark), recipe.label) }
    }

    /** Library icons are used exactly as saved, even if their app or photo is gone by now. */
    fun pinSavedIcon(entity: CustomIconEntity) {
        viewModelScope.launch {
            val bitmap = repository.loadSavedBitmap(entity.renderedPngPath) ?: return@launch notify(MISSING_PICTURE)
            pin(
                IconEditorRecipe(
                    targetPackageName = entity.targetPackageName,
                    targetActivityName = entity.targetActivityName,
                    label = entity.label
                ),
                bitmap
            )
        }
    }

    fun exportSavedIcon(entity: CustomIconEntity) {
        viewModelScope.launch {
            val bitmap = repository.loadSavedBitmap(entity.renderedPngPath) ?: return@launch notify(MISSING_PICTURE)
            savePng(bitmap, entity.label)
        }
    }

    private fun pin(target: IconEditorRecipe, bitmap: Bitmap) {
        val asked = ShortcutPinner.pinAppShortcut(
            context = app,
            targetPackageName = target.targetPackageName,
            targetActivityName = target.targetActivityName,
            label = target.label,
            iconBitmap = bitmap
        )
        if (!asked) notify("Your launcher doesn't allow pinned icons. Add an icon widget instead.")
    }

    private suspend fun savePng(bitmap: Bitmap, label: String) {
        val result = IconExporter.savePngToGallery(app, bitmap, label)
        notify(if (result.isSuccess) "Saved to $GALLERY_FOLDER" else "Couldn't save the picture. Check free space.")
    }

    fun exportIconLayers(recipe: IconEditorRecipe, isDark: Boolean) {
        viewModelScope.launch {
            val layers = repository.renderRecipeLayers(recipe, isDark)
            val result = IconExporter.saveAdaptiveSetToGallery(app, layers, recipe.label)
            notify(if (result.isSuccess) "Saved 3 layers to $GALLERY_FOLDER" else "Couldn't save the layers. Check free space.")
        }
    }

    fun toggleFavorite(entity: CustomIconEntity) {
        viewModelScope.launch { repository.toggleFavorite(entity.id, !entity.isFavorite) }
    }

    fun deleteIcon(entity: CustomIconEntity) {
        viewModelScope.launch {
            repository.removeCustomIcon(entity)
            notify(
                Notice(
                    "Deleted ${entity.label}", "Undo",
                    onAction = { viewModelScope.launch { repository.restoreCustomIcon(entity) } },
                    onDismissed = { app.appScope.launch { repository.deleteIconFile(entity) } }
                )
            )
        }
    }

    // ---- Pack APK ----------------------------------------------------------------------------------

    fun refreshInstalledPack() {
        viewModelScope.launch {
            _installedPack.value = withContext(Dispatchers.IO) { DynamicIconPackApkBuilder.findInstalledPack(app) }
        }
    }

    fun buildPack(name: String, night: Boolean) {
        if (buildJob?.isActive == true) return
        val config = _theme.value
        _build.value = BuildState.Running(0f, "Starting")
        buildJob = viewModelScope.launch {
            try {
                val result = DynamicIconPackApkBuilder.buildFromRepository(
                    context = app,
                    repository = repository,
                    packName = name,
                    config = config,
                    overrides = overrides.value,
                    isSystemDark = night,
                    onProgress = { progress, step -> _build.value = BuildState.Running(progress, step) }
                )
                repository.saveThemePreset(result.packName, config)
                repository.saveLastBuiltTheme(config)
                refreshInstalledPack()
                _build.value = BuildState.Ready(result)
                if (installedPack.value?.canUpdate != false) install(result)
            } catch (e: CancellationException) {
                _build.value = BuildState.Idle
                throw e
            } catch (e: Exception) {
                _build.value = BuildState.Failed("The pack couldn't be built. Free up some storage and try again.")
            }
        }
    }

    fun cancelBuild() {
        buildJob?.cancel()
    }

    fun dismissBuild() {
        if (buildJob?.isActive != true) _build.value = BuildState.Idle
    }

    fun install(result: ExportedPackResult) {
        if (!DynamicIconPackApkBuilder.launchApkInstaller(app, result.apkFile)) {
            notify("Android couldn't open the installer. Allow this app to install apps in Settings.")
        }
    }

    // ---- Files -------------------------------------------------------------------------------------

    fun exportZip(uri: Uri, sizePx: Int, includeLayers: Boolean) = runExport(
        label = "Writing ZIP",
        onCancelled = { runCatching { DocumentsContract.deleteDocument(app.contentResolver, uri) } }
    ) { report ->
        val config = _theme.value
        val night = _previewNight.value
        val targets = apps.value
        val total = (targets.size + repository.utilityIcons.size).coerceAtLeast(1)
        val out = app.contentResolver.openOutputStream(uri) ?: error("No output stream")
        val files = IconExporter.streamZipArchive(out, includeLayers) { emit ->
            targets.forEachIndexed { index, target ->
                val override = overrides.value[target.packageName]
                repository.renderInstalledAppIcon(target, config, override, night, sizePx)?.let { preview ->
                    val layers = if (includeLayers) {
                        repository.renderInstalledAppAdaptiveLayers(target, config, override, night, sizePx)
                    } else {
                        null
                    }
                    emit(ZipIconEntry("${target.label}_${target.packageName}", preview, layers))
                }
                report((index + 1f) / total)
            }
            repository.utilityIcons.forEachIndexed { index, item ->
                emit(ZipIconEntry("utility_${item.label}", repository.renderUtilityIcon(item, config, night, sizePx)))
                report((targets.size + index + 1f) / total)
            }
        }
        "ZIP saved with $files pictures"
    }

    fun exportPngs(sizePx: Int) = runExport("Saving pictures") { report ->
        val config = _theme.value
        val night = _previewNight.value
        val targets = apps.value
        var saved = 0
        targets.forEachIndexed { index, target ->
            val bitmap = repository.renderInstalledAppIcon(
                target, config, overrides.value[target.packageName], night, sizePx
            )
            if (bitmap != null && IconExporter.savePngToGallery(app, bitmap, target.label).isSuccess) saved++
            report((index + 1f) / targets.size)
        }
        if (saved == targets.size) "Saved $saved pictures to $GALLERY_FOLDER"
        else "Saved $saved of ${targets.size} pictures to $GALLERY_FOLDER"
    }

    fun cancelExport() {
        exportJob?.cancel()
    }

    private fun runExport(
        label: String,
        onCancelled: () -> Unit = {},
        block: suspend (report: suspend (Float) -> Unit) -> String
    ) {
        if (exportJob?.isActive == true) return
        _export.value = ExportState(0f, label)
        exportJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val done = block { progress ->
                    ensureActive()
                    _export.value = ExportState(progress, label)
                }
                notify(done)
            } catch (e: CancellationException) {
                onCancelled()
                throw e
            } catch (e: Exception) {
                onCancelled()
                notify("The export stopped. Check free space and try again.")
            } finally {
                _export.value = null
            }
        }
    }

    // ---- Backup ------------------------------------------------------------------------------------

    fun backUp(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = repository.exportThemeRecipeBundleJson()
                    val out = app.contentResolver.openOutputStream(uri) ?: error("No output stream")
                    out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                }.isSuccess
            }
            notify(if (ok) "Backup saved" else "The backup couldn't be saved. Try another folder.")
        }
    }

    fun restore(uri: Uri) {
        viewModelScope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            val bundle = raw?.let { repository.importThemeRecipeBundleJson(it).getOrNull() }
            if (bundle == null) {
                notify("That file isn't a backup from this app.")
                return@launch
            }
            edit { bundle.activeTheme }
            notify(
                "Restored ${bundle.savedRecipes.size} icons, ${bundle.savedPresets.size} packs " +
                    "and ${bundle.perAppOverrides.size} tweaks"
            )
        }
    }

    // ---- Settings ----------------------------------------------------------------------------------

    fun setUiTheme(mode: AppUiThemeMode) {
        viewModelScope.launch { repository.setUiThemeMode(mode) }
    }

    fun setWallpaperColors(enabled: Boolean) {
        viewModelScope.launch { repository.setUseDynamicColorUi(enabled) }
    }

    fun checkForUpdate() {
        if (_checkingUpdate.value) return
        viewModelScope.launch {
            _checkingUpdate.value = true
            _update.value = AppUpdateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
            _checkingUpdate.value = false
        }
    }

    companion object {
        private const val MISSING_PICTURE = "This icon's picture is missing. Open it in the editor and save it again."
        const val GALLERY_FOLDER = "Pictures/IconPackForAllIcons"
    }
}
