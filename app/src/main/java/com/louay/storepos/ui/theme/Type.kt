package com.louay.storepos.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.louay.storepos.R

/**
 * Design v3 type system — «فخامة هادئة» (Quiet Luxury, spec 2026-10-24).
 *
 * Tajawal is the SINGLE app typeface: the four bundled weights (OFL,
 * res/font) wired as one [FontFamily], consumed by every role below and
 * by every explicit FontWeight at call sites (Compose resolves the
 * closest bundled weight, so SemiBold lands on Bold). Tajawal's digits
 * are Latin — the English-numerals rule survives the font swap untouched.
 *
 * The scale is the spec's Expressive ramp: money gets the display roles
 * (40sp ExtraBold hero figures, 32sp Bold totals), screen titles are
 * LARGE headlines sitting in content (24sp Bold), and the working text
 * settles at 15sp body / 17sp titles / 13sp labels / 12sp captions.
 */
val TajawalFamily = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.Bold),
    Font(R.font.tajawal_extrabold, FontWeight.ExtraBold)
)

val StorePosTypography = Typography(
    // Money display roles: hero figures and totals.
    displayLarge = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 40.sp, lineHeight = 48.sp
    ),
    displayMedium = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Bold,
        fontSize = 32.sp, lineHeight = 40.sp
    ),
    displaySmall = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Bold,
        fontSize = 28.sp, lineHeight = 36.sp
    ),
    // Screen large titles (in-content, never cramped in a top bar).
    headlineLarge = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 32.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 32.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Bold,
        fontSize = 17.sp, lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Medium,
        fontSize = 17.sp, lineHeight = 24.sp
    ),
    titleSmall = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Bold,
        fontSize = 15.sp, lineHeight = 21.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Normal,
        fontSize = 15.sp, lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Normal,
        fontSize = 15.sp, lineHeight = 22.sp
    ),
    bodySmall = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Normal,
        fontSize = 13.sp, lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Medium,
        fontSize = 13.sp, lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Medium,
        fontSize = 13.sp, lineHeight = 18.sp
    ),
    // Caption role.
    labelSmall = TextStyle(
        fontFamily = TajawalFamily, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp
    )
)
