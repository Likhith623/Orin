package com.orin.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// ── Orin Shape System ─────────────────────────────────────────────────────
// Derived from Stitch "Mercury Presence Indicator" border-radius tokens:
//   DEFAULT = 1rem (16dp) — cards, message bubbles, input fields
//   lg      = 2rem (32dp) — bottom sheets, modals
//   xl      = 3rem (48dp) — FABs, large surfaces
//   full    = pill         — chips, badges, orb avatar

val OrinShapes = Shapes(
    // Chips, small badges, tool-call indicator chips
    extraSmall = RoundedCornerShape(4.dp),
    // Input fields, small buttons
    small      = RoundedCornerShape(8.dp),
    // Message bubbles, conversation cards (1rem from design)
    medium     = RoundedCornerShape(16.dp),
    // Bottom sheets, person-detail panels (2rem from design)
    large      = RoundedCornerShape(24.dp),
    // FAB, large hero surfaces (3rem from design)
    extraLarge = RoundedCornerShape(32.dp),
)
