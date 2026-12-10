package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Core Brand & Industrial Optical Lab Palette
val OpticalCyan = Color(0xFF00C2DF)
val OpticalCyanDark = Color(0xFF007B91)
val OpticalCyanContainerDark = Color(0xFF003B47)
val OpticalCyanContainerLight = Color(0xFFCFF6FC)

val LoomAmber = Color(0xFFF59E0B)
val LoomAmberDark = Color(0xFFB45309)
val LoomAmberContainerDark = Color(0xFF3E2804)
val LoomAmberContainerLight = Color(0xFFFEF3C7)

val SlateNavy950 = Color(0xFF0B1017)
val SlateNavy900 = Color(0xFF121924)
val SlateNavy800 = Color(0xFF1A2332)
val SlateNavy700 = Color(0xFF253145)
val SlateNavy600 = Color(0xFF36455E)

val LoomIvory50 = Color(0xFFF5F7FA)
val LoomIvory100 = Color(0xFFEAEFF5)
val LoomIvory200 = Color(0xFFD9E1EC)

val InkDark = Color(0xFF0F172A)
val InkMutedDark = Color(0xFF475569)
val InkLight = Color(0xFFF1F5F9)
val InkMutedLight = Color(0xFF94A3B8)

val SignalEmerald = Color(0xFF10B981)
val SignalEmeraldDark = Color(0xFF047857)
val SignalCrimson = Color(0xFFEF4444)
val SignalCrimsonDark = Color(0xFFB91C1C)

// Defect Category Semantic Colors
val DefectStainColor = Color(0xFFA855F7)
val DefectDirtColor = Color(0xFFD97706)
val DefectHoleColor = Color(0xFFEF4444)
val DefectTearColor = Color(0xFFF97316)
val DefectWeavingColor = Color(0xFF06B6D4)

@Immutable
data class TexVisionExtendedColors(
    val passGreen: Color,
    val passGreenContainer: Color,
    val warningAmber: Color,
    val warningAmberContainer: Color,
    val criticalRed: Color,
    val criticalRedContainer: Color,
    val stainAccent: Color,
    val dirtAccent: Color,
    val holeAccent: Color,
    val tearAccent: Color,
    val weavingAccent: Color,
    val gridOverlay: Color
)

val DarkTexVisionColors = TexVisionExtendedColors(
    passGreen = SignalEmerald,
    passGreenContainer = Color(0xFF063A2B),
    warningAmber = LoomAmber,
    warningAmberContainer = LoomAmberContainerDark,
    criticalRed = SignalCrimson,
    criticalRedContainer = Color(0xFF451215),
    stainAccent = DefectStainColor,
    dirtAccent = DefectDirtColor,
    holeAccent = DefectHoleColor,
    tearAccent = DefectTearColor,
    weavingAccent = DefectWeavingColor,
    gridOverlay = Color(0x3300C2DF)
)

val LightTexVisionColors = TexVisionExtendedColors(
    passGreen = SignalEmeraldDark,
    passGreenContainer = Color(0xFFD1FAE5),
    warningAmber = LoomAmberDark,
    warningAmberContainer = LoomAmberContainerLight,
    criticalRed = SignalCrimsonDark,
    criticalRedContainer = Color(0xFFFEE2E2),
    stainAccent = Color(0xFF7E22CE),
    dirtAccent = Color(0xFFB45309),
    holeAccent = Color(0xFFDC2626),
    tearAccent = Color(0xFFEA580C),
    weavingAccent = Color(0xFF0E7490),
    gridOverlay = Color(0x26007B91)
)

val LocalTexVisionColors = staticCompositionLocalOf { DarkTexVisionColors }
