package com.iconpackforall.app

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.ForegroundExtractionMode
import com.iconpackforall.app.engine.ForegroundSourceType
import com.iconpackforall.app.engine.IconEditorRecipe
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.launcher.IconPickerActivity
import com.iconpackforall.app.launcher.widget.WidgetConfigActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The screens launchers open, and the backup file. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LauncherScreensTest {

    private val app get() = ApplicationProvider.getApplicationContext<IconPackApplication>()
    private val repo: IconPackRepository get() = app.repository

    @Before
    fun phone() = FakePhone.install()

    private fun shoot(activity: Activity, name: String) {
        val view = activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        repeat(6) { // icons arrive over several frames
            repeat(8) {
                Thread.sleep(50)
                shadowOf(Looper.getMainLooper()).idle()
            }
            view.draw(Canvas(picture))
        }
        val dir = File(System.getProperty("screens.dir") ?: return).apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun iconPickerAndWidgetSetupOpen() {
        ActivityScenario.launch(IconPickerActivity::class.java).use { it.onActivity { a -> shoot(a, "picker") } }
        val setup = Intent(app, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7)
        ActivityScenario.launch<WidgetConfigActivity>(setup).use { it.onActivity { a -> shoot(a, "widget-setup") } }
    }

    @Test
    fun aBackupBringsBackIconsPacksAndTweaksWithoutCopies() = runBlocking {
        val recipe = IconEditorRecipe(label = "Bolt", sourceType = ForegroundSourceType.BUILTIN_SYMBOL, symbolId = "bolt")
        val theme = IconThemeConfig(colorMode = AutoColorMode.GOOGLE_COLORS)
        repo.saveCustomIcon(recipe, repo.renderRecipe(recipe, false))
        repo.saveThemePreset("Harbour", theme)
        repo.savePerAppOverride(PerAppOverride("com.example.maps", ForegroundExtractionMode.MONOGRAM_LETTER))
        val file = repo.exportThemeRecipeBundleJson()

        // Importing on the same phone adds nothing twice
        assertTrue(repo.importThemeRecipeBundleJson(file).isSuccess)
        assertEquals(1, repo.savedIconsFlow.first().size)
        assertEquals(1, repo.themePresetsFlow.first().size)

        // On an emptied library everything returns, pictures included
        repo.savedIconsFlow.first().forEach { repo.removeCustomIcon(it); repo.deleteIconFile(it) }
        repo.themePresetsFlow.first().forEach { repo.deleteThemePreset(it.id) }
        repo.clearPerAppOverride("com.example.maps")
        assertTrue(repo.importThemeRecipeBundleJson(file).isSuccess)
        val icon = repo.savedIconsFlow.first().single()
        assertEquals("Bolt", icon.label)
        assertNotNull(repo.loadSavedBitmap(icon.renderedPngPath))
        assertEquals("Harbour", repo.themePresetsFlow.first().single().name)
        assertEquals(1, repo.perAppOverridesFlow.first().size)
        assertTrue(repo.importThemeRecipeBundleJson("not a backup").isFailure)
    }

    @Test
    fun savingAPackUnderTheSameNameUpdatesIt() = runBlocking {
        val before = repo.themePresetsFlow.first().size
        repo.saveThemePreset("Dock", IconThemeConfig())
        repo.saveThemePreset("Dock", IconThemeConfig(colorMode = AutoColorMode.DARK_OLED))
        val packs = repo.themePresetsFlow.first()
        assertEquals(before + 1, packs.size)
        assertEquals(AutoColorMode.DARK_OLED, repo.decodeThemePreset(packs.first { it.name == "Dock" })?.colorMode)
    }
}
