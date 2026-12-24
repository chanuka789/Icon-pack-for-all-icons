package com.iconpackforall.app.engine.apkbuilder

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.engine.ColorHarmony
import com.iconpackforall.app.engine.DynamicPaletteTokens
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconShape
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate

/** One app in the pack. Holds the encoded PNG rather than the bitmap, which is about 20x smaller. */
class ExportedAppIconInput(
    val packageName: String,
    val activityNames: List<String>,
    val label: String,
    val pngBytes: ByteArray,
    val isCalendar: Boolean = false
) {
    constructor(packageName: String, activityName: String, label: String, bitmap: Bitmap) :
        this(packageName, listOf(activityName), label, bitmap.toPngBytes())
}

private fun Bitmap.toPngBytes(): ByteArray = ByteArrayOutputStream().use { out ->
    compress(Bitmap.CompressFormat.PNG, 100, out)
    out.toByteArray()
}

/** What Android currently has installed for the exported pack. */
data class InstalledPack(
    val label: String,
    /** False when it was signed by another copy of this app: Android will refuse to update it in place. */
    val canUpdate: Boolean
)

data class ExportedPackResult(
    val apkFile: File,
    val packName: String,
    val iconCount: Int,
    val packageName: String = EXPORTED_PACKAGE_NAME
) {
    companion object {
        const val EXPORTED_PACKAGE_NAME = "com.iconpackforall.exported"
    }
}

/**
 * Compiles, packages, and v2-signs a standalone installable Android Icon Pack APK
 * (`com.iconpackforall.exported`) right on the user's phone containing EVERY installed app
 * rendered in the user's chosen style — so Samsung Good Lock Theme Park, Nova, Lawnchair,
 * Niagara, and Smart Launcher apply 100% of the custom icons created in this app!
 */
object DynamicIconPackApkBuilder {

    const val EXPORTED_PACKAGE_NAME = ExportedPackResult.EXPORTED_PACKAGE_NAME
    private const val ICON_SIZE_PX = 256

    private val KNOWN_CALENDARS = listOf(
        "ComponentInfo{com.samsung.android.calendar/com.samsung.android.app.calendar.activity.MainActivity}",
        "ComponentInfo{com.google.android.calendar/com.android.calendar.AllInOneActivity}"
    )

    /**
     * Renders all installed apps + 31 dynamic calendar icons + shape-matched masking plates
     * in the active [config] and compiles a signed installable `.apk` for Theme Park & launchers.
     */
    suspend fun buildFromRepository(
        context: Context,
        repository: IconPackRepository,
        packName: String,
        config: IconThemeConfig,
        overrides: Map<String, PerAppOverride>,
        isSystemDark: Boolean,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): ExportedPackResult = withContext(Dispatchers.Default) {
        val apps = repository.installedApps.value.ifEmpty {
            repository.refreshInstalledApps()
            repository.installedApps.value
        }

        val totalSteps = (apps.size + 35).coerceAtLeast(1)
        var step = 0
        val appInputs = ArrayList<ExportedAppIconInput>(apps.size)

        onProgress(0.02f, "Drawing ${apps.size} icons")
        for (app in apps) {
            ensureActive()
            val override = overrides[app.packageName]
            val isCalendar = override?.customSymbolId == null &&
                (override?.useDynamicCalendar == true || IconRenderer.isLikelyCalendarPackage(app.packageName))
            val bmp = repository.renderInstalledAppIcon(
                app = app,
                config = config,
                override = override,
                isSystemDark = isSystemDark,
                sizePx = ICON_SIZE_PX
            )
            if (bmp != null) {
                appInputs.add(
                    ExportedAppIconInput(
                        packageName = app.packageName,
                        activityNames = listOf(app.activityName) + app.otherActivities,
                        label = app.label,
                        pngBytes = bmp.toPngBytes(),
                        isCalendar = isCalendar
                    )
                )
            }
            step++
            if (step % 4 == 0 || step == apps.size) {
                onProgress((step.toFloat() / totalSteps).coerceAtMost(0.75f), "Drew $step of ${apps.size} icons")
            }
        }

        val dynamicTokens = repository.resolveDynamicPaletteTokens(isSystemDark)
        onProgress(0.80f, "Drawing calendar days and the mask")

        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outApk = File(outDir, "CustomIconPack_ThemePark.apk")
        val credentials = MiniX509Generator.getOrCreateCredentials(signerDir(context))

        buildApkFromRenderedIcons(
            packName = packName.ifBlank { "My Custom Icon Pack" },
            config = config,
            dynamicTokens = dynamicTokens,
            isSystemDark = isSystemDark,
            renderedApps = appInputs,
            credentials = credentials,
            outputApk = outApk,
            onProgress = onProgress
        )
    }

