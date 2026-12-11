package com.roomcare.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Royal Blue & Cyan palette matching both the approved reference UI and the NHP logo
object RoomCareColors {
    val NavyHeader = Color(0xFF0D47A1)
    val PrimaryBlue = Color(0xFF1565C0)
    val AccentCyan = Color(0xFF0091EA)
    val PrimarySoft = Color(0xFFEAF2FE)
    val Background = Color(0xFFF4F7FB)
    val Surface = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFF162032)
    val TextSecondary = Color(0xFF64748B)
    val BorderLight = Color(0xFFE2E8F0)
    val SuccessBg = Color(0xFFE6F4EA)
    val SuccessText = Color(0xFF1E8E3E)
    val InfoBg = Color(0xFFE3F2FD)
    val InfoText = Color(0xFF1565C0)
    val WarningBg = Color(0xFFFFF3E0)
    val WarningText = Color(0xFFEF6C00)
    val ErrorBg = Color(0xFFFFEBEE)
    val ErrorText = Color(0xFFC62828)
    val TealBg = Color(0xFFE0F2F1)
    val TealText = Color(0xFF00695C)
    val PurpleBg = Color(0xFFF3E8FF)
    val PurpleText = Color(0xFF6B21A8)
    val IndigoBg = Color(0xFFE8EAF6)
    val IndigoText = Color(0xFF283593)
}

private val RoomCareLightColors = lightColorScheme(
    primary = RoomCareColors.PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = RoomCareColors.PrimarySoft,
    onPrimaryContainer = RoomCareColors.NavyHeader,
    secondary = RoomCareColors.NavyHeader,
    onSecondary = Color.White,
    secondaryContainer = RoomCareColors.PrimarySoft,
    onSecondaryContainer = RoomCareColors.NavyHeader,
    background = RoomCareColors.Background,
    onBackground = RoomCareColors.TextPrimary,
    surface = RoomCareColors.Surface,
    onSurface = RoomCareColors.TextPrimary,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = RoomCareColors.TextSecondary,
    outline = RoomCareColors.BorderLight,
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
