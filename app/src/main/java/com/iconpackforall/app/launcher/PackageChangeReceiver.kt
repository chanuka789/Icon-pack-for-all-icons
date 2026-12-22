package com.iconpackforall.app.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.iconpackforall.app.IconPackApplication
import com.iconpackforall.app.launcher.widget.AppIconWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Automatically refreshes cached icon sources and widgets whenever a new app is installed,
 * updated, or uninstalled — zero manual pack updates required!
 */
class PackageChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pkg = intent.data?.schemeSpecificPart
        val app = context.applicationContext as? IconPackApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!pkg.isNullOrBlank()) {
                    app.repository.appsRepository.invalidatePackage(pkg)
                }
                app.repository.refreshInstalledApps(forceReloadIcons = false)
                AppIconWidgetProvider.requestSyncAllWidgets(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
