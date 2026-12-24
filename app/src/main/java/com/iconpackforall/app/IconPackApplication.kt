package com.iconpackforall.app

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import androidx.core.content.ContextCompat
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.launcher.PackageChangeReceiver
import com.iconpackforall.app.launcher.widget.AppIconWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class IconPackApplication : Application() {

    /** For work that must finish even if the screen that started it goes away. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var repository: IconPackRepository
        private set

    private var nightMode = Configuration.UI_MODE_NIGHT_UNDEFINED

    override fun onCreate() {
        super.onCreate()
        repository = IconPackRepository(this)
        nightMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK

        // Since Android 8 these broadcasts only reach receivers registered at runtime, not manifest ones
        ContextCompat.registerReceiver(
            this,
            PackageChangeReceiver(),
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val newNightMode = newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (newNightMode != nightMode) {
            nightMode = newNightMode
            AppIconWidgetProvider.requestSyncAllWidgets(this)
        }
    }
}
