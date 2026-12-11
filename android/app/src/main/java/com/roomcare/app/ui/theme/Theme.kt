package com.roomcare.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Deep Sapphire, Cobalt Royal Blue, Electric Sky Cyan & Metallic Silver palette matching Desktop\logo.png
object RoomCareColors {
    val NavyHeader = Color(0xFF06204D)
    val SapphireMid = Color(0xFF08327A)
    val PrimaryBlue = Color(0xFF0052CC)
    val AccentCyan = Color(0xFF00B4F0)
    val PrimarySoft = Color(0xFFE6F1FF)
    val CyanSoft = Color(0xFFE0F5FE)
    val Background = Color(0xFFF5F8FC)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceSubtle = Color(0xFFEEF3F9)
    val TextPrimary = Color(0xFF0F172A)
    val TextSecondary = Color(0xFF475569)
    val SilverBorder = Color(0xFFCBD5E1)
    val BorderLight = Color(0xFFE2E8F0)
    val SuccessBg = Color(0xFFD1FAE5)
    val SuccessText = Color(0xFF047857)
    val InfoBg = Color(0xFFE0F2FE)
    val InfoText = Color(0xFF0369A1)
    val WarningBg = Color(0xFFFEF3C7)
    val WarningText = Color(0xFFB45309)
    val ErrorBg = Color(0xFFFEE2E2)
    val ErrorText = Color(0xFFB91C1C)
    val TealBg = Color(0xFFCCFBF1)
    val TealText = Color(0xFF0F766E)
    val PurpleBg = Color(0xFFF3E8FF)
    val PurpleText = Color(0xFF6B21A8)
    val IndigoBg = Color(0xFFE0E7FF)
    val IndigoText = Color(0xFF3730A3)
}

private val RoomCareLightColors = lightColorScheme(
    primary = RoomCareColors.PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = RoomCareColors.PrimarySoft,
    onPrimaryContainer = RoomCareColors.NavyHeader,
    secondary = RoomCareColors.NavyHeader,
    onSecondary = Color.White,
    secondaryContainer = RoomCareColors.CyanSoft,
    onSecondaryContainer = RoomCareColors.NavyHeader,
    tertiary = RoomCareColors.AccentCyan,
    onTertiary = Color.White,
    background = RoomCareColors.Background,
    onBackground = RoomCareColors.TextPrimary,
    surface = RoomCareColors.Surface,
    onSurface = RoomCareColors.TextPrimary,
    surfaceVariant = RoomCareColors.SurfaceSubtle,
    onSurfaceVariant = RoomCareColors.TextSecondary,
    outline = RoomCareColors.SilverBorder,
    outlineVariant = RoomCareColors.BorderLight,
    error = RoomCareColors.ErrorText,
    onError = Color.White
)

@Composable
fun RoomCareTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RoomCareLightColors,
        content = content
    )
}
