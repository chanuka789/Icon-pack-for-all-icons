package com.iconpackforall.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.CuratedPalettes
import com.iconpackforall.app.engine.IconShape
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.ui.StudioViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Drives the real app on a fake phone with 24 apps. Each test also writes pictures of the screens it
 * visits to `app/build/screens`, which is the quickest way to review a visual change.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppScreensTest {

    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() = FakePhone.install()
    }).around(compose)

    private lateinit var vm: StudioViewModel

    @Before
    fun start() {
        vm = ViewModelProvider(compose.activity)[StudioViewModel::class.java]
        await { vm.apps.value.size >= 24 && vm.settings.value != null }
        compose.runOnIdle {
            vm.edit { IconThemeConfig() }
            vm.setPreviewNight(false)
        }
    }

    @After
    fun finishPendingSave() {
        // The style is stored 350 ms after the last change: let that happen before the fake phone goes away
        Thread.sleep(500)
        compose.waitForIdle()
    }

    /** Waits for background work, letting the main thread run in between. */
    private fun await(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 15_000
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "Timed out waiting for the app" }
            Thread.sleep(20)
            compose.waitForIdle()
        }
    }

    /** Lets icons that render in the background arrive on screen. */
    private fun settle() = repeat(12) {
        Thread.sleep(60)
        compose.waitForIdle()
    }

    private fun shoot(name: String) {
        settle()
        val dir = File(System.getProperty("screens.dir") ?: return).apply { mkdirs() }
        val image = compose.runOnUiThread {
            // The last root is the top window: a sheet or dialog if one is open
            val roots = compose.onAllNodes(isRoot()).fetchSemanticsNodes().map { (it.root as ViewRootForTest).view.rootView }
            val base = roots.first()
            Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888).also { picture ->
                val canvas = Canvas(picture)
                roots.distinct().forEachIndexed { index, view ->
                    if (index > 0) canvas.drawColor(0x66000000)
                    canvas.save()
                    if (view.height < base.height) canvas.translate((base.width - view.width) / 2f, (base.height - view.height) / 2f)
                    view.draw(canvas)
                    canvas.restore()
                }
            }
        }
        File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tab(name: String) {
        compose.onAllNodesWithText(name).onLast().performClick()
        compose.waitForIdle()
    }

    @Test
    fun styleDecksChangeThePackAndUndoRestoresIt() {
        shoot("style-packs")
        tab("Color"); shoot("style-color")
        compose.onNodeWithText("Custom").performClick()
        assertEquals(AutoColorMode.CUSTOM_COLORS, vm.theme.value.colorMode)
        shoot("style-color-custom")
        tab("Shape")
        compose.onNodeWithText("Teardrop").performClick()
        assertEquals(IconShape.TEARDROP, vm.theme.value.shape)
        shoot("style-shape")
        tab("Symbol"); shoot("style-symbol")
        tab("Finish"); shoot("style-finish")

        compose.onNodeWithContentDescription("Undo last change").performClick()
        assertEquals(IconShape.SQUIRCLE, vm.theme.value.shape)
        compose.onNodeWithContentDescription("Undo last change").performClick()
        assertEquals(AutoColorMode.AUTO_APP_DOMINANT, vm.theme.value.colorMode)
    }

    @Test
    fun choosingADayColorWhileLookingAtNightShowsTheDayLook() {
        compose.runOnIdle { vm.setPreviewNight(true) }
        shoot("style-night")
        tab("Color")
        compose.onNodeWithText("Custom").performClick()
        compose.waitForIdle()
        assertEquals("The new colors would be invisible behind the night look", false, vm.previewNight.value)
    }

    @Test
    fun anAppCanBeFoundFixedAndReset() {
        tab("Icons"); shoot("icons")
        compose.onNode(hasSetTextAction()).performTextInput("maps")
        compose.waitForIdle()
        compose.onNode(hasText("Maps") and hasClickAction()).performClick()
        shoot("icon-sheet")
        compose.onNodeWithText("Letter").performClick()
        await { vm.overrides.value.containsKey(FakePhone.packageOf("Maps")) }
        settle()
        compose.onNodeWithText("Changed by you").assertIsDisplayed()
        compose.onNodeWithText("Reset").performClick()
        await { vm.overrides.value.isEmpty() }
    }

    @Test
    fun editorAsksBeforeDroppingChangesAndUpdatesTheSameSavedIcon() {
        compose.runOnIdle { vm.openBlankEditor() }
        shoot("editor")
        tab("Color"); shoot("editor-color")
        tab("Shape")
        compose.onNodeWithText("Hexagon").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        shoot("editor-discard")
        compose.onNodeWithText("Discard changes?").assertIsDisplayed()
        compose.onNodeWithText("Keep editing").performClick()

        val before = runBlocking { vm.repository.savedIconsFlow.first().size }
        compose.runOnIdle { repeat(2) { vm.saveEditedIcon(isDark = false) } } // an impatient double tap
        await { vm.editor.value?.savedId != null }
        settle()
        assertEquals(before + 1, runBlocking { vm.repository.savedIconsFlow.first().size })
        val id = vm.editor.value?.savedId
        compose.onNodeWithText("Circle").performClick()
        compose.onNodeWithText("Save").performClick()
        await { vm.editor.value?.hasChanges == false }
        assertEquals("Saving again must not create a copy", id, vm.editor.value?.savedId)

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        assertNull(vm.editor.value)
        tab("Library"); shoot("library-icons")
        compose.onAllNodesWithText("My icon").onFirst().performClick()
        shoot("library-icon-sheet")
    }

    @Test
    fun otherScreensOpen() {
        compose.runOnIdle { vm.savePack("Harbour") }
        tab("Library")
        compose.onNodeWithText("Packs (", substring = true).performClick()
        shoot("library-packs")
        tab("Apply"); shoot("apply")
        compose.onNodeWithText("Save ZIP").performScrollTo(); shoot("apply-end")
        tab("Style")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Appearance").assertIsDisplayed()
        shoot("settings")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Build pack with", substring = true).performClick()
        shoot("build")
        compose.onNodeWithText("Pack name").assertIsDisplayed()
    }

    @Test
    fun surpriseMeAlwaysGivesAReadableLook() {
        val before = vm.theme.value
        compose.onNodeWithText("Surprise me").performClick()
        compose.waitForIdle()
        assertNotEquals(before, vm.theme.value)
        shoot("style-shuffled")
    }

    @Test
    @Config(qualifiers = "w412dp-h892dp-night-xhdpi")
    fun darkTheme() {
        compose.runOnIdle { vm.usePack(CuratedPalettes.presets.first { it.id == "oled_neon" }.config) }
        Thread.sleep(300)
        shoot("dark-style")
        tab("Icons"); shoot("dark-icons")
        tab("Apply"); shoot("dark-apply")
    }

    @Test
    @Config(qualifiers = "w840dp-h700dp-xhdpi")
    fun wideWindowPutsStageBesideTheDeck() {
        shoot("wide-style")
        tab("Icons"); shoot("wide-icons")
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun smallPhoneWithLargeText() {
        RuntimeEnvironment.setFontScale(1.3f)
        tab("Color"); shoot("small-color")
        tab("Apply"); shoot("small-apply")
    }
}
