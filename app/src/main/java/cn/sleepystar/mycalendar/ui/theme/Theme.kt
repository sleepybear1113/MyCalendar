package cn.sleepystar.mycalendar.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import cn.sleepystar.mycalendar.data.model.AppSettings
import cn.sleepystar.mycalendar.data.model.ThemeMode

private val LightColorScheme = lightColorScheme()
private val DarkColorScheme = darkColorScheme()

@Composable
fun MyCalendarTheme(
    settings: AppSettings = AppSettings(),
    content: @Composable () -> Unit,
) {
    val currentDensity = LocalDensity.current
    val darkTheme = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val baseScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && settings.themeMode == ThemeMode.SYSTEM -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val configuredSurface = Color(settings.surfaceContainerArgb)
    val surface = if (darkTheme) configuredSurface.darkened(0.13f) else configuredSurface
    val selectedContainer = Color(settings.selectedCellArgb).let { if (darkTheme) it.darkened(0.28f) else it }
    val primary = Color(settings.themePrimaryArgb)
    val accent = Color(settings.accentArgb)
    val scheme = baseScheme.copy(
        primary = primary,
        onPrimary = primary.contentColor(),
        primaryContainer = selectedContainer,
        onPrimaryContainer = selectedContainer.contentColor(),
        secondary = accent,
        onSecondary = accent.contentColor(),
        tertiary = accent,
        onTertiary = accent.contentColor(),
        surface = surface,
        onSurface = surface.contentColor(),
        surfaceVariant = surface,
        onSurfaceVariant = surface.contentColor(alpha = 0.78f),
        background = surface,
        onBackground = surface.contentColor(),
    )
    CompositionLocalProvider(
        LocalDensity provides Density(
            density = currentDensity.density,
            fontScale = currentDensity.fontScale * settings.fontScale,
        )
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = calendarTypography(settings.fontStyle),
            content = content,
        )
    }
}

private fun Color.darkened(factor: Float): Color = Color(
    red = red * factor.coerceIn(0f, 1f),
    green = green * factor.coerceIn(0f, 1f),
    blue = blue * factor.coerceIn(0f, 1f),
    alpha = 1f,
)

private fun Color.contentColor(alpha: Float = 1f): Color =
    if (luminance() > 0.42f) Color.Black.copy(alpha = alpha) else Color.White.copy(alpha = alpha)
