package com.example.cipherchat.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Tailwind & Spec Color Palette
val PrimaryNavy = Color(0xFF00236F)
val PrimaryFixed = Color(0xFFDCE1FF)
val OnPrimaryFixed = Color(0xFF00164E)
val SecondaryIndigo = Color(0xFF4648D4)
val SecondaryFixed = Color(0xFFE1E0FF)
val BackgroundCanvas = Color(0xFFF7F9FB)
val SurfaceWhite = Color(0xFFFFFFFF)
val BorderSubtle = Color(0xFFE2E8F0)
val TextPrimaryDark = Color(0xFF0F172A)
val TextSecondaryMuted = Color(0xFF64748B)
val OnlineGreen = Color(0xFF10B981)
val DangerErrorRed = Color(0xFFBA1A1A)
val VerifiedGoldAdmin = Color(0xFFF59E0B)
val VerifiedBluePremium = Color(0xFF3B82F6)

// Gradients
val TopBottomBarGradient = Brush.linearGradient(
    listOf(PrimaryFixed, BackgroundCanvas, SecondaryFixed)
)

val ChatListCanvasGradient = Brush.linearGradient(
    listOf(Color(0xFFE0E7FF), Color(0xFFFAF5FF), Color(0xFFFCE7F3))
)
