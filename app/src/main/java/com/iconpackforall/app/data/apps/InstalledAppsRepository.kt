package com.iconpackforall.app.data.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.LruCache
import com.iconpackforall.app.engine.BuiltinSymbols
import com.iconpackforall.app.engine.ExtractedIconSource
import com.iconpackforall.app.engine.IconExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val activityName: String,
    val label: String,
    val isSystemApp: Boolean,
    /** Further launcher entries of the same app (e.g. Phone + Contacts), themed with the same icon in packs. */
    val otherActivities: List<String> = emptyList()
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

    // Bounded: a phone with 300 apps would otherwise pin hundreds of MB of bitmaps
    private val sourceCache = object : LruCache<String, ExtractedIconSource>(64 * 1024) {
        override fun sizeOf(key: String, value: ExtractedIconSource): Int = value.approxSizeKb
    }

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
                sourceCache.evictAll()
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

            val byPackage = resolved
                .filter { it.activityInfo?.packageName != null }
                .groupBy { it.activityInfo.packageName }
            val list = byPackage.map { (pkg, entries) ->
                val info = entries.first()
                val act = info.activityInfo
                val label = runCatching { info.loadLabel(pm).toString() }
                    .getOrDefault(pkg.substringAfterLast('.'))
                val isSystem = (act.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                InstalledAppInfo(
                    packageName = pkg,
                    activityName = act.name,
                    label = label,
                    isSystemApp = isSystem,
                    otherActivities = entries.drop(1).map { it.activityInfo.name }.distinct()
                )
            }.sortedWith(compareBy(java.text.Collator.getInstance()) { it.label })

            _apps.value = list
        } finally {
            _isLoading.value = false
        }
    }

    suspend fun getExtractedSource(app: InstalledAppInfo): ExtractedIconSource? =
        getExtractedSource(app.packageName, app.label)

    suspend fun getExtractedSource(packageName: String, fallbackLabel: String = packageName): ExtractedIconSource? {
        sourceCache.get(packageName)?.let { return it }
        return withContext(Dispatchers.Default) {
            sourceCache.get(packageName) ?: extract(packageName, fallbackLabel, IconExtractor.PREVIEW_SIZE)
                ?.also { sourceCache.put(packageName, it) }
        }
    }

    /** Full-detail source for exports. Not cached: each one is used once and is several times larger. */
    suspend fun getExportSource(packageName: String, fallbackLabel: String): ExtractedIconSource? =
        withContext(Dispatchers.Default) { extract(packageName, fallbackLabel, IconExtractor.EXPORT_SIZE) }

    private fun extract(packageName: String, fallbackLabel: String, sizePx: Int): ExtractedIconSource? {
        val pm = context.packageManager
        val drawable = runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
            // Damaged or half-installed apps: show Android's generic icon rather than an empty slot
            ?: runCatching { pm.getApplicationInfo(packageName, 0); pm.defaultActivityIcon }.getOrNull()
            ?: return null
        val resolvedLabel = runCatching {
            val appInfo = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(appInfo).toString()
        }.getOrDefault(fallbackLabel)

        return IconExtractor.extract(packageName, resolvedLabel, drawable, sizePx)
    }

    fun invalidatePackage(packageName: String) {
        sourceCache.remove(packageName)
    }
}
