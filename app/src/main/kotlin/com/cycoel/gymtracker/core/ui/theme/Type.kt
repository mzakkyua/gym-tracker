package com.cycoel.gymtracker.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ─────────────────────────────────────────────────────────────────────────────
// Typography — sourced from docs/design/TOKENS.md
//
// Font: Inter
// Scale: Display 32 | Headline 24 | Title 18 | Body 14 | Label 12 | Caption 11
//
// NOTE: Inter is not bundled with Android by default.
// Add Inter font files under app/src/main/res/font/ before first run.
// Until fonts are added, the system default sans-serif is used as fallback
// (defined via fontFamily = FontFamily.SansSerif below).
//
// To add Inter (Milestone 7 / Polish):
//   1. Download Inter from https://fonts.google.com/specimen/Inter
//   2. Place inter_regular.ttf, inter_medium.ttf, inter_semibold.ttf,
//      inter_bold.ttf in app/src/main/res/font/
//   3. Replace FontFamily.SansSerif with the FontFamily definition below.
// ─────────────────────────────────────────────────────────────────────────────

// Uncomment when Inter font files are available in res/font/:
// val InterFontFamily = FontFamily(
//     Font(R.font.inter_regular,  FontWeight.Normal),
//     Font(R.font.inter_medium,   FontWeight.Medium),
//     Font(R.font.inter_semibold, FontWeight.SemiBold),
//     Font(R.font.inter_bold,     FontWeight.Bold),
// )

private val AppFontFamily = FontFamily.SansSerif // Replace with InterFontFamily after font files added.

val GymTrackerTypography = Typography(
    // Display — 32sp — used for large hero numbers (e.g., dashboard stats)
    displayLarge = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.25).sp,
    ),
    // Headline — 24sp — section headers, screen titles
    headlineMedium = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp,
    ),
    // Title — 18sp — card titles, list item primaries
    titleLarge = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp,
    ),
    // Body — 14sp — primary reading text
    bodyLarge = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.15.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp,
    ),
    // Label — 12sp — chip labels, secondary metadata
    labelLarge = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
    // Caption — 11sp — timestamps, footnotes
    labelSmall = TextStyle(
        fontFamily = AppFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp,
    ),
)
