package com.iconpackforall.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.iconpackforall.app.engine.AutoColorMode
import com.iconpackforall.app.engine.DynamicPaletteTokens
import com.iconpackforall.app.engine.IconExtractor
import com.iconpackforall.app.engine.IconShape
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.apkbuilder.DynamicIconPackApkBuilder
import com.iconpackforall.app.engine.apkbuilder.ExportedAppIconInput
import com.iconpackforall.app.engine.apkbuilder.MiniX509Generator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DynamicApkBuilderTest {

    @Test
    fun boxedAdaptiveForegroundDoesNotTurnIntoSolidSquare() {
        // Reproduces real-world adaptive icons like botim: transparent outer 108dp margin + solid colored box inside safe zone with white glyph
        val bmp = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1565C0.toInt() }
        canvas.drawRect(36f, 36f, 156f, 156f, boxPaint)
        val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        canvas.drawCircle(96f, 96f, 26f, logoPaint)

        val stripped = IconExtractor.stripUniformBackground(bmp)
        // Corner of the inner blue box (42,42) must now be stripped transparent!
        assertEquals(0, (stripped.getPixel(42, 42) ushr 24) and 0xFF)
        // White center logo (96,96) must remain opaque!
        assertEquals(255, (stripped.getPixel(96, 96) ushr 24) and 0xFF)
    }

    @Test
    fun buildsSpecCompliantV2SignedThemeParkApkVerifiedByAapt2AndApksigner() {
        val tempDir = Files.createTempDirectory("dynamic_apk_test").toFile()
        val outApk = File(tempDir, "CustomIconPack_ThemePark.apk")
        val creds = MiniX509Generator.getOrCreateCredentials(File(tempDir, "signer"))

        val sampleIcon = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).drawCircle(96f, 96f, 80f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4285F4.toInt() })
        }

        val result = DynamicIconPackApkBuilder.buildApkFromRenderedIcons(
            packName = "My Material You Pack",
            config = IconThemeConfig(colorMode = AutoColorMode.MATERIAL_YOU, shape = IconShape.CIRCLE),
            dynamicTokens = DynamicPaletteTokens(),
            isSystemDark = true,
            renderedApps = listOf(
                ExportedAppIconInput("com.samsung.android.dialer", "com.samsung.android.dialer.DialtactsActivity", "Phone", sampleIcon),
                ExportedAppIconInput("im.thebot.messenger", "im.thebot.messenger.MainActivity", "botim", sampleIcon)
            ),
            credentials = creds,
            outputApk = outApk,
            versionCode = 100
        )

        assertTrue(result.apkFile.exists())
        assertTrue(result.apkFile.length() > 10_000)

        // Verify with real Android SDK 35 apksigner & aapt2 when present in the build environment!
        val sdk = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: "/opt/android-sdk"
        val buildToolsDir = File(sdk, "build-tools").listFiles().orEmpty().filter { File(it, "aapt2").exists() }.maxOrNull()
            ?: File("missing")
        if (buildToolsDir.exists()) {
            val apksigner = File(buildToolsDir, "apksigner")
            val verifyProc = ProcessBuilder(apksigner.absolutePath, "verify", "--verbose", outApk.absolutePath)
                .redirectErrorStream(true)
                .start()
            val verifyOut = verifyProc.inputStream.bufferedReader().readText()
            assertEquals("apksigner verify failed:\n$verifyOut", 0, verifyProc.waitFor())
            assertTrue("Must be signed with APK Sig Scheme v2:\n$verifyOut", verifyOut.contains("v2 scheme (APK Signature Scheme v2): true"))

            val aapt2 = File(buildToolsDir, "aapt2")
            val badgingProc = ProcessBuilder(aapt2.absolutePath, "dump", "badging", outApk.absolutePath)
                .redirectErrorStream(true)
                .start()
            val badgingOut = badgingProc.inputStream.bufferedReader().readText()
            assertEquals("aapt2 dump badging failed:\n$badgingOut", 0, badgingProc.waitFor())
            assertTrue("Must contain exported package name:\n$badgingOut", badgingOut.contains("package: name='com.iconpackforall.exported'"))
            assertTrue("Must contain custom pack label:\n$badgingOut", badgingOut.contains("application-label:'My Material You Pack'"))

            val resProc = ProcessBuilder(aapt2.absolutePath, "dump", "resources", outApk.absolutePath)
                .redirectErrorStream(true)
                .start()
            val resOut = resProc.inputStream.bufferedReader().readText()
            assertEquals("aapt2 dump resources failed:\n$resOut", 0, resProc.waitFor())
            assertTrue("Must contain app_0 drawable:\n$resOut", resOut.contains("drawable/app_0"))
            assertTrue("Must contain app_1 drawable:\n$resOut", resOut.contains("drawable/app_1"))
            assertTrue("Must contain iconmask drawable:\n$resOut", resOut.contains("drawable/iconmask"))
            assertTrue("Must contain xml/appfilter:\n$resOut", resOut.contains("xml/appfilter"))
            assertTrue("Drawables MUST use (nodpi) config (0xFFFF) so Android does not shrink PNGs:\n$resOut", resOut.contains("(nodpi)"))
            assertTrue("Drawables must NEVER use (anydpi) config (0xFFFE):\n$resOut", !resOut.contains("(anydpi)"))
        }

        tempDir.deleteRecursively()
    }

    @Test
    fun calendarsAndSecondLauncherEntriesAreMapped() {
        val tempDir = Files.createTempDirectory("pack_test").toFile()
        val icon = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
        val png = java.io.ByteArrayOutputStream().also { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val result = DynamicIconPackApkBuilder.buildApkFromRenderedIcons(
            packName = "Tom & Jerry <3",
            config = IconThemeConfig(shape = IconShape.CIRCLE),
            dynamicTokens = DynamicPaletteTokens(),
            isSystemDark = false,
            renderedApps = listOf(
                ExportedAppIconInput("com.phone", listOf("com.phone.Dial", "com.phone.Contacts"), "Phone", png),
                ExportedAppIconInput("org.my.calendar", listOf("org.my.calendar.Main"), "Agenda", png, isCalendar = true)
            ),
            credentials = MiniX509Generator.getOrCreateCredentials(File(tempDir, "signer")),
            outputApk = File(tempDir, "pack.apk")
        )
        val filter = java.util.zip.ZipFile(result.apkFile).use { zip ->
            zip.getInputStream(zip.getEntry("assets/appfilter.xml")).bufferedReader().readText()
        }
        assertTrue(filter.contains("""component="ComponentInfo{com.phone/com.phone.Dial}" drawable="app_0""""))
        assertTrue(filter.contains("""component="ComponentInfo{com.phone/com.phone.Contacts}" drawable="app_0""""))
        assertTrue(filter.contains("""<calendar component="ComponentInfo{org.my.calendar/org.my.calendar.Main}" prefix="ic_calendar_""""))
        assertTrue("A frozen date must not ship", filter.contains("""component="ComponentInfo{org.my.calendar/org.my.calendar.Main}" drawable="ic_calendar_31""""))
        // Names with special characters must still give valid XML
        val catalogue = java.util.zip.ZipFile(result.apkFile).use { zip ->
            zip.getInputStream(zip.getEntry("assets/drawable.xml")).readBytes()
        }
        javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(catalogue.inputStream())
        tempDir.deleteRecursively()
    }
}
