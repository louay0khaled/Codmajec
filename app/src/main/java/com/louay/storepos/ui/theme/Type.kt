package com.louay.storepos.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.louay.storepos.R

/**
 * Type system — Thmanyah Serif Display ONLY (1.4-dev.4).
 *
 * The owner's standing rule («لا أريد أي استخدام لخطوط أخرى، أريد فقط
 * خطوط ثمانية») enters the app in this round: the previous two bundled
 * families — Baloo Bhaijaan 2 (the display voice) and Tajawal (the text
 * voice) — are retired, and EVERY role below speaks Thmanyah Serif
 * Display. The font binaries are the owner's own OTFs, materialized at
 * build time from app/fonts-b64 (see app/build.gradle.kts), so
 * R.font.thmanyah_serif_* resolve like any bundled font.
 *
 * Weight mapping against the four real files (Light/Regular/Medium/
 * Black): Bold, Black and ExtraBold all resolve to the real Black
 * file — emphasis NEVER comes from synthetic (faux) bold; SemiBold
 * rides the Medium file. The v4 scale itself (40/32 display, 24/20
 * headline, 17/15 title, 15/13 body, 13/12 label) is unchanged, and
 * the family's Latin digits keep the English-numerals rule intact.
 *
 * [BalooFamily] and [TajawalFamily] remain as names ONLY, aliased to
 * [ThmanyahFamily]: dozens of call sites pin `.copy(fontFamily =
 * BalooFamily)` for emphasis, and aliasing unifies every one of them
 * onto Thmanyah without touching those files.
 */
val ThmanyahFamily = FontFamily(
    Font(R.font.thmanyah_serif_light, FontWeight.Light),
    Font(R.font.thmanyah_serif_regular, FontWeight.Normal),
    Font(R.font.thmanyah_serif_medium, FontWeight.Medium),
    Font(R.font.thmanyah_serif_medium, FontWeight.SemiBold),
    Font(R.font.thmanyah_serif_black, FontWeight.Bold),
    Font(R.font.thmanyah_serif_black, FontWeight.ExtraBold),
    Font(R.font.thmanyah_serif_black, FontWeight.Black)
)

/** Retired display voice (Baloo Bhaijaan 2) — now an alias of [ThmanyahFamily]. */
val BalooFamily: FontFamily = ThmanyahFamily

/** Retired text voice (Tajawal) — now an alias of [ThmanyahFamily]. */
val TajawalFamily: FontFamily = ThmanyahFamily

val StorePosTypography = Typography(
    // Money display roles: hero figures and totals — one notch up.
    displayLarge = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 40.sp, lineHeight = 48.sp
    ),
    displayMedium = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp, lineHeight = 40.sp
    ),
    displaySmall = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Bold,
        fontSize = 28.sp, lineHeight = 36.sp
    ),
    // Screen large titles (in-content, never cramped in a top bar).
    headlineLarge = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 32.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 32.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Bold,
        fontSize = 17.sp, lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Medium,
        fontSize = 17.sp, lineHeight = 24.sp
    ),
    titleSmall = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Bold,
        fontSize = 15.sp, lineHeight = 21.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Normal,
        fontSize = 15.sp, lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Normal,
        fontSize = 15.sp, lineHeight = 22.sp
    ),
    bodySmall = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Normal,
        fontSize = 13.sp, lineHeight = 19.sp
    ),
    // The button-label role — the amber pill's voice.
    labelLarge = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Bold,
        fontSize = 17.sp, lineHeight = 22.sp
    ),
    labelMedium = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Medium,
        fontSize = 13.sp, lineHeight = 18.sp
    ),
    // Caption role.
    labelSmall = TextStyle(
        fontFamily = ThmanyahFamily, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp
    )
)
