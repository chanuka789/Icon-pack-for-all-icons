package com.iconpackforall.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.RectF
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.iconpackforall.app.R
import com.iconpackforall.app.engine.AppUiThemeMode
import com.iconpackforall.app.engine.IconRenderer
import com.iconpackforall.app.engine.IconShape

/*
 * The "enamel" look: porcelain plates on a mineral ground, bottle-green ink, and one marigold signal
 * colour that only ever means "this is your choice" or "this is the next step".
 *
 * Roles: background = ground, surfaceContainer = plate, surfaceContainerHighest = well (recessed track),
 * primary = ink green, tertiary = marigold signal.
 */

private val EnamelLight = lightColorScheme(
    primary = Color(0xFF0A5C42),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCBE7DA),
    onPrimaryContainer = Color(0xFF05301F),
    secondary = Color(0xFF4C5E55),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5DED8),
    onSecondaryContainer = Color(0xFF0E1F18),
    tertiary = Color(0xFFFFB224),
    onTertiary = Color(0xFF2A1B00),
    tertiaryContainer = Color(0xFFFFE3AE),
    onTertiaryContainer = Color(0xFF3B2700),
    error = Color(0xFFB3261E),
    onError = Color.White,
    background = Color(0xFFE6EBE7),
    onBackground = Color(0xFF0E1F18),
    surface = Color(0xFFE6EBE7),
    onSurface = Color(0xFF0E1F18),
    surfaceVariant = Color(0xFFD5DED8),
    onSurfaceVariant = Color(0xFF4C5E55),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F5F2),
    surfaceContainer = Color(0xFFFAFCFA),
    surfaceContainerHigh = Color(0xFFFAFCFA),
    surfaceContainerHighest = Color(0xFFD5DED8),
    outline = Color(0xFF7C8D84),
    outlineVariant = Color(0xFFC3CDC6),
    inverseSurface = Color(0xFF12241C),
    inverseOnSurface = Color(0xFFE9F1EC),
    inversePrimary = Color(0xFFFFBE4D)
)

private val EnamelDark = darkColorScheme(
    primary = Color(0xFF8CE3BD),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF0F4635),
    onPrimaryContainer = Color(0xFFC4F2DE),
    secondary = Color(0xFFA0B1A8),
    onSecondary = Color(0xFF14201A),
    secondaryContainer = Color(0xFF25332C),
    onSecondaryContainer = Color(0xFFE9F1EC),
    tertiary = Color(0xFFFFBE4D),
    onTertiary = Color(0xFF2A1B00),
    tertiaryContainer = Color(0xFF4A3508),
    onTertiaryContainer = Color(0xFFFFE3AE),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    background = Color(0xFF0B120F),
    onBackground = Color(0xFFE9F1EC),
    surface = Color(0xFF0B120F),
    onSurface = Color(0xFFE9F1EC),
    surfaceVariant = Color(0xFF25332C),
    onSurfaceVariant = Color(0xFFA0B1A8),
    surfaceContainerLowest = Color(0xFF070C0A),
    surfaceContainerLow = Color(0xFF111A16),
    surfaceContainer = Color(0xFF17221D),
    surfaceContainerHigh = Color(0xFF17221D),
    surfaceContainerHighest = Color(0xFF25332C),
    outline = Color(0xFF6F8278),
    outlineVariant = Color(0xFF2E3B34),
    inverseSurface = Color(0xFFE9F1EC),
    inverseOnSurface = Color(0xFF12241C),
    inversePrimary = Color(0xFF0A5C42)
)

/** Wide, squircle-like letters: used for screen titles only. */
private val Unbounded = FontFamily(Font(R.font.unbounded_semibold, FontWeight.SemiBold))

private val Onest = FontFamily(
    Font(R.font.onest_regular, FontWeight.Normal),
    Font(R.font.onest_semibold, FontWeight.SemiBold)
)

private val EnamelType = Typography(
    headlineSmall = TextStyle(fontFamily = Unbounded, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Onest, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Onest, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Onest, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp),
    labelSmall = TextStyle(fontFamily = Onest, fontSize = 12.sp, lineHeight = 15.sp)
)

/** The icon shape of the pack being designed. Tiles and selections across the app take this shape. */
class PackShape(val iconShape: IconShape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(
            IconRenderer.createShapePath(iconShape, RectF(0f, 0f, size.width, size.height)).asComposePath()
        )

    override fun equals(other: Any?) = other is PackShape && other.iconShape == iconShape
    override fun hashCode() = iconShape.hashCode()
}

val LocalPackShape = staticCompositionLocalOf { PackShape(IconShape.SQUIRCLE) }

@Composable
fun IconPackTheme(
    uiThemeMode: AppUiThemeMode = AppUiThemeMode.SYSTEM,
    useDynamicColor: Boolean = false,
    packShape: IconShape = IconShape.SQUIRCLE,
    content: @Composable () -> Unit
) {
    val isDark = when (uiThemeMode) {
        AppUiThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppUiThemeMode.LIGHT -> false
        AppUiThemeMode.DARK -> true
    }

    val colorScheme = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        isDark -> EnamelDark
        else -> EnamelLight
    }

    // The app's own light/dark choice can differ from the system's: keep the status bar icons readable
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            view.context.findActivity()?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
        }
    }

    CompositionLocalProvider(LocalPackShape provides remember(packShape) { PackShape(packShape) }) {
        MaterialTheme(colorScheme = colorScheme, typography = EnamelType, content = content)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
