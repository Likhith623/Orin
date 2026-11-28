package com.orin.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.orin.app.R

// ── Google Fonts provider for Hanken Grotesk ──────────────────────────────
private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage   = "com.google.android.gms",
    certificates      = R.array.com_google_android_gms_fonts_certs
)

private val HankenGroteskFont = GoogleFont("Hanken Grotesk")

val HankenGrotesk = FontFamily(
    Font(googleFont = HankenGroteskFont, fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = HankenGroteskFont, fontProvider = provider, weight = FontWeight.Medium),
    Font(googleFont = HankenGroteskFont, fontProvider = provider, weight = FontWeight.SemiBold),
)

// ── Orin Typography — matches Stitch "Mercury Presence Indicator" ─────────
//
//  display-lg        64sp  W600  lH 1.1  lS -0.04em
//  display-lg-mobile 40sp  W600  lH 1.1  lS -0.02em
//  headline-md       32sp  W500  lH 1.2  lS -0.02em
//  headline-sm       24sp  W500  lH 1.3  lS -0.01em
//  body-md           16sp  W400  lH 1.6  lS  0.02em
//  label-md          14sp  W500  lH 1.0  lS  0.05em
//  label-sm          12sp  W500  lH 1.0  lS  0.08em

val OrinTypography = Typography(
    // Maps to Stitch "display-lg-mobile" — used for headline on Home / Chat top bar
    displayLarge = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.SemiBold,
        fontSize     = 40.sp,
        lineHeight   = 44.sp,
        letterSpacing = (-0.02).em
    ),
    // Maps to Stitch "headline-md"
    headlineLarge = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Medium,
        fontSize     = 32.sp,
        lineHeight   = 38.4.sp,
        letterSpacing = (-0.02).em
    ),
    // Maps to Stitch "headline-sm"
    headlineMedium = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Medium,
        fontSize     = 24.sp,
        lineHeight   = 31.2.sp,
        letterSpacing = (-0.01).em
    ),
    headlineSmall = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Medium,
        fontSize     = 20.sp,
        lineHeight   = 26.sp,
        letterSpacing = (-0.01).em
    ),
    // Body
    bodyLarge = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Normal,
        fontSize     = 16.sp,
        lineHeight   = 25.6.sp,
        letterSpacing = 0.02.em
    ),
    bodyMedium = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Normal,
        fontSize     = 14.sp,
        lineHeight   = 22.4.sp,
        letterSpacing = 0.01.em
    ),
    bodySmall = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Normal,
        fontSize     = 12.sp,
        lineHeight   = 18.sp,
        letterSpacing = 0.em
    ),
    // Labels — maps to Stitch "label-md"
    labelLarge = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Medium,
        fontSize     = 14.sp,
        lineHeight   = 14.sp,
        letterSpacing = 0.05.em
    ),
    // Maps to Stitch "label-sm"
    labelMedium = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Medium,
        fontSize     = 12.sp,
        lineHeight   = 12.sp,
        letterSpacing = 0.08.em
    ),
    labelSmall = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Medium,
        fontSize     = 10.sp,
        lineHeight   = 10.sp,
        letterSpacing = 0.1.em
    ),
    // Title styles
    titleLarge = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Medium,
        fontSize     = 22.sp,
        lineHeight   = 28.sp,
        letterSpacing = (-0.01).em
    ),
    titleMedium = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Medium,
        fontSize     = 16.sp,
        lineHeight   = 24.sp,
        letterSpacing = 0.01.em
    ),
    titleSmall = TextStyle(
        fontFamily   = HankenGrotesk,
        fontWeight   = FontWeight.Medium,
        fontSize     = 14.sp,
        lineHeight   = 20.sp,
        letterSpacing = 0.01.em
    ),
)