package com.appletv.clone.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.appletv.clone.R

// SF Pro & SF Pro Rounded extracted directly from Apple TV.apk v3.2.0
val SfProFamily = FontFamily(
    Font(R.font.sf_pro_android_ui, weight = FontWeight.Normal),
    Font(R.font.sf_pro_android_ui, weight = FontWeight.Medium),
    Font(R.font.sf_pro_android_ui, weight = FontWeight.SemiBold),
    Font(R.font.sf_pro_android_ui, weight = FontWeight.Bold),
)

val SfProRoundedFamily = FontFamily(
    Font(R.font.sf_pro_rounded_android_ui, weight = FontWeight.Normal),
    Font(R.font.sf_pro_rounded_android_ui, weight = FontWeight.SemiBold),
)

// Exact color tokens from res/values/colors.xml & res/values-night/colors.xml
private val AppleTvDarkColors = darkColorScheme(
    primary = Color(0xFF0A84FF),
    onPrimary = Color.White,
    background = Color(0xFF000000),
    onBackground = Color.White,
    surface = Color(0xFF1C1C1E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0x99EBEBF5),
    outline = Color(0x26EBEBF5),
)

private val AppleTvLightColors = lightColorScheme(
    primary = Color(0xFF007AFF),
    onPrimary = Color.White,
    background = Color(0xFFFFFFFF),
    onBackground = Color.Black,
    surface = Color(0xFFF2F2F7),
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFE5E5EA),
    onSurfaceVariant = Color(0x993C3C43),
    outline = Color(0x243C3C43),
)

private val AppleTvTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = SfProFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = SfProFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = SfProFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = SfProFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = SfProFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = SfProFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = SfProFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp,
    ),
)

@Composable
fun AppleTVTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) AppleTvDarkColors else AppleTvLightColors,
        typography = AppleTvTypography,
        content = content,
    )
}
