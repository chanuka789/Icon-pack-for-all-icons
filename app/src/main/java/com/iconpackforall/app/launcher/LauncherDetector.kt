package com.iconpackforall.app.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.iconpackforall.app.engine.apkbuilder.DynamicIconPackApkBuilder

enum class LauncherApplySupport {
    DIRECT_ICON_PACK_INTENT,
    THEME_PARK_OR_SHORTCUT,
    SHORTCUT_AND_WIDGET
}

data class DetectedLauncher(
    val name: String,
    val packageName: String,
    val isDefaultHome: Boolean,
    val isInstalled: Boolean,
    val supportType: LauncherApplySupport,
    val instructions: String
)

/**
 * Detects installed Android launchers (Samsung One UI, Pixel, Nova, Lawnchair, Niagara,
 * Smart Launcher, Hyperion, Action, Apex, ADW, OnePlus/Nothing) and launches direct apply intents.
 */
object LauncherDetector {

    private data class KnownLauncherSpec(
        val name: String,
        val packageName: String,
        val supportType: LauncherApplySupport,
        val instructions: String
    )

    private val knownSpecs = listOf(
        KnownLauncherSpec(
            name = "Samsung One UI Home",
            packageName = "com.sec.android.app.launcher",
            supportType = LauncherApplySupport.THEME_PARK_OR_SHORTCUT,
            instructions = "In Theme Park: Icon, Create new, Iconpack, choose your pack, then save and apply."
        ),
        KnownLauncherSpec(
            name = "Pixel Launcher",
            packageName = "com.google.android.apps.nexuslauncher",
            supportType = LauncherApplySupport.SHORTCUT_AND_WIDGET,
            instructions = "Pixel Launcher can't load icon packs. Use icon widgets or pinned icons instead."
        ),
        KnownLauncherSpec(
            name = "Nova Launcher",
            packageName = "com.teslacoilsw.launcher",
            supportType = LauncherApplySupport.DIRECT_ICON_PACK_INTENT,
            instructions = "Or in Nova Settings: Look & feel, Icon style, Icon theme."
        ),
        KnownLauncherSpec(
            name = "Lawnchair",
            packageName = "app.lawnchair",
            supportType = LauncherApplySupport.DIRECT_ICON_PACK_INTENT,
            instructions = "In Lawnchair settings: General, Icon pack. Long-press any icon to change just that one."
        ),
        KnownLauncherSpec(
            name = "Lawnchair",
            packageName = "app.lawnchair.play",
            supportType = LauncherApplySupport.DIRECT_ICON_PACK_INTENT,
            instructions = "In Lawnchair settings: General, Icon pack. Long-press any icon to change just that one."
        ),
        KnownLauncherSpec(
            name = "Niagara Launcher",
            packageName = "bitpit.launcher",
            supportType = LauncherApplySupport.DIRECT_ICON_PACK_INTENT,
            instructions = "In Niagara settings: Look, Icon pack."
        ),
        KnownLauncherSpec(
            name = "Smart Launcher",
            packageName = "ginlemon.flowerfree",
            supportType = LauncherApplySupport.DIRECT_ICON_PACK_INTENT,
            instructions = "In Smart Launcher: Global appearance, Icon appearance, Icon pack."
        ),
        KnownLauncherSpec(
            name = "Hyperion Launcher",
            packageName = "projekt.launcher",
            supportType = LauncherApplySupport.DIRECT_ICON_PACK_INTENT,
            instructions = "In Hyperion settings: Iconography, Icon pack."
        ),
        KnownLauncherSpec(
            name = "Action Launcher",
            packageName = "com.actionlauncher.playstore",
            supportType = LauncherApplySupport.DIRECT_ICON_PACK_INTENT,
            instructions = "In Action settings: Appearance, Icon pack."
        ),
        KnownLauncherSpec(
            name = "Apex Launcher",
            packageName = "com.anddoes.launcher",
            supportType = LauncherApplySupport.DIRECT_ICON_PACK_INTENT,
            instructions = "In Apex settings: Themes."
        ),
        KnownLauncherSpec(
            name = "ADW Launcher",
            packageName = "org.adw.launcher",
            supportType = LauncherApplySupport.DIRECT_ICON_PACK_INTENT,
            instructions = "In ADW settings: Appearance, Icon packs."
        )
    )

