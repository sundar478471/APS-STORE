package com.abiramipaperstores.inventory.ui.theme

import androidx.compose.ui.graphics.Color

val NavyPrimary = Color(0xFF1E3A8A)
val NavySecondary = Color(0xFF2563EB)
val AmberAccent = Color(0xFFD97706)

val BackgroundLight = Color(0xFFF8FAFC)
val SurfaceLight = Color(0xFFFFFFFF)
val TextPrimaryLight = Color(0xFF0F172A)
val TextSecondaryLight = Color(0xFF1E293B)
val TextTertiaryLight = Color(0xFF334155)

val BackgroundDark = Color(0xFF030712)
val SurfaceDark = Color(0xFF111827)
val SurfaceVariantDark = Color(0xFF1F2937)
val TextPrimaryDark = Color(0xFFFFFFFF)
val TextSecondaryDark = Color(0xFFF3F4F6)
val TextTertiaryDark = Color(0xFFE5E7EB)

val ShopBlue = Color(0xFF0284C7)
val GodownGreen = Color(0xFF059669)
val LowStockRed = Color(0xFFDC2626)
val TotalStockPurple = Color(0xFF7C3AED)

data class SemanticColors(
    val backgroundPrimary: Color,
    val backgroundSecondary: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textDisabled: Color,
    val iconPrimary: Color,
    val iconSecondary: Color,
    val border: Color,
    val divider: Color,
    val inputBackground: Color,
    val inputText: Color,
    val inputHint: Color,
    val buttonPrimary: Color,
    val buttonPrimaryText: Color,
    val buttonSecondary: Color,
    val buttonSecondaryText: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val info: Color,
    val selectedBackground: Color,
    val selectedText: Color
)

val LightSemanticColors = SemanticColors(
    backgroundPrimary = Color(0xFFF8FAFC),
    backgroundSecondary = Color(0xFFF1F5F9),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF1E293B),
    textTertiary = Color(0xFF334155),
    textDisabled = Color(0xFF64748B),
    iconPrimary = Color(0xFF0F172A),
    iconSecondary = Color(0xFF1E293B),
    border = Color(0xFF64748B),
    divider = Color(0xFFCBD5E1),
    inputBackground = Color(0xFFFFFFFF),
    inputText = Color(0xFF0F172A),
    inputHint = Color(0xFF334155),
    buttonPrimary = Color(0xFF1E3A8A),
    buttonPrimaryText = Color(0xFFFFFFFF),
    buttonSecondary = Color(0xFFF1F5F9),
    buttonSecondaryText = Color(0xFF1E3A8A),
    success = Color(0xFF047857),
    warning = Color(0xFFB45309),
    error = Color(0xFFB91C1C),
    info = Color(0xFF0369A1),
    selectedBackground = Color(0xFFDBEAFE),
    selectedText = Color(0xFF1E3A8A)
)

val DarkSemanticColors = SemanticColors(
    backgroundPrimary = Color(0xFF030712),
    backgroundSecondary = Color(0xFF111827),
    surface = Color(0xFF111827),
    surfaceElevated = Color(0xFF1F2937),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFF3F4F6),
    textTertiary = Color(0xFFE5E7EB),
    textDisabled = Color(0xFF9CA3AF),
    iconPrimary = Color(0xFFFFFFFF),
    iconSecondary = Color(0xFFF3F4F6),
    border = Color(0xFF6B7280),
    divider = Color(0xFF374151),
    inputBackground = Color(0xFF1F2937),
    inputText = Color(0xFFFFFFFF),
    inputHint = Color(0xFFD1D5DB),
    buttonPrimary = Color(0xFF3B82F6),
    buttonPrimaryText = Color(0xFFFFFFFF),
    buttonSecondary = Color(0xFF1F2937),
    buttonSecondaryText = Color(0xFF93C5FD),
    success = Color(0xFF34D399),
    warning = Color(0xFFFBBF24),
    error = Color(0xFFF87171),
    info = Color(0xFF38BDF8),
    selectedBackground = Color(0xFF1E3A8A),
    selectedText = Color(0xFFFFFFFF)
)