    /**
     * Pure deterministic APK builder entry point (also directly callable from JVM/Robolectric tests!).
     */
    fun buildApkFromRenderedIcons(
        packName: String,
        config: IconThemeConfig,
        dynamicTokens: DynamicPaletteTokens,
        isSystemDark: Boolean,
        renderedApps: List<ExportedAppIconInput>,
        credentials: SigningCredentials,
        outputApk: File,
        versionCode: Int = ((System.currentTimeMillis() / 1000L) - 1700000000L).toInt().coerceAtLeast(1),
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): ExportedPackResult {
        val cleanPackName = packName.trim().ifBlank { "My Custom Icon Pack" }
        val apkEntries = ArrayList<ApkV2Signer.ApkEntry>()
        val drawableResEntries = ArrayList<ArscWriter.ResourceEntry>()

        fun addDrawableBytes(resName: String, png: ByteArray) {
            val zipPath = "res/drawable-nodpi/$resName.png"
            drawableResEntries.add(ArscWriter.ResourceEntry(resName, zipPath))
            apkEntries.add(ApkV2Signer.ApkEntry(zipPath, png, storeUncompressed = true))
        }

        fun addDrawablePng(resName: String, bitmap: Bitmap) = addDrawableBytes(resName, bitmap.toPngBytes())

        // 1. Core Theme Park / Launcher assets (Entry 0 = ic_pack_launcher -> 0x7f010000)
        val launcherIcon = IconRenderer.renderBuiltinUtilityIcon(
            symbolId = "sparkles",
            label = cleanPackName,
            config = config,
            dynamicTokens = dynamicTokens,
            isSystemDark = isSystemDark,
            sizePx = ICON_SIZE_PX
        )
        addDrawablePng("ic_pack_launcher", launcherIcon)

        // Dynamic masking plates matching the user's exact chosen Shape & Theme!
        val iconBack = renderMaskBackBitmap(config, dynamicTokens, isSystemDark, ICON_SIZE_PX)
        val iconMask = renderThemeParkIconMask(config.shape, ICON_SIZE_PX)
        val iconUpon = renderMaskUponBitmap(config.shape, ICON_SIZE_PX)
        addDrawablePng("iconback", iconBack)
        addDrawablePng("iconmask", iconMask)
        addDrawablePng("iconupon", iconUpon)

        // 2. Dynamic Calendar icons (ic_calendar_1 .. ic_calendar_31) in the user's exact theme!
        for (day in 1..31) {
            val calBmp = IconRenderer.renderBuiltinUtilityIcon(
                symbolId = "calendar",
                label = "Calendar",
                config = config,
                dynamicTokens = dynamicTokens,
                isSystemDark = isSystemDark,
                sizePx = ICON_SIZE_PX,
                isDynamicCalendar = true,
                calendarDate = LocalDate.of(2024, 1, day),
                showWeekday = false
            )
            addDrawablePng("ic_calendar_$day", calBmp)
        }

        // 3. Every single installed app's freshly rendered custom icon!
        val appMappings = ArrayList<Pair<String, String>>(renderedApps.size)
        val calendarComponents = LinkedHashSet(KNOWN_CALENDARS)
        renderedApps.forEachIndexed { idx, item ->
            // A calendar drawn with today's date would be wrong tomorrow: launchers that support it switch
            // the picture daily, all others get the conventional "31"
            val resName = if (item.isCalendar) "ic_calendar_31" else "app_$idx"
            if (!item.isCalendar) addDrawableBytes(resName, item.pngBytes)
            for (activity in item.activityNames) {
                val component = "ComponentInfo{${item.packageName}/$activity}"
                appMappings.add(component to resName)
                if (item.isCalendar) calendarComponents.add(component)
            }
        }
        val catalogue = appMappings.map { it.second }.distinct()

        onProgress(0.88f, "Putting the pack together")

        // 4. Generate plain-text assets/appfilter.xml & assets/drawable.xml (Samsung Theme Park)
        val appFilterText = buildAppFilterXmlText(appMappings, calendarComponents)
        val drawableCatalogText = buildDrawableCatalogXmlText(catalogue, cleanPackName)

        // 5. Generate binary res/xml/appfilter.xml & res/xml/drawable.xml (Nova / Lawnchair / Niagara / Smart)
        val appFilterBinary = buildAppFilterBinaryXml(appMappings, calendarComponents)
        val drawableCatalogBinary = buildDrawableCatalogBinaryXml(catalogue, cleanPackName)

        val xmlResEntries = listOf(
            ArscWriter.ResourceEntry("appfilter", "res/xml/appfilter.xml"),
            ArscWriter.ResourceEntry("drawable", "res/xml/drawable.xml")
        )
        val stringResEntries = listOf(
            ArscWriter.ResourceEntry("app_name", cleanPackName),
            ArscWriter.ResourceEntry("theme_title", cleanPackName),
            ArscWriter.ResourceEntry("theme_author", "Icon Pack For All Icons")
        )

        val arscBytes = ArscWriter.build(
            packageName = EXPORTED_PACKAGE_NAME,
            drawables = drawableResEntries,
            xmls = xmlResEntries,
            strings = stringResEntries
        )

        val manifestBytes = buildExportedManifestBinaryXml(
            versionCode = versionCode,
            versionName = "1.0.$versionCode"
        )

        // Assemble final ordered APK entries
        val finalEntries = ArrayList<ApkV2Signer.ApkEntry>(apkEntries.size + 6).apply {
            add(ApkV2Signer.ApkEntry("AndroidManifest.xml", manifestBytes, storeUncompressed = false))
            // resources.arsc MUST be STORED uncompressed & 4-byte aligned on Android 11–15!
            add(ApkV2Signer.ApkEntry("resources.arsc", arscBytes, storeUncompressed = true))
            add(ApkV2Signer.ApkEntry("assets/appfilter.xml", appFilterText.toByteArray(Charsets.UTF_8), storeUncompressed = false))
            add(ApkV2Signer.ApkEntry("assets/drawable.xml", drawableCatalogText.toByteArray(Charsets.UTF_8), storeUncompressed = false))
            add(ApkV2Signer.ApkEntry("res/xml/appfilter.xml", appFilterBinary, storeUncompressed = false))
            add(ApkV2Signer.ApkEntry("res/xml/drawable.xml", drawableCatalogBinary, storeUncompressed = false))
            addAll(apkEntries)
        }

        onProgress(0.95f, "Signing the pack")
        ApkV2Signer.buildAndSignApk(finalEntries, credentials, outputApk)
        onProgress(1.0f, "Ready to install")

        return ExportedPackResult(
            apkFile = outputApk,
            packName = cleanPackName,
            iconCount = renderedApps.size
        )
    }

