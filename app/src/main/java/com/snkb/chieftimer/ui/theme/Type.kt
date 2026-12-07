package com.snkb.chieftimer.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.snkb.chieftimer.R

/**
 * Authentic Clash of Clans font, bundled as an Open Font License asset in `app/src/main/res/font/lilita_one.ttf`.
 */
val LilitaOne = FontFamily(Font(R.font.lilita_one, FontWeight.Normal))

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun appTypography(family: FontFamily, scale: Float = 1f) = Typography(
    displayLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (57f * scale).sp, lineHeight = (64f * scale).sp),
    displayMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (45f * scale).sp, lineHeight = (52f * scale).sp),
    displaySmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (36f * scale).sp, lineHeight = (44f * scale).sp),
    headlineLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (32f * scale).sp, lineHeight = (40f * scale).sp),
    headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (28f * scale).sp, lineHeight = (36f * scale).sp),
    headlineSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (24f * scale).sp, lineHeight = (32f * scale).sp),
    titleLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (22f * scale).sp, lineHeight = (28f * scale).sp),
    titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (16f * scale).sp, lineHeight = (24f * scale).sp),
    titleSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = (14f * scale).sp, lineHeight = (20f * scale).sp),
)

val Typography = appTypography(LilitaOne)
