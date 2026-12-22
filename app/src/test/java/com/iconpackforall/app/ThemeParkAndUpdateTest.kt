package com.iconpackforall.app

import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import com.iconpackforall.app.data.update.AppUpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeParkAndUpdateTest {

    @Test
    fun versionComparisonDetectsNewerReleasesCorrectly() {
        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.0", "1.0.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("v2.0.0", "1.9.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v0.9.9", "1.0.0"))
    }

    @Test
    fun themeParkRasterAssetsDecodeViaBitmapFactoryAndMaskFollowsSpec() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val res = context.resources

        val iconBack = BitmapFactory.decodeResource(res, R.drawable.iconback)
        val iconMask = BitmapFactory.decodeResource(res, R.drawable.iconmask)
        val iconUpon = BitmapFactory.decodeResource(res, R.drawable.iconupon)
        val cal15 = BitmapFactory.decodeResource(res, R.drawable.ic_calendar_15)

        assertNotNull("Samsung Theme Park requires raster PNG for iconback", iconBack)
        assertNotNull("Samsung Theme Park requires raster PNG for iconmask", iconMask)
        assertNotNull("Samsung Theme Park requires raster PNG for iconupon", iconUpon)
        assertNotNull("Dynamic calendar PNG ic_calendar_15 must decode", cal15)

        // ADW/Nova/Theme Park iconmask spec: center MUST be transparent (alpha=0), outer corners opaque black (alpha=255)
        val centerAlpha = (iconMask.getPixel(iconMask.width / 2, iconMask.height / 2) ushr 24) and 0xFF
        val cornerAlpha = (iconMask.getPixel(0, 0) ushr 24) and 0xFF
        assertEquals("iconmask center must be transparent so real app icon shows through", 0, centerAlpha)
        assertEquals("iconmask outer corner must be opaque black to mask square corners", 255, cornerAlpha)

        // Verify assets/appfilter.xml exists (required by Samsung Theme Park)
        val assetsAppFilter = context.assets.open("appfilter.xml").bufferedReader().use { it.readText() }
        assertTrue(assetsAppFilter.contains("com.samsung.android.dialer"))
        assertTrue(assetsAppFilter.contains("<iconmask img1=\"iconmask\" />"))
    }
}
