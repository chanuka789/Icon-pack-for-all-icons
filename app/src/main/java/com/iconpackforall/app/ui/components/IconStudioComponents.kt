package com.iconpackforall.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.data.apps.InstalledAppInfo
import com.iconpackforall.app.engine.ColorHarmony
import com.iconpackforall.app.engine.CuratedPalettes
import com.iconpackforall.app.engine.ForegroundExtractionMode
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.engine.PreviewWallpaper
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Interactive simulated home screen preview showing real installed apps + Live Calendar
 * rendered live in the currently selected pack style, shape, finish, and Day/Night mode.
 */
@Composable
fun LiveHomeScreenPreview(
    repository: IconPackRepository,
    apps: List<InstalledAppInfo>,
    config: IconThemeConfig,
    overrides: Map<String, PerAppOverride>,
    wallpaper: PreviewWallpaper,
    previewDarkIcons: Boolean,
    onTogglePreviewDark: () -> Unit,
    onSelectWallpaper: (PreviewWallpaper) -> Unit,
    modifier: Modifier = Modifier
) {
    val previewApps = remember(apps) { apps.take(7) }
    val dockApps = remember(apps) {
        if (apps.size >= 11) apps.subList(7, 11) else apps.take(4)
    }

    val wallpaperBrush = remember(wallpaper) {
        when (wallpaper) {
            PreviewWallpaper.LIGHT_PASTEL -> Brush.linearGradient(
                listOf(Color(0xFFE0ECFF), Color(0xFFFCE7F3), Color(0xFFFEF3C7))
            )

            PreviewWallpaper.DARK_AURORA -> Brush.linearGradient(
                listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF0F2937))
            )

            PreviewWallpaper.OCEAN_GRADIENT -> Brush.linearGradient(
                listOf(Color(0xFF0284C7), Color(0xFF2563EB), Color(0xFF4F46E5))
            )

            PreviewWallpaper.OLED_BLACK -> Brush.linearGradient(
                listOf(Color(0xFF030406), Color(0xFF0B0E14))
            )
        }
    }
    val onWallpaperText = if (wallpaper == PreviewWallpaper.LIGHT_PASTEL) Color(0xFF1E293B) else Color.White
    val todayLabel = remember { LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, MMM d")) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(wallpaperBrush)
                .padding(16.dp)
        ) {
            // Top bar: Date pill + Day/Night preview toggle + wallpaper switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = todayLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = onWallpaperText
                    )
                    Text(
                        text = "Live Home Screen Preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = onWallpaperText.copy(alpha = 0.78f)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = onWallpaperText.copy(alpha = 0.14f),
                        shape = CircleShape
                    ) {
                        IconButton(
                            onClick = onTogglePreviewDark,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (previewDarkIcons) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                contentDescription = "Toggle Day/Night Preview",
                                tint = onWallpaperText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    PreviewWallpaper.entries.forEach { wp ->
                        val dotColor = when (wp) {
                            PreviewWallpaper.LIGHT_PASTEL -> Color(0xFFE0ECFF)
                            PreviewWallpaper.DARK_AURORA -> Color(0xFF312E81)
                            PreviewWallpaper.OCEAN_GRADIENT -> Color(0xFF0284C7)
                            PreviewWallpaper.OLED_BLACK -> Color(0xFF000000)
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(
                                    width = if (wp == wallpaper) 2.dp else 1.dp,
                                    color = if (wp == wallpaper) onWallpaperText else onWallpaperText.copy(alpha = 0.4f),
                                    shape = CircleShape
                                )
                                .clickable { onSelectWallpaper(wp) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // 4x2 grid: First slot = Live Dynamic Calendar + 7 real installed apps
            val calendarItem = remember { repository.utilityIcons.first() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                PreviewUtilitySlot(
                    repository = repository,
                    item = calendarItem,
                    config = config,
                    isDark = previewDarkIcons,
                    textColor = onWallpaperText,
                    modifier = Modifier.weight(1f)
                )
                for (i in 0 until 3) {
                    val app = previewApps.getOrNull(i)
                    if (app != null) {
                        PreviewAppSlot(
                            repository = repository,
                            app = app,
                            config = config,
                            override = overrides[app.packageName],
                            isDark = previewDarkIcons,
                            textColor = onWallpaperText,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        val fallbackUtil = repository.utilityIcons.getOrNull(i + 1)
                        if (fallbackUtil != null) {
                            PreviewUtilitySlot(
                                repository = repository,
                                item = fallbackUtil,
                                config = config,
                                isDark = previewDarkIcons,
                                textColor = onWallpaperText,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (i in 3 until 7) {
                    val app = previewApps.getOrNull(i)
                    if (app != null) {
                        PreviewAppSlot(
                            repository = repository,
                            app = app,
                            config = config,
                            override = overrides[app.packageName],
                            isDark = previewDarkIcons,
                            textColor = onWallpaperText,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        val fallbackUtil = repository.utilityIcons.getOrNull(i + 2)
                        if (fallbackUtil != null) {
                            PreviewUtilitySlot(
                                repository = repository,
                                item = fallbackUtil,
                                config = config,
                                isDark = previewDarkIcons,
                                textColor = onWallpaperText,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Translucent Home Screen Dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(onWallpaperText.copy(alpha = 0.14f))
                    .padding(vertical = 10.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (i in 0 until 4) {
                    val app = dockApps.getOrNull(i)
                    if (app != null) {
                        PreviewAppSlot(
                            repository = repository,
                            app = app,
                            config = config,
                            override = overrides[app.packageName],
                            isDark = previewDarkIcons,
                            textColor = onWallpaperText,
                            showLabel = false,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        val util = repository.utilityIcons.getOrNull(i + 6)
                        if (util != null) {
                            PreviewUtilitySlot(
                                repository = repository,
                                item = util,
                                config = config,
                                isDark = previewDarkIcons,
                                textColor = onWallpaperText,
                                showLabel = false,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewAppSlot(
    repository: IconPackRepository,
    app: InstalledAppInfo,
    config: IconThemeConfig,
    override: PerAppOverride?,
    isDark: Boolean,
    textColor: Color,
    showLabel: Boolean = true,
    modifier: Modifier = Modifier
) {
    var bmp by remember(app.packageName, config, override, isDark) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(app.packageName, config, override, isDark) {
        bmp = repository.renderInstalledAppIcon(app, config, override, isDark, sizePx = 160)
    }
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!.asImageBitmap(),
                contentDescription = app.label,
                modifier = Modifier.size(48.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(textColor.copy(alpha = 0.12f))
            )
        }
        if (showLabel) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = app.label,
                color = textColor,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PreviewUtilitySlot(
    repository: IconPackRepository,
    item: com.iconpackforall.app.data.apps.UtilityIconItem,
    config: IconThemeConfig,
    isDark: Boolean,
    textColor: Color,
    showLabel: Boolean = true,
    modifier: Modifier = Modifier
) {
    var bmp by remember(item.id, config, isDark) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.id, config, isDark) {
        bmp = repository.renderUtilityIcon(item, config, isDark, sizePx = 160)
    }
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!.asImageBitmap(),
                contentDescription = item.label,
                modifier = Modifier.size(48.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(textColor.copy(alpha = 0.12f))
            )
        }
        if (showLabel) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = item.label,
                color = textColor,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Interactive HSL + Quick Swatch color picker bottom sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorPickerBottomSheet(
    title: String,
    initialColor: Int,
    onColorSelected: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val initHsl = remember(initialColor) { ColorHarmony.toHsl(initialColor) }
    var hue by remember(initialColor) { mutableFloatStateOf(initHsl[0]) }
    var sat by remember(initialColor) { mutableFloatStateOf(initHsl[1]) }
    var light by remember(initialColor) { mutableFloatStateOf(initHsl[2]) }
    val currentColor = ColorHarmony.fromHsl(hue, sat, light)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(currentColor))
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(ColorHarmony.toHex(currentColor), style = MaterialTheme.typography.labelLarge)
                }
            }

            // Quick swatches (Google 4-Color, Vibrant, OLED, Neutral)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CuratedPalettes.quickSwatches.forEach { swatch ->
                    val selected = ColorHarmony.toHex(swatch) == ColorHarmony.toHex(currentColor)
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(swatch))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                            .clickable {
                                val h = ColorHarmony.toHsl(swatch)
                                hue = h[0]
                                sat = h[1]
                                light = h[2]
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (ColorHarmony.relativeLuminance(swatch) > 0.4) Color.Black else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Text("Hue (${hue.toInt()}°)", style = MaterialTheme.typography.labelMedium)
            Slider(value = hue, onValueChange = { hue = it }, valueRange = 0f..360f)

            Text("Saturation (${(sat * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
            Slider(value = sat, onValueChange = { sat = it }, valueRange = 0f..1f)

            Text("Lightness (${(light * 100).toInt()}%)", style = MaterialTheme.typography.labelMedium)
            Slider(value = light, onValueChange = { light = it }, valueRange = 0.04f..0.98f)

            Button(
                onClick = {
                    onColorSelected(currentColor)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Apply Color")
            }
        }
    }
}

/**
 * Quick Action + 1-Tap Per-App Fix Override sheet shown when tapping any installed app.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppIconQuickActionSheet(
    app: InstalledAppInfo,
    originalBitmap: Bitmap?,
    themedBitmap: Bitmap?,
    currentOverride: PerAppOverride?,
    onUpdateOverride: (PerAppOverride) -> Unit,
    onClearOverride: () -> Unit,
    onOpenInEditor: () -> Unit,
    onPinShortcut: () -> Unit,
    onSaveFavorite: () -> Unit,
    onExportPng: () -> Unit,
    onDismiss: () -> Unit
) {
    val activeOverride = currentOverride ?: PerAppOverride(packageName = app.packageName)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Before -> After icon preview
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (originalBitmap != null) {
                        Image(
                            bitmap = originalBitmap.asImageBitmap(),
                            contentDescription = "Original",
                            modifier = Modifier.size(48.dp)
                        )
                    }
                    Text("Original", style = MaterialTheme.typography.labelSmall)
                }
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (themedBitmap != null) {
                        Image(
                            bitmap = themedBitmap.asImageBitmap(),
                            contentDescription = "Themed",
                            modifier = Modifier.size(64.dp)
                        )
                    }
                    Text("Themed", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        app.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "1-Tap Per-App Fix Override",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (currentOverride != null) {
                    OutlinedButton(onClick = onClearOverride) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset")
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ForegroundExtractionMode.entries.forEach { mode ->
                    FilterChip(
                        selected = activeOverride.extractionMode == mode,
                        onClick = {
                            onUpdateOverride(activeOverride.copy(extractionMode = mode))
                        },
                        label = { Text(mode.displayName) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Invert Foreground / Background", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = activeOverride.invertContrast,
                    onCheckedChange = { onUpdateOverride(activeOverride.copy(invertContrast = it)) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Use Live Dynamic Calendar Icon", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = activeOverride.useDynamicCalendar,
                    onCheckedChange = { onUpdateOverride(activeOverride.copy(useDynamicCalendar = it)) }
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onPinShortcut, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pin Icon")
                }
                FilledTonalButton(onClick = onOpenInEditor, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit Icon")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onSaveFavorite, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save")
                }
                OutlinedButton(onClick = onExportPng, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export PNG")
                }
            }
        }
    }
}
