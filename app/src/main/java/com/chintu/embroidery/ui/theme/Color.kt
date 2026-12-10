package com.chintu.embroidery.ui.theme

import androidx.compose.ui.graphics.Color

data class StudioPalette(
    val bg: Color,
    val surface: Color,
    val surfaceSubtle: Color,
    val primary: Color,
    val primaryHover: Color,
    val primarySoft: Color,
    val primaryText: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val successBg: Color,
    val successText: Color,
    val successBorder: Color,
    val warnBg: Color,
    val warnText: Color,
    val warnBorder: Color,
    val danger: Color,
    val connectedDot: Color,
    val pendingDot: Color
)

val LightStudioPalette = StudioPalette(
    bg = Color(0xFFFFF9FB),
    surface = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFFDF2F6),
    primary = Color(0xFFE83E78),
    primaryHover = Color(0xFFD72F69),
    primarySoft = Color(0x1FE83E78),
    primaryText = Color(0xFFFFFFFF),
    text = Color(0xFF262129),
    muted = Color(0xFF817782),
    border = Color(0xFFF0DFE6),
    successBg = Color(0xFFECFDF5),
    successText = Color(0xFF047857),
    successBorder = Color(0xFFA7F3D0),
    warnBg = Color(0xFFFFFBEB),
    warnText = Color(0xFF92400E),
    warnBorder = Color(0xFFFCD34D),
    danger = Color(0xFFDC2626),
    connectedDot = Color(0xFF10B981),
    pendingDot = Color(0xFFF59E0B)
)

val DarkStudioPalette = StudioPalette(
    bg = Color(0xFF17151A),
    surface = Color(0xFF242129),
    surfaceSubtle = Color(0xFF2E2933),
    primary = Color(0xFFF05A91),
    primaryHover = Color(0xFFE04880),
    primarySoft = Color(0x29F05A91),
    primaryText = Color(0xFFFFFFFF),
    text = Color(0xFFF8F4F6),
    muted = Color(0xFFB8AEB7),
    border = Color(0xFF39323B),
    successBg = Color(0xFF064E3B),
    successText = Color(0xFFA7F3D0),
    successBorder = Color(0xFF059669),
    warnBg = Color(0xFF451A03),
    warnText = Color(0xFFFDE68A),
    warnBorder = Color(0xFFD97706),
    danger = Color(0xFFEF4444),
    connectedDot = Color(0xFF10B981),
    pendingDot = Color(0xFFF59E0B)
)
