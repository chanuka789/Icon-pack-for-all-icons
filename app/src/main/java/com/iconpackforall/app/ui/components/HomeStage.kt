package com.iconpackforall.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.data.apps.InstalledAppInfo
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.engine.PreviewWallpaper
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private class WallpaperPaint(val sky: List<Color>, val far: Color, val near: Color, val onWallpaper: Color)

private fun paintFor(wallpaper: PreviewWallpaper) = when (wallpaper) {
    PreviewWallpaper.LIGHT_PASTEL -> WallpaperPaint(
        listOf(Color(0xFFFFE9C7), Color(0xFFF9D3C0)), Color(0xFFEDBBB4), Color(0xFFCFA3B4), Color(0xFF2A1B22)
    )
    PreviewWallpaper.DARK_AURORA -> WallpaperPaint(
        listOf(Color(0xFF123B3A), Color(0xFF0E2430)), Color(0xFF0F3440), Color(0xFF081A22), Color.White
    )
    PreviewWallpaper.OCEAN_GRADIENT -> WallpaperPaint(
        listOf(Color(0xFF2F8FA8), Color(0xFF1C6A8C)), Color(0xFF17577A), Color(0xFF0E3D5E), Color.White
    )
    PreviewWallpaper.OLED_BLACK -> WallpaperPaint(
        listOf(Color.Black, Color.Black), Color(0xFF0B0B0B), Color(0xFF131313), Color.White
    )
}

/** The drawn wallpaper every preview sits on. */
@Composable
fun WallpaperBox(wallpaper: PreviewWallpaper, modifier: Modifier = Modifier, content: @Composable BoxScope.(Color) -> Unit) {
    val paint = remember(wallpaper) { paintFor(wallpaper) }
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(paint.sky))
            drawPath(
                Path().apply {
                    moveTo(0f, h * 0.62f)
                    cubicTo(w * 0.28f, h * 0.42f, w * 0.52f, h * 0.78f, w, h * 0.46f)
                    lineTo(w, h); lineTo(0f, h); close()
                },
                paint.far
            )
            drawPath(
                Path().apply {
                    moveTo(0f, h * 0.86f)
                    cubicTo(w * 0.34f, h * 0.70f, w * 0.66f, h * 1.02f, w, h * 0.74f)
                    lineTo(w, h); lineTo(0f, h); close()
                },
                paint.near
            )
        }
        content(paint.onWallpaper)
    }
}

@Composable
fun StageButton(icon: ImageVector, description: String, tint: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp)) }
    }
}

/**
 * A home screen wearing the current pack. It stays in view while the style is edited, and shows as many
 * rows as the space allows.
 */
@Composable
fun HomeStage(
    repository: IconPackRepository,
    apps: List<InstalledAppInfo>,
    config: IconThemeConfig,
    overrides: Map<String, PerAppOverride>,
    wallpaper: PreviewWallpaper,
    night: Boolean,
    onToggleNight: () -> Unit,
    onNextWallpaper: () -> Unit,
    modifier: Modifier = Modifier
) {
    val picks = remember(apps) { pickPreviewApps(apps) }
    val today = remember { LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }

    WallpaperBox(wallpaper, modifier.clip(PlateShape)) { tint ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val dockHeight = 66.dp
            val headerHeight = 50.dp
            val rowHeight = 76.dp
            val columns = if (maxWidth > 520.dp) 6 else 4
            val rows = ((maxHeight - dockHeight - headerHeight - 22.dp) / rowHeight).toInt().coerceIn(1, 5)

            Column(
                Modifier
                    .fillMaxSize()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        today,
                        style = MaterialTheme.typography.titleSmall,
                        color = tint,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                    StageButton(
                        if (night) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        if (night) "Show the day look" else "Show the night look",
                        tint,
                        onToggleNight
                    )
                    StageButton(Icons.Rounded.Wallpaper, "Next wallpaper", tint, onNextWallpaper)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
                    repeat(rows) { row ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(columns) { column ->
                                StageSlot(repository, picks, row * columns + column, config, overrides, night, tint, true, 50.dp, Modifier.weight(1f))
                            }
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(tint.copy(alpha = 0.14f))
                        .padding(vertical = 7.dp)
                ) {
                    repeat(columns) { column ->
                        StageSlot(repository, picks, rows * columns + column, config, overrides, night, tint, false, 48.dp, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StageSlot(
    repository: IconPackRepository,
    picks: List<InstalledAppInfo>,
    index: Int,
    config: IconThemeConfig,
    overrides: Map<String, PerAppOverride>,
    night: Boolean,
    tint: Color,
    showLabel: Boolean,
    iconSize: Dp,
    modifier: Modifier
) {
    // Slot 0 is the live calendar; apps follow, then system symbols fill whatever is left
    val app = if (index == 0) null else picks.getOrNull(index - 1)
    val utility = when {
        index == 0 -> repository.utilityIcons.first()
        app == null -> repository.utilityIcons[(5 + index - picks.size) % repository.utilityIcons.size]
        else -> null
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (app != null) {
            AppIcon(repository, app, config, overrides[app.packageName], night, Modifier.size(iconSize))
        } else if (utility != null) {
            UtilityIcon(repository, utility, config, night, Modifier.size(iconSize))
        }
        if (showLabel) {
            Text(
                app?.label ?: utility?.label.orEmpty(),
                color = tint,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp)
            )
        }
    }
}

/** Spreads the picks over the alphabet, installed apps first, so the preview is not all apps starting with A. */
fun pickPreviewApps(apps: List<InstalledAppInfo>, count: Int = 36): List<InstalledAppInfo> {
    val pool = apps.filterNot { it.isSystemApp }.ifEmpty { apps }
    if (pool.size <= count) return pool + apps.filter { it.isSystemApp && it !in pool }.take(count - pool.size)
    val step = pool.size.toFloat() / count
    return List(count) { pool[(it * step).toInt()] }
}
