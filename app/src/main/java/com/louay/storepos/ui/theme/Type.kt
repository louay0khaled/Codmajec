package com.louay.storepos.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.louay.storepos.R

/**
 * Design v4 type system — «دافئ حرفي» (Warm Artisan, spec 2026-10-24).
 *
 * TWO bundled families split the voice of the app:
 * - [BalooFamily] (Baloo Bhaijaan 2, OFL — SemiBold/Bold/ExtraBold) is the
 *   DISPLAY voice: rounded, friendly, warm. It carries the display roles,
 *   the headlines, titleLarge, ALL money figures, section headers and the
 *   button labels (labelLarge). Its digits are Latin — the
 *   English-numerals rule survives untouched.
 * - [TajawalFamily] (the v3 typeface, four weights) is the TEXT voice:
 *   body copy, the medium/small titles, fields, lists and the small
 *   labels — the quiet working text under Baloo's headlines.
 *
 * The scale is the v3 Expressive ramp (40/32 display, 24/20 headline,
 * 17/15 title, 15/13 body, 13/12 label) with display-role weights shifted
 * one notch up — heroes are ExtraBold now.
 */
val BalooFamily = FontFamily(
    Font(R.font.baloo_semibold, FontWeight.SemiBold),
    Font(R.font.baloo_bold, FontWeight.Bold),
    Font(R.font.baloo_extrabold, FontWeight.ExtraBold)
)

val TajawalFamily = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_medium, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.Bold),
    Font(R.font.tajawal_extrabold, FontWeight.ExtraBold)
)

val StorePosTypography = Typography(
    // Money display roles: hero figures and totals — Baloo, one notch up.
    displayLarge = TextStyle(
        fontFamily = BalooFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 40.sp, lineHeight = 48.sp
    ),
    displayMedium = TextStyle(
        fontFamily = BalooFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp, lineHeight = 40.sp
    ),
    displaySmall = TextStyle(
        fontFamily = BalooFamily, fontWeight = FontWeight.Bold,
        fontSize = 28.sp, lineHeight = 36.sp
    ),
    // Screen large titles (in-content, never cramped in a top bar).
    headlineLarge = TextStyle(
        fontFamily = BalooFamily, fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 32.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = BalooFamily, fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 32.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = BalooFamily, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = BalooFamily, fontWeight = FontWeight.Bold,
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
    // The button-label role — Baloo Bold 17sp (spec §5: the amber pill's voice).
    labelLarge = TextStyle(
        fontFamily = BalooFamily, fontWeight = FontWeight.Bold,
        fontSize = 17.sp, lineHeight = 22.sp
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
