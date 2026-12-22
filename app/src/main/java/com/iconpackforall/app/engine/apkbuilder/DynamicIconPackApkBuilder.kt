package com.iconpackforall.app.engine.apkbuilder

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.core.content.FileProvider
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.engine.ColorHarmony
import com.iconpackforall.app.engine.DynamicPaletteTokens
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconShape
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate

data class ExportedAppIconInput(
    val packageName: String,
    val activityName: String,
    val label: String,
    val bitmap: Bitmap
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
    private const val ICON_SIZE_PX = 192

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

        onProgress(0.02f, "Rendering ${apps.size} installed app icons…")
        for (app in apps) {
            val bmp = repository.renderInstalledAppIcon(
                app = app,
                config = config,
                override = overrides[app.packageName],
                isSystemDark = isSystemDark,
                sizePx = ICON_SIZE_PX
            )
            if (bmp != null) {
                appInputs.add(
                    ExportedAppIconInput(
                        packageName = app.packageName,
                        activityName = app.activityName,
                        label = app.label,
                        bitmap = bmp
                    )
                )
            }
            step++
            if (step % 4 == 0 || step == apps.size) {
                onProgress((step.toFloat() / totalSteps).coerceAtMost(0.75f), "Rendered $step / ${apps.size} icons…")
            }
        }

        val dynamicTokens = repository.resolveDynamicPaletteTokens(isSystemDark)
        onProgress(0.80f, "Rendering dynamic calendar & Theme Park masks…")

        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outApk = File(outDir, "CustomIconPack_ThemePark.apk")
        val signerDir = File(context.filesDir, "exported_pack_signer")
        val credentials = MiniX509Generator.getOrCreateCredentials(signerDir)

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

        fun addDrawablePng(resName: String, bitmap: Bitmap) {
            val zipPath = "res/drawable-nodpi/$resName.png"
            drawableResEntries.add(ArscWriter.ResourceEntry(resName, zipPath))
            apkEntries.add(ApkV2Signer.ApkEntry(zipPath, bitmapToPngBytes(bitmap), storeUncompressed = true))
        }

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
                calendarDate = LocalDate.of(2026, 12, day)
            )
            addDrawablePng("ic_calendar_$day", calBmp)
        }

        // 3. Every single installed app's freshly rendered custom icon!
        val appMappings = ArrayList<Pair<String, String>>(renderedApps.size)
        renderedApps.forEachIndexed { idx, item ->
            val resName = "app_$idx"
            addDrawablePng(resName, item.bitmap)
            val componentStr = "ComponentInfo{${item.packageName}/${item.activityName}}"
            appMappings.add(componentStr to resName)
        }

        onProgress(0.88f, "Compiling Theme Park appfilter.xml & resources.arsc…")

        // 4. Generate plain-text assets/appfilter.xml & assets/drawable.xml (Samsung Theme Park)
        val appFilterText = buildAppFilterXmlText(appMappings)
        val drawableCatalogText = buildDrawableCatalogXmlText(appMappings.map { it.second })

        // 5. Generate binary res/xml/appfilter.xml & res/xml/drawable.xml (Nova / Lawnchair / Niagara / Smart)
        val appFilterBinary = buildAppFilterBinaryXml(appMappings)
        val drawableCatalogBinary = buildDrawableCatalogBinaryXml(appMappings.map { it.second })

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

        onProgress(0.95f, "Signing APK (Scheme v2) for Android 15…")
        ApkV2Signer.buildAndSignApk(finalEntries, credentials, outputApk)
        onProgress(1.0f, "Pack APK ready to install!")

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

    private fun buildAppFilterXmlText(mappings: List<Pair<String, String>>): String {
        val sb = StringBuilder(mappings.size * 90 + 512)
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
        sb.append("    <iconback img1=\"iconback\" />\n")
        sb.append("    <iconmask img1=\"iconmask\" />\n")
        sb.append("    <iconupon img1=\"iconupon\" />\n")
        sb.append("    <scale factor=\"0.76\" />\n")
        sb.append("    <calendar component=\"ComponentInfo{com.samsung.android.calendar/com.samsung.android.app.calendar.activity.MainActivity}\" prefix=\"ic_calendar_\" />\n")
        sb.append("    <calendar component=\"ComponentInfo{com.google.android.calendar/com.android.calendar.AllInOneActivity}\" prefix=\"ic_calendar_\" />\n")
        for ((comp, resName) in mappings) {
            val safeComp = escapeXmlAttr(comp)
            sb.append("    <item component=\"").append(safeComp).append("\" drawable=\"").append(resName).append("\" />\n")
        }
        sb.append("</resources>\n")
        return sb.toString()
    }

    private fun buildAppFilterBinaryXml(mappings: List<Pair<String, String>>): ByteArray {
        val children = ArrayList<BinaryXmlWriter.XmlNode>(mappings.size + 6).apply {
            add(BinaryXmlWriter.XmlNode("iconback", listOf(BinaryXmlWriter.XmlAttr(name = "img1", stringValue = "iconback"))))
            add(BinaryXmlWriter.XmlNode("iconmask", listOf(BinaryXmlWriter.XmlAttr(name = "img1", stringValue = "iconmask"))))
            add(BinaryXmlWriter.XmlNode("iconupon", listOf(BinaryXmlWriter.XmlAttr(name = "img1", stringValue = "iconupon"))))
            add(BinaryXmlWriter.XmlNode("scale", listOf(BinaryXmlWriter.XmlAttr(name = "factor", stringValue = "0.76"))))
            add(
                BinaryXmlWriter.XmlNode(
                    "calendar",
                    listOf(
                        BinaryXmlWriter.XmlAttr(name = "component", stringValue = "ComponentInfo{com.samsung.android.calendar/com.samsung.android.app.calendar.activity.MainActivity}"),
                        BinaryXmlWriter.XmlAttr(name = "prefix", stringValue = "ic_calendar_")
                    )
                )
            )
            add(
                BinaryXmlWriter.XmlNode(
                    "calendar",
                    listOf(
                        BinaryXmlWriter.XmlAttr(name = "component", stringValue = "ComponentInfo{com.google.android.calendar/com.android.calendar.AllInOneActivity}"),
                        BinaryXmlWriter.XmlAttr(name = "prefix", stringValue = "ic_calendar_")
                    )
                )
            )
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

    private fun buildDrawableCatalogXmlText(drawables: List<String>): String {
        val sb = StringBuilder(drawables.size * 40 + 128)
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
        sb.append("    <category title=\"My Custom Pack\" />\n")
        for (d in drawables) {
            sb.append("    <item drawable=\"").append(d).append("\" />\n")
        }
        sb.append("</resources>\n")
        return sb.toString()
    }

    private fun buildDrawableCatalogBinaryXml(drawables: List<String>): ByteArray {
        val children = ArrayList<BinaryXmlWriter.XmlNode>(drawables.size + 1).apply {
            add(BinaryXmlWriter.XmlNode("category", listOf(BinaryXmlWriter.XmlAttr(name = "title", stringValue = "My Custom Pack"))))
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

    private fun bitmapToPngBytes(bitmap: Bitmap): ByteArray {
        return ByteArrayOutputStream().use { baos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
            baos.toByteArray()
        }
    }

    private fun escapeXmlAttr(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("\"", "&quot;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
    }
}
