package com.example.admin.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.admin.R

val AdminCharcoal = Color(0xFF0B0B0F)
val AdminObsidian = Color(0xFF13131A)
val AdminDarkGrey = Color(0xFF1C1C26)
val AdminDivider = Color(0xFF2E2E3E)
val AdminNeonPurple = Color(0xFFA855F7)
val AdminElectricPurple = Color(0xFFC084FC)
val AdminDeepPurple = Color(0xFF24143A)
val AdminWhite = Color(0xFFF8FAFC)
val AdminMutedGrey = Color(0xFF94A3B8)
val AdminLiveGreen = Color(0xFF22C55E)
val AdminAmber = Color(0xFFF59E0B)
val AdminRed = Color(0xFFEF4444)

val SpaceGroteskFont = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Bold),
)
val PlusJakartaFont = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
)
val JetBrainsMonoFont = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
)

private val AdminTypography = Typography(
    titleLarge = TextStyle(fontFamily = SpaceGroteskFont, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = SpaceGroteskFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = PlusJakartaFont, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = PlusJakartaFont, fontWeight = FontWeight.Normal, fontSize = 13.5.sp, lineHeight = 19.sp),
    labelMedium = TextStyle(fontFamily = SpaceGroteskFont, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = JetBrainsMonoFont, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
)

private val AdminColorScheme = darkColorScheme(
    primary = AdminNeonPurple,
    onPrimary = AdminWhite,
    primaryContainer = AdminDeepPurple,
    onPrimaryContainer = AdminElectricPurple,
    background = AdminCharcoal,
    onBackground = AdminWhite,
    surface = AdminObsidian,
    onSurface = AdminWhite,
    surfaceVariant = AdminDarkGrey,
    onSurfaceVariant = AdminMutedGrey,
    outline = AdminDivider,
    error = AdminRed,
)

@Composable
fun BlastAdminTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AdminColorScheme,
        typography = AdminTypography,
        content = content,
    )
}