    fun detectLaunchers(context: Context): List<DetectedLauncher> {
        val pm = context.packageManager
        val defaultHomePkg = getDefaultHomePackage(pm)
        val installedLaunchers = mutableListOf<DetectedLauncher>()
        val seenPackages = HashSet<String>()

        for (spec in knownSpecs) {
            val installed = isPackageInstalled(pm, spec.packageName)
            if (installed || spec.packageName == defaultHomePkg) {
                seenPackages.add(spec.packageName)
                installedLaunchers.add(
                    DetectedLauncher(
                        name = spec.name,
                        packageName = spec.packageName,
                        isDefaultHome = spec.packageName == defaultHomePkg,
                        isInstalled = installed,
                        supportType = spec.supportType,
                        instructions = spec.instructions
                    )
                )
            }
        }

        // Also detect any other installed HOME launcher (OnePlus, Xiaomi, Nothing, Motorola, etc.)
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homeApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(homeIntent, 0)
        }
        for (info in homeApps) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == "android" || !seenPackages.add(pkg)) continue
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
            installedLaunchers.add(
                DetectedLauncher(
                    name = label,
                    packageName = pkg,
                    isDefaultHome = pkg == defaultHomePkg,
                    isInstalled = true,
                    supportType = LauncherApplySupport.SHORTCUT_AND_WIDGET,
                    instructions = "Look for an icon pack option in its settings. Icon widgets and pinned icons work on every launcher."
                )
            )
        }

        return installedLaunchers.sortedByDescending { it.isDefaultHome }
    }

    fun isSamsungThemeParkInstalled(context: Context): Boolean {
        return isPackageInstalled(context.packageManager, "com.samsung.android.themedesigner")
    }

    /**
     * Opens Samsung Good Lock Theme Park directly on One UI devices,
     * falling back to Good Lock or the Galaxy Store listing for Theme Park.
     */
    fun openSamsungThemePark(context: Context): Boolean {
        val pm = context.packageManager
        val candidates = listOfNotNull(
            pm.getLaunchIntentForPackage("com.samsung.android.themedesigner"),
            pm.getLaunchIntentForPackage("com.samsung.android.goodlock"),
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("samsungapps://ProductDetail/com.samsung.android.themedesigner")),
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://apps.samsung.com/appquery/appDetail.as?appId=com.samsung.android.themedesigner"))
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent); true }.getOrDefault(false)) {
                return true
            }
        }
        return false
    }

    /**
     * Attempts to launch the direct icon-pack apply intent for supported launchers or Samsung Theme Park.
     */
    fun tryApplyToLauncher(context: Context, launcherPackage: String): Boolean {
        // The pack built from the person's own style, never the small sample pack bundled in this app
        val myPkg = DynamicIconPackApkBuilder.EXPORTED_PACKAGE_NAME
        val candidateIntents: List<Intent> = when (launcherPackage) {
            "com.teslacoilsw.launcher" -> listOf(
                Intent("com.teslacoilsw.launcher.APPLY_ICON_THEME").apply {
                    setPackage("com.teslacoilsw.launcher")
                    putExtra("com.teslacoilsw.launcher.extra.ICON_THEME_TYPE", "GO")
                    putExtra("com.teslacoilsw.launcher.extra.ICON_THEME_PACKAGE", myPkg)
                }
            )

            "com.anddoes.launcher" -> listOf(
                Intent("com.anddoes.launcher.SET_THEME").apply {
                    putExtra("com.anddoes.launcher.THEME_PACKAGE_NAME", myPkg)
                }
            )

            "org.adw.launcher" -> listOf(
                Intent("org.adw.launcher.SET_THEME").apply {
                    putExtra("org.adw.launcher.theme.NAME", myPkg)
                }
            )

            "ginlemon.flowerfree" -> listOf(
                Intent("ginlemon.smartlauncher.setGSLTHEME").apply {
                    putExtra("package", myPkg)
                }
            )

            "com.actionlauncher.playstore" -> listOfNotNull(
                context.packageManager.getLaunchIntentForPackage("com.actionlauncher.playstore")?.apply {
                    putExtra("apply_icon_pack", myPkg)
                }
            )

            "com.sec.android.app.launcher" -> listOfNotNull(
                context.packageManager.getLaunchIntentForPackage("com.samsung.android.themedesigner"),
                context.packageManager.getLaunchIntentForPackage("com.samsung.android.goodlock")
            )

            else -> listOfNotNull(
                Intent("com.novalauncher.THEME").apply {
                    setPackage(launcherPackage)
                    putExtra("icon_pack_package", myPkg)
                },
                context.packageManager.getLaunchIntentForPackage(launcherPackage)
            )
        }

        for (intent in candidateIntents) {
            if (intent.action == null && intent.component == null) continue
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val launched = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }
        return false
    }

    private fun getDefaultHomePackage(pm: PackageManager): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolved?.activityInfo?.packageName
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        }.getOrDefault(false)
    }

    fun launchTargetApp(context: Context, packageName: String, activityName: String = ""): Boolean {
        if (packageName.isBlank()) return false
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage(packageName)
            ?: if (activityName.isNotBlank()) {
                Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    component = ComponentName(packageName, activityName)
                }
            } else {
                null
            }
            ?: return false

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }
}
