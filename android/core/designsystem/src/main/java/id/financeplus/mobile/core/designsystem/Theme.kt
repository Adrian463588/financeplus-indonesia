package id.financeplus.mobile.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class BrandPalette(val label: String) {
    EMERALD("Emerald"),
    LAVENDER("Lavender"),
    OCEAN("Ocean"),
}

enum class ThemeMode(val label: String) {
    SYSTEM("Ikuti Sistem"),
    LIGHT("Terang"),
    DARK("Gelap"),
}

object AppSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val screen = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val minTouchTarget = 48.dp
}

@Immutable
data class FinanceSemanticColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
)

val LocalFinanceSemanticColors = staticCompositionLocalOf {
    FinanceSemanticColors(
        income = Color(0xFF215E38),
        incomeContainer = Color(0xFFDDFCE6),
        expense = Color(0xFFBA1A1A),
        expenseContainer = Color(0xFFFFDAD6),
        warning = Color(0xFF805000),
        warningContainer = Color(0xFFFFE5BA),
    )
}

private val EmeraldLight = lightColorScheme(
    primary = Color(0xFF124D2E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDFCE6),
    onPrimaryContainer = Color(0xFF143C25),
    secondary = Color(0xFF2D6344),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD0EAD8),
    onSecondaryContainer = Color(0xFF103520),
    background = Color(0xFFF6F8F5),
    onBackground = Color(0xFF161C18),
    surface = Color(0xFFF7FAF7),
    onSurface = Color(0xFF161C18),
    surfaceVariant = Color(0xFFE7EFE9),
    onSurfaceVariant = Color(0xFF46564B),
    outline = Color(0xFF758279),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val LavenderLight = lightColorScheme(
    primary = Color(0xFF432077),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFECE6FA),
    onPrimaryContainer = Color(0xFF432077),
    secondary = Color(0xFF5D4686),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE5DCF5),
    onSecondaryContainer = Color(0xFF281449),
    background = Color(0xFFF4F0FC),
    onBackground = Color(0xFF1D1924),
    surface = Color(0xFFFAF8FE),
    onSurface = Color(0xFF1D1924),
    surfaceVariant = Color(0xFFEAE4F5),
    onSurfaceVariant = Color(0xFF51485E),
    outline = Color(0xFF766A85),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val OceanLight = lightColorScheme(
    primary = Color(0xFF173B80),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDFEDFE),
    onPrimaryContainer = Color(0xFF173B80),
    secondary = Color(0xFF335799),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7E6FB),
    onSecondaryContainer = Color(0xFF0E2757),
    background = Color(0xFFEFF7FE),
    onBackground = Color(0xFF181C24),
    surface = Color(0xFFF6FAFE),
    onSurface = Color(0xFF181C24),
    surfaceVariant = Color(0xFFE1EAF5),
    onSurfaceVariant = Color(0xFF445269),
    outline = Color(0xFF66758A),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val FinanceDark = darkColorScheme(
    primary = Color(0xFF9BD5AE),
    onPrimary = Color(0xFF07391D),
    primaryContainer = Color(0xFF244C33),
    onPrimaryContainer = Color(0xFFDDFCE6),
    secondary = Color(0xFF8AC29E),
    onSecondary = Color(0xFF0B321C),
    secondaryContainer = Color(0xFF20412C),
    onSecondaryContainer = Color(0xFFCDEBD7),
    background = Color(0xFF121914),
    onBackground = Color(0xFFE0E9E0),
    surface = Color(0xFF141C17),
    onSurface = Color(0xFFE0E9E0),
    surfaceVariant = Color(0xFF243028),
    onSurfaceVariant = Color(0xFFBAC9BE),
    outline = Color(0xFF8B9D90),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

val FinanceTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontFeatureSettings = "tnum",
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

val FinanceShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun FinancePlusTheme(
    palette: BrandPalette = BrandPalette.EMERALD,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme: ColorScheme = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> FinanceDark
        else -> when (palette) {
            BrandPalette.EMERALD -> EmeraldLight
            BrandPalette.LAVENDER -> LavenderLight
            BrandPalette.OCEAN -> OceanLight
        }
    }

    val semanticColors = if (isDark) {
        FinanceSemanticColors(
            income = Color(0xFFA9DAB6),
            incomeContainer = Color(0xFF1F472D),
            expense = Color(0xFFFFB4AB),
            expenseContainer = Color(0xFF690005),
            warning = Color(0xFFFFD18A),
            warningContainer = Color(0xFF543500),
        )
    } else {
        FinanceSemanticColors(
            income = Color(0xFF215E38),
            incomeContainer = Color(0xFFDDFCE6),
            expense = Color(0xFFBA1A1A),
            expenseContainer = Color(0xFFFFDAD6),
            warning = Color(0xFF805000),
            warningContainer = Color(0xFFFFE5BA),
        )
    }

    CompositionLocalProvider(LocalFinanceSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FinanceTypography,
            shapes = FinanceShapes,
            content = content,
        )
    }
}
