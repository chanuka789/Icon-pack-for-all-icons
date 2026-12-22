package com.iconpackforall.app.launcher

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.Toast
import com.iconpackforall.app.MainActivity

/**
 * Transparent no-history trampoline activity triggered by Pinned Shortcuts and 1x1 Home Screen Widgets.
 * Immediately launches the real target app without staying in Recents.
 */
class LaunchTrampolineActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val targetPackage = intent?.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty()
        val targetActivity = intent?.getStringExtra(EXTRA_TARGET_ACTIVITY).orEmpty()
        val isDynamicCalendar = intent?.getBooleanExtra(EXTRA_IS_DYNAMIC_CALENDAR, false) == true

        val launched = when {
            targetPackage.isNotBlank() && !targetPackage.startsWith("utility.") -> {
                LauncherDetector.launchTargetApp(this, targetPackage, targetActivity)
            }

            isDynamicCalendar || targetPackage == "utility.dynamic_calendar" -> {
                runCatching {
                    val calIntent = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_APP_CALENDAR)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(calIntent)
                    true
                }.getOrElse {
                    runCatching {
                        val fallback = Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(fallback)
                        true
                    }.getOrDefault(false)
                }
            }

            else -> {
                // Open main studio for custom folder/decorative shortcuts
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            }
        }

        if (!launched) {
            Toast.makeText(
                this,
                "Could not launch ${intent?.getStringExtra(EXTRA_TARGET_LABEL) ?: "app"}",
                Toast.LENGTH_SHORT
            ).show()
        }
        finish()
    }

    companion object {
        const val ACTION_LAUNCH_TARGET = "com.iconpackforall.app.ACTION_LAUNCH_TARGET"
        const val EXTRA_TARGET_PACKAGE = "extra_target_package"
        const val EXTRA_TARGET_ACTIVITY = "extra_target_activity"
        const val EXTRA_TARGET_LABEL = "extra_target_label"
        const val EXTRA_IS_DYNAMIC_CALENDAR = "extra_is_dynamic_calendar"
    }
}