    /**
     * Opens Android's package installer so the user can install/update the newly compiled custom icon pack APK.
     */
    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            true
        }.getOrDefault(false)
    }

    /** Looks up the pack Android has installed, and whether a new build can update it. */
    fun findInstalledPack(context: Context): InstalledPack? {
        val pm = context.packageManager
        val signatures: List<ByteArray>
        val label: String
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(EXPORTED_PACKAGE_NAME, PackageManager.GET_SIGNING_CERTIFICATES)
                signatures = info.signingInfo?.apkContentsSigners.orEmpty().map { it.toByteArray() }
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(EXPORTED_PACKAGE_NAME, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                signatures = info.signatures.orEmpty().map { it.toByteArray() }
            }
            label = pm.getApplicationLabel(pm.getApplicationInfo(EXPORTED_PACKAGE_NAME, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }
        val mine = MiniX509Generator.existingCertificate(signerDir(context))
        return InstalledPack(label, canUpdate = mine != null && signatures.any { it.contentEquals(mine) })
    }

    private fun signerDir(context: Context) = File(context.filesDir, "exported_pack_signer")

    /** Asks Android to uninstall the pack. The person confirms in the system dialog. */
    fun requestUninstallPack(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_DELETE, Uri.parse("package:$EXPORTED_PACKAGE_NAME"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    }.getOrDefault(false)

    private fun buildExportedManifestBinaryXml(versionCode: Int, versionName: String): ByteArray {
        val launcherDrawableId = ArscWriter.resId(ArscWriter.DRAWABLE_TYPE_ID, 0) // @drawable/ic_pack_launcher
        val appNameStringId = ArscWriter.resId(ArscWriter.STRING_TYPE_ID, 0)      // @string/app_name

        fun themeFilter(actionName: String): BinaryXmlWriter.XmlNode {
            return BinaryXmlWriter.XmlNode(
                name = "intent-filter",
                children = listOf(
                    BinaryXmlWriter.XmlNode(
                        name = "action",
                        attrs = listOf(
                            BinaryXmlWriter.XmlAttr(
                                namespace = BinaryXmlWriter.ANDROID_NS,
                                name = "name",
                                resourceId = BinaryXmlWriter.ATTR_NAME,
                                valueType = BinaryXmlWriter.TYPE_STRING,
                                stringValue = actionName
                            )
                        )
                    ),
                    BinaryXmlWriter.XmlNode(
                        name = "category",
                        attrs = listOf(
                            BinaryXmlWriter.XmlAttr(
                                namespace = BinaryXmlWriter.ANDROID_NS,
                                name = "name",
                                resourceId = BinaryXmlWriter.ATTR_NAME,
                                valueType = BinaryXmlWriter.TYPE_STRING,
                                stringValue = "android.intent.category.DEFAULT"
                            )
                        )
                    )
                )
            )
        }

        val manifestNode = BinaryXmlWriter.XmlNode(
            name = "manifest",
            attrs = listOf(
                BinaryXmlWriter.XmlAttr(name = "package", stringValue = EXPORTED_PACKAGE_NAME),
                BinaryXmlWriter.XmlAttr(
                    namespace = BinaryXmlWriter.ANDROID_NS,
                    name = "versionCode",
                    resourceId = BinaryXmlWriter.ATTR_VERSION_CODE,
                    valueType = BinaryXmlWriter.TYPE_INT_DEC,
                    intData = versionCode
                ),
                BinaryXmlWriter.XmlAttr(
                    namespace = BinaryXmlWriter.ANDROID_NS,
                    name = "versionName",
                    resourceId = BinaryXmlWriter.ATTR_VERSION_NAME,
                    valueType = BinaryXmlWriter.TYPE_STRING,
                    stringValue = versionName
                ),
                BinaryXmlWriter.XmlAttr(
                    namespace = BinaryXmlWriter.ANDROID_NS,
                    name = "compileSdkVersion",
                    resourceId = BinaryXmlWriter.ATTR_COMPILE_SDK,
                    valueType = BinaryXmlWriter.TYPE_INT_DEC,
                    intData = 35
                )
            ),
            children = listOf(
                BinaryXmlWriter.XmlNode(
                    name = "uses-sdk",
                    attrs = listOf(
                        BinaryXmlWriter.XmlAttr(
                            namespace = BinaryXmlWriter.ANDROID_NS,
                            name = "minSdkVersion",
                            resourceId = BinaryXmlWriter.ATTR_MIN_SDK,
                            valueType = BinaryXmlWriter.TYPE_INT_DEC,
                            intData = 26
                        ),
                        BinaryXmlWriter.XmlAttr(
                            namespace = BinaryXmlWriter.ANDROID_NS,
                            name = "targetSdkVersion",
                            resourceId = BinaryXmlWriter.ATTR_TARGET_SDK,
                            valueType = BinaryXmlWriter.TYPE_INT_DEC,
                            intData = 35
                        )
                    )
                ),
                BinaryXmlWriter.XmlNode(
                    name = "application",
                    attrs = listOf(
                        BinaryXmlWriter.XmlAttr(
                            namespace = BinaryXmlWriter.ANDROID_NS,
                            name = "label",
                            resourceId = BinaryXmlWriter.ATTR_LABEL,
                            valueType = BinaryXmlWriter.TYPE_REFERENCE,
                            intData = appNameStringId
                        ),
                        BinaryXmlWriter.XmlAttr(
                            namespace = BinaryXmlWriter.ANDROID_NS,
                            name = "icon",
                            resourceId = BinaryXmlWriter.ATTR_ICON,
                            valueType = BinaryXmlWriter.TYPE_REFERENCE,
                            intData = launcherDrawableId
                        ),
                        BinaryXmlWriter.XmlAttr(
                            namespace = BinaryXmlWriter.ANDROID_NS,
                            name = "hasCode",
                            resourceId = BinaryXmlWriter.ATTR_HAS_CODE,
                            valueType = BinaryXmlWriter.TYPE_INT_BOOLEAN,
                            intData = 0 // false: pure resource icon pack APK, zero DEX needed!
                        )
                    ),
                    children = listOf(
                        BinaryXmlWriter.XmlNode(
                            name = "activity",
                            attrs = listOf(
                                BinaryXmlWriter.XmlAttr(
                                    namespace = BinaryXmlWriter.ANDROID_NS,
                                    name = "name",
                                    resourceId = BinaryXmlWriter.ATTR_NAME,
                                    valueType = BinaryXmlWriter.TYPE_STRING,
                                    stringValue = "$EXPORTED_PACKAGE_NAME.ThemeHost"
                                ),
                                BinaryXmlWriter.XmlAttr(
                                    namespace = BinaryXmlWriter.ANDROID_NS,
                                    name = "exported",
                                    resourceId = BinaryXmlWriter.ATTR_EXPORTED,
                                    valueType = BinaryXmlWriter.TYPE_INT_BOOLEAN,
                                    intData = -1 // true
                                )
                            ),
                            children = listOf(
                                themeFilter("org.adw.launcher.THEMES"),
                                themeFilter("com.novalauncher.THEME"),
                                themeFilter("com.teslacoilsw.launcher.THEME"),
                                themeFilter("com.anddoes.launcher.THEME"),
                                themeFilter("com.gau.go.launcherex.theme"),
                                themeFilter("org.adw.launcher.icons.ACTION_PICK_ICON")
                            )
                        )
                    )
                )
            )
        )

        return BinaryXmlWriter.encode(manifestNode, includeAndroidNamespace = true)
    }

    private fun buildAppFilterXmlText(mappings: List<Pair<String, String>>, calendars: Set<String>): String {
        val sb = StringBuilder(mappings.size * 90 + 512)
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
        sb.append("    <iconback img1=\"iconback\" />\n")
        sb.append("    <iconmask img1=\"iconmask\" />\n")
        sb.append("    <iconupon img1=\"iconupon\" />\n")
        sb.append("    <scale factor=\"0.76\" />\n")
        for (calendar in calendars) {
            sb.append("    <calendar component=\"").append(escapeXmlAttr(calendar)).append("\" prefix=\"ic_calendar_\" />\n")
        }
        for ((comp, resName) in mappings) {
            val safeComp = escapeXmlAttr(comp)
            sb.append("    <item component=\"").append(safeComp).append("\" drawable=\"").append(resName).append("\" />\n")
        }
        sb.append("</resources>\n")
        return sb.toString()
    }

    private fun buildAppFilterBinaryXml(mappings: List<Pair<String, String>>, calendars: Set<String>): ByteArray {
        val children = ArrayList<BinaryXmlWriter.XmlNode>(mappings.size + 6).apply {
            add(BinaryXmlWriter.XmlNode("iconback", listOf(BinaryXmlWriter.XmlAttr(name = "img1", stringValue = "iconback"))))
            add(BinaryXmlWriter.XmlNode("iconmask", listOf(BinaryXmlWriter.XmlAttr(name = "img1", stringValue = "iconmask"))))
            add(BinaryXmlWriter.XmlNode("iconupon", listOf(BinaryXmlWriter.XmlAttr(name = "img1", stringValue = "iconupon"))))
            add(BinaryXmlWriter.XmlNode("scale", listOf(BinaryXmlWriter.XmlAttr(name = "factor", stringValue = "0.76"))))
            for (calendar in calendars) {
                add(
                    BinaryXmlWriter.XmlNode(
                        "calendar",
                        listOf(
                            BinaryXmlWriter.XmlAttr(name = "component", stringValue = calendar),
                            BinaryXmlWriter.XmlAttr(name = "prefix", stringValue = "ic_calendar_")
                        )
                    )
                )
            }
            for ((comp, resName) in mappings) {
                add(
                    BinaryXmlWriter.XmlNode(
                        "item",
                        listOf(
                            BinaryXmlWriter.XmlAttr(name = "component", stringValue = comp),
                            BinaryXmlWriter.XmlAttr(name = "drawable", stringValue = resName)
                        )
                    )
                )
            }
        }
        return BinaryXmlWriter.encode(BinaryXmlWriter.XmlNode("resources", children = children), includeAndroidNamespace = false)
    }

    private fun buildDrawableCatalogXmlText(drawables: List<String>, title: String): String {
        val sb = StringBuilder(drawables.size * 40 + 128)
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
        sb.append("    <category title=\"").append(escapeXmlAttr(title)).append("\" />\n")
        for (d in drawables) {
            sb.append("    <item drawable=\"").append(d).append("\" />\n")
        }
        sb.append("</resources>\n")
        return sb.toString()
    }

    private fun buildDrawableCatalogBinaryXml(drawables: List<String>, title: String): ByteArray {
        val children = ArrayList<BinaryXmlWriter.XmlNode>(drawables.size + 1).apply {
            add(BinaryXmlWriter.XmlNode("category", listOf(BinaryXmlWriter.XmlAttr(name = "title", stringValue = title))))
            for (d in drawables) {
                add(BinaryXmlWriter.XmlNode("item", listOf(BinaryXmlWriter.XmlAttr(name = "drawable", stringValue = d))))
            }
        }
        return BinaryXmlWriter.encode(BinaryXmlWriter.XmlNode("resources", children = children), includeAndroidNamespace = false)
    }

    /**
     * Generates a shape-matched Theme Park / Nova `iconmask.png`:
     * Transparent inside [shape], opaque black (`#FF000000`) outside to erase square corners.
     */
    private fun renderThemeParkIconMask(shape: IconShape, sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF000000.toInt())
        val pad = sizePx * 0.055f
        val rect = RectF(pad, pad, sizePx - pad, sizePx - pad)
        val shapePath = IconRenderer.createShapePath(shape, rect)
        val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        canvas.drawPath(shapePath, clearPaint)
        return bmp
    }

    private fun renderMaskBackBitmap(
        config: IconThemeConfig,
        tokens: DynamicPaletteTokens,
        isDark: Boolean,
        sizePx: Int
    ): Bitmap {
        val resolved = ColorHarmony.resolveColors(
            packageName = "mask.back",
            dominantBrandColor = config.customBgColor,
            config = config,
            dynamicTokens = tokens,
            isSystemDark = isDark
        )
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val pad = sizePx * 0.045f
        val rect = RectF(pad, pad, sizePx - pad, sizePx - pad)
        val path = IconRenderer.createShapePath(config.shape, rect)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = resolved.backgroundStart }
        canvas.drawPath(path, paint)
        return bmp
    }

    private fun renderMaskUponBitmap(shape: IconShape, sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val pad = sizePx * 0.055f
        val rect = RectF(pad, pad, sizePx - pad, sizePx - pad)
        val path = IconRenderer.createShapePath(shape, rect)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sizePx * 0.02f
            color = 0x38FFFFFF
        }
        canvas.drawPath(path, rimPaint)
        return bmp
    }

    private fun escapeXmlAttr(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
    }
}
