package xyz.x91m0n.volttrack.ui.theme

import androidx.compose.ui.graphics.Color

data class VoltPalette(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color = Color(0xFFEF4444),
    val warning: Color = Color(0xFFF59E0B),
    val success: Color = Color(0xFF10B981),
    val heartRate: Color = Color(0xFFFB7185),
    val elevation: Color = Color(0xFF38BDF8)
)

object VoltColors {
    val PureBlack = Color(0xFF000000)
    val SurfaceDark = Color(0xFF13151B)
    val SurfaceElevated = Color(0xFF1B1E27)
    val BorderHairline = Color(0xFF242836)
    val TextPrimary = Color(0xFFF4F4F5)
    val TextSecondary = Color(0xFF8E95A5)

    val AcidLime = Color(0xFFC6FF00)
    val ElectricCyan = Color(0xFF38BDF8)
    val CriticalStop = Color(0xFFEF4444)
    val WarningAmber = Color(0xFFF59E0B)
    val OptimalGreen = Color(0xFF10B981)
    val HeartRateRose = Color(0xFFFB7185)
}

enum class AppThemePreset(
    val id: String,
    val label: String,
    val palette: VoltPalette
) {
    SLATE(
        id = "slate",
        label = "Титан",
        palette = VoltPalette(
            background = Color(0xFF090A0D),
            surface = Color(0xFF13151B),
            surfaceElevated = Color(0xFF1B1E27),
            border = Color(0xFF242836),
            textPrimary = Color(0xFFF1F5F9),
            textSecondary = Color(0xFF8E98AB),
            accent = Color(0xFF60A5FA),
            onAccent = Color(0xFF060A12)
        )
    ),
    MONOCHROME(
        id = "monochrome",
        label = "Монохром",
        palette = VoltPalette(
            background = Color(0xFF000000),
            surface = Color(0xFF111113),
            surfaceElevated = Color(0xFF1B1B1F),
            border = Color(0xFF27272A),
            textPrimary = Color(0xFFF4F4F5),
            textSecondary = Color(0xFFA1A1AA),
            accent = Color(0xFFF4F4F5),
            onAccent = Color(0xFF000000)
        )
    ),
    AMBER(
        id = "amber",
        label = "Янтарь",
        palette = VoltPalette(
            background = Color(0xFF000000),
            surface = Color(0xFF12100E),
            surfaceElevated = Color(0xFF1C1915),
            border = Color(0xFF2C261F),
            textPrimary = Color(0xFFFAF6F0),
            textSecondary = Color(0xFF9F9281),
            accent = Color(0xFFF59E0B),
            onAccent = Color(0xFF000000)
        )
    ),
    EMERALD(
        id = "emerald",
        label = "Изумруд",
        palette = VoltPalette(
            background = Color(0xFF070B09),
            surface = Color(0xFF101814),
            surfaceElevated = Color(0xFF18231E),
            border = Color(0xFF22332B),
            textPrimary = Color(0xFFECFDF5),
            textSecondary = Color(0xFF84A193),
            accent = Color(0xFF34D399),
            onAccent = Color(0xFF03120B)
        )
    ),
    CRIMSON(
        id = "crimson",
        label = "Карбон",
        palette = VoltPalette(
            background = Color(0xFF0A0809),
            surface = Color(0xFF151113),
            surfaceElevated = Color(0xFF20191C),
            border = Color(0xFF2E2328),
            textPrimary = Color(0xFFFFF1F2),
            textSecondary = Color(0xFFA68B92),
            accent = Color(0xFFF43F5E),
            onAccent = Color(0xFFFFFFFF)
        )
    ),
    NORD(
        id = "nord",
        label = "Полярный",
        palette = VoltPalette(
            background = Color(0xFF0D121A),
            surface = Color(0xFF151D29),
            surfaceElevated = Color(0xFF1E2838),
            border = Color(0xFF2A374C),
            textPrimary = Color(0xFFEFF6FF),
            textSecondary = Color(0xFF8EA1BC),
            accent = Color(0xFF38BDF8),
            onAccent = Color(0xFF06111B)
        )
    ),
    LIME(
        id = "lime",
        label = "Неон Лайм",
        palette = VoltPalette(
            background = Color(0xFF000000),
            surface = Color(0xFF121215),
            surfaceElevated = Color(0xFF18181C),
            border = Color(0xFF26262B),
            textPrimary = Color(0xFFF4F4F5),
            textSecondary = Color(0xFF8E8E93),
            accent = Color(0xFFC6FF00),
            onAccent = Color(0xFF000000)
        )
    ),
    NEW_YEAR(
        id = "new_year",
        label = "Новый год ❄",
        palette = VoltPalette(
            background = Color(0xFF050A14),
            surface = Color(0xFF0D1628),
            surfaceElevated = Color(0xFF15223B),
            border = Color(0xFF24385C),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xFF93A8C7),
            accent = Color(0xFFF5C451),
            onAccent = Color(0xFF0A0E17),
            elevation = Color(0xFF7DD3FC)
        )
    );

    companion object {
        fun fromId(id: String?): AppThemePreset = entries.firstOrNull { it.id == id } ?: SLATE
    }
}
