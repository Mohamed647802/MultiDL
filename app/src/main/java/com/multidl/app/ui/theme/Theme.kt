package com.multidl.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val AppBg = Color(0xFF0B0E14)
val AppSurface = Color(0xFF131926)
val AppSurfaceElevated = Color(0xFF1B2334)
val AppBorder = Color(0xFF283247)
val AppPrimary = Color(0xFF10B981)
val AppSecondary = Color(0xFF22D3EE)
val AppTextPrimary = Color(0xFFF1F5F9)
val AppTextSecondary = Color(0xFF94A3B8)
val AppDanger = Color(0xFFEF4444)
val AppWarning = Color(0xFFF59E0B)

private val MultiDLDarkScheme = darkColorScheme(
    primary = AppPrimary,
    onPrimary = Color(0xFF052E1C),
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = AppSecondary,
    onSecondary = Color(0xFF082F49),
    background = AppBg,
    onBackground = AppTextPrimary,
    surface = AppSurface,
    onSurface = AppTextPrimary,
    surfaceVariant = AppSurfaceElevated,
    onSurfaceVariant = AppTextSecondary,
    outline = AppBorder,
    error = AppDanger
)

private val MultiDLTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = AppTextPrimary),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = AppTextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = AppTextPrimary),
    bodyMedium = TextStyle(fontSize = 14.sp, color = AppTextPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, color = AppTextSecondary),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun MultiDLTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MultiDLDarkScheme,
        typography = MultiDLTypography,
        content = content
    )
}
