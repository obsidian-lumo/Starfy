package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Default Brand Palette: Starlight Cyan
val CyanPrimary = Color(0xFF38BDF8)
val CyanOnPrimary = Color(0xFF002E47)
val CyanPrimaryContainer = Color(0xFF004B70)
val CyanOnPrimaryContainer = Color(0xFFC4E8FF)

val ElectricBlue = Color(0xFF2979FF)
val ElectricBlueContainer = Color(0xFF0D47A1)

// Deep Outer Space Dark Theme Surfaces
val DarkSurface = Color(0xFF0A0F24)
val DarkSurfaceVariant = Color(0xFF121A36)
val DarkSurfaceContainer = Color(0xFF182244)
val DarkSurfaceContainerHigh = Color(0xFF212E56)
val DarkBackground = Color(0xFF050816)
val DarkOnBackground = Color(0xFFEBF2FF)
val DarkOnSurface = Color(0xFFEBF2FF)
val DarkOnSurfaceVariant = Color(0xFF94A3C4)
val DarkOutline = Color(0xFF2E3C66)

// Status Colors
val StatusConnected = Color(0xFF10B981) // Emerald Aurora
val StatusConnectedContainer = Color(0xFF064E3B)
val StatusConnecting = Color(0xFFFBBF24) // Starlight Amber
val StatusConnectingContainer = Color(0xFF78350F)
val StatusDisconnected = Color(0xFF64748B) // Slate
val StatusError = Color(0xFFEF4444)

// Crisp White Light Theme Surfaces
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF1F3F7)
val LightBackground = Color(0xFFFAFAFC)
val LightOnBackground = Color(0xFF0A0D14)
val LightOnSurface = Color(0xFF0A0D14)
val LightOnSurfaceVariant = Color(0xFF556070)
val LightOutline = Color(0xFFDCE1EA)

enum class AppThemeColor(
    val title: String,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val isLightSwatch: Boolean = false,
    val isDarkSwatch: Boolean = false
) {
    MONOCHROME_WHITE(
        title = "Белая звезда (Монохром)",
        primary = Color(0xFFFFFFFF),
        onPrimary = Color(0xFF0A0A0A),
        primaryContainer = Color(0xFF262626),
        onPrimaryContainer = Color(0xFFFFFFFF),
        isLightSwatch = true,
        isDarkSwatch = false
    ),
    MONOCHROME_BLACK(
        title = "Чёрная дыра (Монохром)",
        primary = Color(0xFF0F172A),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE2E8F0),
        onPrimaryContainer = Color(0xFF0F172A),
        isLightSwatch = false,
        isDarkSwatch = true
    ),
    CYAN("Звёздный циан", Color(0xFF38BDF8), Color(0xFF002E47), Color(0xFF004B70), Color(0xFFC4E8FF)),
    PURPLE("Туманность", Color(0xFFA855F7), Color(0xFF38006B), Color(0xFF5800A0), Color(0xFFD8B4FE)),
    BLUE("Глубокий космос", Color(0xFF6366F1), Color(0xFF13135C), Color(0xFF2A2B8A), Color(0xFFE0E7FF)),
    EMERALD("Северное сияние", Color(0xFF10B981), Color(0xFF003822), Color(0xFF005234), Color(0xFF6EE7B7)),
    GOLD("Сверхновая", Color(0xFFEAB308), Color(0xFF422006), Color(0xFF713F12), Color(0xFFFEF08A)),
    AMBER("Солнечная корона", Color(0xFFF59E0B), Color(0xFF452B00), Color(0xFF633F00), Color(0xFFFDE68A)),
    ROSE("Пульсар", Color(0xFFEC4899), Color(0xFF500724), Color(0xFF831843), Color(0xFFFBCFE8)),
    MINT("Комета", Color(0xFF14B8A6), Color(0xFF042F2E), Color(0xFF0F766E), Color(0xFF99F6E4)),
    CORAL("Марс", Color(0xFFFF5722), Color(0xFF5C1100), Color(0xFF821D00), Color(0xFFFFCCBC)),
    CRIMSON("Красный гигант", Color(0xFFE11D48), Color(0xFF4C0519), Color(0xFF881337), Color(0xFFFECDD3));

    fun compatibleWith(isDarkTheme: Boolean): AppThemeColor {
        return when {
            isDarkTheme && this.isDarkSwatch -> MONOCHROME_WHITE
            !isDarkTheme && this.isLightSwatch -> MONOCHROME_BLACK
            else -> this
        }
    }
}

enum class ThemeMode(val title: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Тёмная")
}

enum class CornerStyle(val title: String, val radiusDp: Int) {
    EXPRESSIVE("Плавное (24 dp)", 24),
    ROUNDED("Стандарт (18 dp)", 18),
    COMPACT("Строгое (10 dp)", 10)
}

enum class SpeedUnit(val title: String) {
    BYTES("МБ/с (Байты)"),
    BITS("Мбит/с (Биты)")
}

enum class UiStyle(val title: String) {
    STANDARD("Стандартная"),
    LIQUID_GLASS("Liquid Glass (iOS)")
}
