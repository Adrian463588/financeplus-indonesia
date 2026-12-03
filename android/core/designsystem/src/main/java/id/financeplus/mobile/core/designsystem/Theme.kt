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
    val xxl = 48.dp
    val minTouchTarget = 48.dp
}

typealias SpacingTokens = AppSpacing

object MotionTokens {
    const val fastMs = 120
    const val mediumMs = 150
    const val containerMs = 200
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
        income = Color(0xFF18794E),
        incomeContainer = Color(0xFFDCF2E7),
        expense = Color(0xFFB42318),
        expenseContainer = Color(0xFFFEE4E2),
        warning = Color(0xFF956000),
        warningContainer = Color(0xFFFEF0C7),
    )
}

private val EmeraldLight = lightColorScheme(
    primary = Color(0xFF215C46),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCF2E7),
    onPrimaryContainer = Color(0xFF0F3828),
    secondary = Color(0xFF3F5E51),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7EFEA),
    onSecondaryContainer = Color(0xFF18231E),
    tertiary = Color(0xFF2E5C6E),
    onTertiary = Color.White,
    background = Color(0xFFF7F8F5),
    onBackground = Color(0xFF18231E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF18231E),
    surfaceVariant = Color(0xFFEEF2EE),
    onSurfaceVariant = Color(0xFF495A52),
    surfaceContainerLow = Color(0xFFF7F8F5),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEAF0EC),
    outline = Color(0xFF6E7E76),
    outlineVariant = Color(0xFFD5DDD8),
    error = Color(0xFFB42318),
    onError = Color.White,
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF55160C),
)

private val LavenderLight = lightColorScheme(
    primary = Color(0xFF4F467A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E4FA),
    onPrimaryContainer = Color(0xFF1E1940),
    secondary = Color(0xFF54526B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEBEAF2),
    onSecondaryContainer = Color(0xFF1E1D2B),
    tertiary = Color(0xFF215C46),
    onTertiary = Color.White,
    background = Color(0xFFF7F8F5),
    onBackground = Color(0xFF18231E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF18231E),
    surfaceVariant = Color(0xFFEFEFF4),
    onSurfaceVariant = Color(0xFF4B4D5A),
    surfaceContainerLow = Color(0xFFF7F8F5),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFECECF2),
    outline = Color(0xFF6F7180),
    outlineVariant = Color(0xFFD8D9E2),
    error = Color(0xFFB42318),
    onError = Color.White,
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF55160C),
)

private val OceanLight = lightColorScheme(
    primary = Color(0xFF155E75),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EEF5),
    onPrimaryContainer = Color(0xFF0A3240),
    secondary = Color(0xFF3E5A65),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5EFF2),
    onSecondaryContainer = Color(0xFF16242A),
    tertiary = Color(0xFF215C46),
    onTertiary = Color.White,
    background = Color(0xFFF7F8F5),
    onBackground = Color(0xFF18231E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF18231E),
    surfaceVariant = Color(0xFFECF1F2),
    onSurfaceVariant = Color(0xFF46575D),
    surfaceContainerLow = Color(0xFFF7F8F5),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFE7EEF0),
    outline = Color(0xFF6A7B81),
    outlineVariant = Color(0xFFD2DCE0),
    error = Color(0xFFB42318),
    onError = Color.White,
    errorContainer = Color(0xFFFEE4E2),
    onErrorContainer = Color(0xFF55160C),
)

private val FinanceDark = darkColorScheme(
    primary = Color(0xFFA2D8B8),
    onPrimary = Color(0xFF0E3524),
    primaryContainer = Color(0xFF1E4635),
    onPrimaryContainer = Color(0xFFDDF6E7),
    secondary = Color(0xFF9AC2AE),
    onSecondary = Color(0xFF102A20),
    secondaryContainer = Color(0xFF23382E),
    onSecondaryContainer = Color(0xFFDDF6E7),
    tertiary = Color(0xFF9CC8D8),
    onTertiary = Color(0xFF102833),
    background = Color(0xFF101713),
    onBackground = Color(0xFFE7EFE9),
    surface = Color(0xFF19221D),
    onSurface = Color(0xFFE7EFE9),
    surfaceVariant = Color(0xFF233029),
    onSurfaceVariant = Color(0xFFB7C6BC),
    surfaceContainerLow = Color(0xFF141D18),
    surfaceContainer = Color(0xFF19221D),
    surfaceContainerHigh = Color(0xFF222E27),
    outline = Color(0xFF839389),
    outlineVariant = Color(0xFF2E3D35),
    error = Color(0xFFFDA29B),
    onError = Color(0xFF55160C),
    errorContainer = Color(0xFF55160C),
    onErrorContainer = Color(0xFFFEE4E2),
)

val FinanceTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = TextStyle(
        fontSize = 22.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Medium,
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodyLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
)

val FinanceShapes = Shapes(
    small = RoundedCornerShape(8.dp),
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
            income = Color(0xFF9AD7B4),
            incomeContainer = Color(0xFF1E4635),
            expense = Color(0xFFFDA29B),
            expenseContainer = Color(0xFF55160C),
            warning = Color(0xFFFEC84B),
            warningContainer = Color(0xFF4E3400),
        )
    } else {
        FinanceSemanticColors(
            income = Color(0xFF18794E),
            incomeContainer = Color(0xFFDCF2E7),
            expense = Color(0xFFB42318),
            expenseContainer = Color(0xFFFEE4E2),
            warning = Color(0xFF956000),
            warningContainer = Color(0xFFFEF0C7),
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
