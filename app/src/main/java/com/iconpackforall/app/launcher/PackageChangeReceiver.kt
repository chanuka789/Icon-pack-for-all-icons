package com.iconpackforall.app.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.iconpackforall.app.IconPackApplication
import kotlinx.coroutines.launch

/**
 * Refreshes the app list, cached icons and widgets when an app is installed, updated or removed while
 * this app is running. Registered at runtime by [IconPackApplication]; on a cold start the list is
 * reloaded anyway.
 */
class PackageChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pkg = intent.data?.schemeSpecificPart ?: return
        // An update sends REMOVED + ADDED + REPLACED: act once, on the last one
        val replacing = intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)
        if (replacing && intent.action != Intent.ACTION_PACKAGE_REPLACED) return
        val app = context.applicationContext as? IconPackApplication ?: return
        app.appScope.launch { app.repository.onPackageChanged(pkg) }
    }
}
