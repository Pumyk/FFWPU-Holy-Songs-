package com.hphc.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// One readable sans-serif family; weight distinguishes titles and controls.
val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

val Ui = Inter

/* ------------------------------------------------------------------ *
 * Palette - warm paper / warm charcoal / true black
 * ------------------------------------------------------------------ */

val AmoledBlack = Color(0xFF000000)
val Cream = Color(0xFFF1EFEB)
val MutedWarm = Color(0xFFA9A7A2)
val Amber = Color(0xFFE4C17D)
val Ember = Color(0xFFC96A2B)

/** True-black scheme for AMOLED panels. */
private val AmoledScheme = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF281C0A),
    primaryContainer = Color(0xFF43331B),
    onPrimaryContainer = Color(0xFFFFE5B5),
    secondary = Color(0xFFDFC192),
    onSecondary = Color(0xFF2C2011),
    secondaryContainer = Color(0xFF3D3125),
    onSecondaryContainer = Color(0xFFFFE4BD),
    surfaceTint = Amber,
    background = AmoledBlack,
    onBackground = Cream,
    surface = Color(0xFF111214),
    onSurface = Cream,
    surfaceVariant = Color(0xFF202124),
    onSurfaceVariant = MutedWarm,
    outline = Color(0xFF4A4038),
    outlineVariant = Color(0xFF2A2B2F),
)

/** Warm charcoal - easier than pure black in daylight. */
private val DarkScheme = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF281C0A),
    primaryContainer = Color(0xFF43331B),
    onPrimaryContainer = Color(0xFFFFE5B5),
    secondary = Color(0xFFDFC192),
    onSecondary = Color(0xFF2C2011),
    secondaryContainer = Color(0xFF3D3125),
    onSecondaryContainer = Color(0xFFFFE4BD),
    surfaceTint = Amber,
    background = Color(0xFF161719),
    onBackground = Cream,
    surface = Color(0xFF1D1E21),
    onSurface = Cream,
    surfaceVariant = Color(0xFF292A2D),
    onSurfaceVariant = Color(0xFFBDBAB4),
    outline = Color(0xFF4C4237),
    outlineVariant = Color(0xFF35363A),
)

/** Warm paper. */
private val LightScheme = lightColorScheme(
    primary = Color(0xFF6B4D21),
    onPrimary = Color(0xFFFFF5E6),
    primaryContainer = Color(0xFFF1E7D3),
    onPrimaryContainer = Color(0xFF48270F),
    secondary = Color(0xFF735636),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E5D1),
    onSecondaryContainer = Color(0xFF392817),
    surfaceTint = Color(0xFF6B4D21),
    background = Color(0xFFF8F7F4),
    onBackground = Color(0xFF222225),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF222225),
    surfaceVariant = Color(0xFFECEAE5),
    onSurfaceVariant = Color(0xFF5D5D60),
    outline = Color(0xFFA4A29D),
    outlineVariant = Color(0xFFE2E0DB),
)

private val AppTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 43.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.2).sp,
    ),
    displayMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 39.sp),
    displaySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp),
    titleSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    titleMedium = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.1).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = Inter,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = Inter,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = Inter,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.3.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 9.5.sp,
        letterSpacing = 1.4.sp,
    ),
)

/** How the app decides its colours. */
enum class ThemeMode(val label: String) {
    System("System"),
    Light("Light"),
    Dark("Dark"),
    Amoled("AMOLED");

    companion object {
        fun fromName(name: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: System
    }
}

@Composable
fun HphcTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val scheme = when (mode) {
        ThemeMode.System -> if (systemDark) DarkScheme else LightScheme
        ThemeMode.Light -> LightScheme
        ThemeMode.Dark -> DarkScheme
        ThemeMode.Amoled -> AmoledScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = AppTypography,
        content = content,
    )
}

/** Small selector pill used by the appearance switcher. */
@Composable
fun ThemePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            label,
            fontFamily = Inter,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
