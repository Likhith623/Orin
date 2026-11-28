package com.orin.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

// ── Orin Dark Color Scheme — Obsidian Minimal ────────────────────────────
// Orin is always dark. Dynamic color is intentionally disabled —
// the Obsidian Minimal aesthetic requires exact color fidelity.
private val OrinDarkColorScheme = darkColorScheme(
    primary                = OrinPrimary,
    onPrimary              = OrinOnPrimary,
    primaryContainer       = OrinPrimaryContainer,
    onPrimaryContainer     = OrinOnPrimaryContainer,
    inversePrimary         = OrinInversePrimary,

    secondary              = OrinSecondary,
    onSecondary            = OrinOnSecondary,
    secondaryContainer     = OrinSecondaryContainer,
    onSecondaryContainer   = OrinOnSecondaryContainer,

    tertiary               = OrinTertiary,
    onTertiary             = OrinOnTertiary,
    tertiaryContainer      = OrinTertiaryContainer,
    onTertiaryContainer    = OrinOnTertiaryContainer,

    background             = OrinBackground,
    onBackground           = OrinOnSurface,

    surface                = OrinSurface,
    onSurface              = OrinOnSurface,
    onSurfaceVariant       = OrinOnSurfaceVariant,
    surfaceVariant         = OrinSurfaceVariant,
    inverseSurface         = OrinInverseSurface,
    inverseOnSurface       = OrinInverseOnSurface,

    surfaceTint            = OrinSurfaceTint,

    outline                = OrinOutline,
    outlineVariant         = OrinOutlineVariant,

    error                  = OrinError,
    onError                = OrinOnError,
    errorContainer         = OrinErrorContainer,
    onErrorContainer       = OrinOnErrorContainer,

    // Container hierarchy (used by cards, bottom sheets, etc.)
    surfaceBright          = OrinSurfaceBright,
    surfaceContainerLowest = OrinSurfaceContainerLowest,
    surfaceContainerLow    = OrinSurfaceContainerLow,
    surfaceContainer       = OrinSurfaceContainer,
    surfaceContainerHigh   = OrinSurfaceContainerHigh,
    surfaceContainerHighest= OrinSurfaceContainerHighest,
)

@Composable
fun OrinTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OrinDarkColorScheme,
        typography  = OrinTypography,
        shapes      = OrinShapes,
        content     = content
    )
}