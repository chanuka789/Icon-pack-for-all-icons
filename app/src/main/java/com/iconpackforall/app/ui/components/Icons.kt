package com.iconpackforall.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iconpackforall.app.data.IconPackRepository
import com.iconpackforall.app.data.apps.InstalledAppInfo
import com.iconpackforall.app.data.apps.UtilityIconItem
import com.iconpackforall.app.engine.IconThemeConfig
import com.iconpackforall.app.engine.PerAppOverride
import com.iconpackforall.app.ui.theme.LocalPackShape

/**
 * Draws a bitmap produced off the main thread. While a new version renders, the old one stays visible,
 * so dragging a slider morphs the icons instead of making them blink.
 */
@Composable
fun RenderedIcon(
    vararg keys: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    placeholder: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
    render: suspend () -> Bitmap?
) {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(*keys) { render()?.let { bitmap = it } }
    val current = bitmap
    if (current == null) {
        Box(modifier.padding(3.dp).clip(LocalPackShape.current).background(placeholder))
    } else {
        val image = remember(current) { current.asImageBitmap() }
        Image(bitmap = image, contentDescription = contentDescription, modifier = modifier)
    }
}

@Composable
fun AppIcon(
    repository: IconPackRepository,
    app: InstalledAppInfo,
    config: IconThemeConfig,
    override: PerAppOverride?,
    night: Boolean,
    modifier: Modifier = Modifier,
    sizePx: Int = 176,
    contentDescription: String? = null
) = RenderedIcon(app.packageName, config, override, night, contentDescription = contentDescription, modifier = modifier) {
    repository.renderInstalledAppIcon(app, config, override, night, sizePx)
}

@Composable
fun UtilityIcon(
    repository: IconPackRepository,
    item: UtilityIconItem,
    config: IconThemeConfig,
    night: Boolean,
    modifier: Modifier = Modifier,
    sizePx: Int = 176,
    contentDescription: String? = null
) = RenderedIcon(item.id, config, night, contentDescription = contentDescription, modifier = modifier) {
    repository.renderUtilityIcon(item, config, night, sizePx)
}

/** One icon with its name in a grid. A marigold dot marks icons that were changed by hand. */
@Composable
fun IconCell(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    marked: Boolean = false,
    markDescription: String = "changed",
    icon: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick, onClickLabel = "Open")
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            icon()
            if (marked) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(15.dp)
                        .clip(LocalPackShape.current)
                        .background(MaterialTheme.colorScheme.background)
                        .padding(2.5.dp)
                        .clip(LocalPackShape.current)
                        .background(MaterialTheme.colorScheme.tertiary)
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
