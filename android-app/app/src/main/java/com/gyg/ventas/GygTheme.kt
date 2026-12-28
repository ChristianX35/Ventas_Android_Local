package com.gyg.ventas

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Composable
internal fun GygTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = lightColorScheme(
        primary = Color(0xFF174C3E), onPrimary = Color(0xFFFFFFFF),
        secondary = Color(0xFFF3B644), onSecondary = Color(0xFF211A10),
        tertiary = Color(0xFF9A4F3B),
        background = Color(0xFFF6F6F1), onBackground = Color(0xFF252923),
        surface = Color(0xFFFFFFFF), onSurface = Color(0xFF252923),
        surfaceVariant = Color(0xFFEAE8E1), onSurfaceVariant = Color(0xFF686D66),
        primaryContainer = Color(0xFFE2EAE4), onPrimaryContainer = Color(0xFF24392F),
        secondaryContainer = Color(0xFFF4E8D1), onSecondaryContainer = Color(0xFF57401E),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFAF9F5),
        surfaceContainer = Color(0xFFECEFE9), surfaceContainerHigh = Color(0xFFE9E8E2),
        surfaceContainerHighest = Color(0xFFDFE0D9), outline = Color(0xFFC9CDC5),
        outlineVariant = Color(0xFFE0E2DB)
    ), typography = Typography(
        displayLarge = TextStyle(fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold),
        headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
        headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
        headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
        titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
        labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
        labelMedium = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
    )) { content() }
}
