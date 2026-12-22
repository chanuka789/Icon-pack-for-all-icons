package com.iconpackforall.app.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.iconpackforall.app.engine.BuiltinSymbols
import com.iconpackforall.app.engine.ExtractedIconSource
import com.iconpackforall.app.engine.IconExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

data class InstalledAppInfo(
    val packageName: String,
    val activityName: String,
    val label: String,
    val isSystemApp: Boolean
)

data class UtilityIconItem(
    val id: String,
    val symbolId: String,
    val label: String,
    val category: String,
    val isDynamicCalendar: Boolean = false
)

/**
 * Discovers every launchable installed app via PackageManager and lazily extracts
 * layered icon sources (monochrome, adaptive foreground, stripped legacy foreground, brand palette).
 */
class InstalledAppsRepository(private val context: Context) {

    private val _apps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val apps: StateFlow<List<InstalledAppInfo>> = _apps.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val sourceCache = ConcurrentHashMap<String, ExtractedIconSource>()

    val utilityIcons: List<UtilityIconItem> = buildList {
        add(
            UtilityIconItem(
                id = "utility.dynamic_calendar",
                symbolId = "calendar",
                label = "Live Calendar",
                category = "Dynamic",
                isDynamicCalendar = true
            )
        )
        BuiltinSymbols.all.forEach { sym ->
            add(
                UtilityIconItem(
                    id = "utility.${sym.id}",
                    symbolId = sym.id,
                    label = sym.label,
                    category = sym.category,
                    isDynamicCalendar = false
                )
            )
        }
    }

    suspend fun refreshApps(forceReloadIcons: Boolean = false) = withContext(Dispatchers.IO) {
        _isLoading.value = true
        try {
            if (forceReloadIcons) {
                sourceCache.clear()
            }
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    mainIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
            }

            val seen = HashSet<String>()
            val list = resolved.mapNotNull { info ->
                val act = info.activityInfo ?: return@mapNotNull null
                val pkg = act.packageName ?: return@mapNotNull null
                if (!seen.add(pkg)) return@mapNotNull null
                val label = runCatching { info.loadLabel(pm).toString() }
                    .getOrDefault(pkg.substringAfterLast('.'))
                val isSystem = (act.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                InstalledAppInfo(
                    packageName = pkg,
                    activityName = act.name,
                    label = label,
                    isSystemApp = isSystem
                )
            }.sortedBy { it.label.lowercase() }

            _apps.value = list
        } finally {
            _isLoading.value = false
        }
    }

    suspend fun getExtractedSource(app: InstalledAppInfo): ExtractedIconSource? =
        getExtractedSource(app.packageName, app.label)

    suspend fun getExtractedSource(packageName: String, fallbackLabel: String = packageName): ExtractedIconSource? {
        sourceCache[packageName]?.let { return it }
        return withContext(Dispatchers.Default) {
            sourceCache[packageName]?.let { return@withContext it }
            val pm = context.packageManager
            val drawable = runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
                ?: return@withContext null
            val resolvedLabel = runCatching {
                val appInfo = pm.getApplicationInfo(packageName, 0)
                pm.getApplicationLabel(appInfo).toString()
            }.getOrDefault(fallbackLabel)

            IconExtractor.extract(packageName, resolvedLabel, drawable).also {
                sourceCache[packageName] = it
            }
        }
    }

    fun invalidatePackage(packageName: String) {
        sourceCache.remove(packageName)
    }
}
