package com.lumen.desktop.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.sp

val NunitoFamily = FontFamily(
	Font(resource = "fonts/Nunito-Regular.ttf", weight = FontWeight.Normal),
	Font(resource = "fonts/Nunito-SemiBold.ttf", weight = FontWeight.SemiBold),
	Font(resource = "fonts/Nunito-Bold.ttf", weight = FontWeight.Bold),
	Font(resource = "fonts/Nunito-ExtraBold.ttf", weight = FontWeight.ExtraBold),
)

val LumenTypography = Typography(
	headlineLarge = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.SemiBold,
		fontSize = 32.sp, lineHeight = 40.sp,
	),
	headlineMedium = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.SemiBold,
		fontSize = 24.sp, lineHeight = 32.sp,
	),
	titleLarge = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.Bold,
		fontSize = 22.sp, lineHeight = 28.sp,
	),
	titleMedium = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.Medium,
		fontSize = 20.sp, lineHeight = 24.sp,
	),
	titleSmall = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.SemiBold,
		fontSize = 16.sp, lineHeight = 20.sp,
	),
	bodyLarge = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.Normal,
		fontSize = 16.sp, lineHeight = 24.sp,
	),
	bodyMedium = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.Normal,
		fontSize = 14.sp, lineHeight = 20.sp,
	),
	bodySmall = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.Normal,
		fontSize = 12.sp, lineHeight = 16.sp,
	),
	labelLarge = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.SemiBold,
		fontSize = 14.sp, lineHeight = 20.sp,
	),
	labelMedium = TextStyle(
		fontFamily = NunitoFamily, fontWeight = FontWeight.SemiBold,
		fontSize = 12.sp, lineHeight = 16.sp,
	),
)
