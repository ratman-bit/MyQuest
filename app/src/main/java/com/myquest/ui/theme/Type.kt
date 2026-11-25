package com.myquest.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val baseline = Typography()

val ExpressiveTypography = Typography(
    displayLarge = baseline.displayLarge.copy(fontWeight = FontWeight.SemiBold),
    displayMedium = baseline.displayMedium.copy(fontWeight = FontWeight.SemiBold),
    headlineLarge = baseline.headlineLarge.copy(fontWeight = FontWeight.Bold),
    headlineMedium = baseline.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = baseline.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = baseline.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = baseline.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)
