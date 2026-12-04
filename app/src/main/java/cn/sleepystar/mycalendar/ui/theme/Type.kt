package cn.sleepystar.mycalendar.ui.theme

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import cn.sleepystar.mycalendar.data.model.AppFontStyle

fun calendarTypography(style: AppFontStyle): Typography {
    val family = when (style) {
        AppFontStyle.SYSTEM -> FontFamily.Default
        AppFontStyle.SANS_SERIF -> FontFamily.SansSerif
        AppFontStyle.SERIF -> FontFamily.Serif
        AppFontStyle.MONOSPACE -> FontFamily.Monospace
    }
    fun text(size: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size + 6).sp,
    )
    return Typography(
        bodyLarge = text(16),
        bodyMedium = text(14),
        bodySmall = text(12),
        titleLarge = text(22, FontWeight.Medium),
        titleMedium = text(16, FontWeight.Medium),
        titleSmall = text(14, FontWeight.Medium),
        headlineSmall = text(24, FontWeight.Medium),
        labelLarge = text(14, FontWeight.Medium),
        labelMedium = text(12, FontWeight.Normal),
        labelSmall = text(11, FontWeight.Normal),
    )
}
