package com.ace.focuslock

import android.graphics.Color as AColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

object C {
    val Bg = Color(0xFF03060E)
    val Bg2 = Color(0xFF060D1B)
    val Card = Color(0xFF081426)
    val Card2 = Color(0xFF0C1D35)
    val Border = Color(0xFF1B3A5F)
    val Emerald = Color(0xFF0EA5E9)
    val Mint = Color(0xFF5EEBFF)
    val Gold = Color(0xFFF5C451)
    val Amber = Color(0xFFF59E0B)
    val Text = Color(0xFFE6F4FF)
    val Muted = Color(0xFF8BA9C9)
    val Dim = Color(0xFF46617F)
    val Danger = Color(0xFFEF4444)
    val Rose = Color(0xFFF43F5E)
    val Blue = Color(0xFF3B82F6)
    val Cyan = Color(0xFF38BDF8)
    val Violet = Color(0xFFA78BFA)
    val Pink = Color(0xFFEC4899)
    val Lime = Color(0xFF84CC16)
    val Ink = Color(0xFF04101C)
    val Ember = Color(0xFFFF7A1A)
    val Frost = Color(0xFFB6E3FF)
    val Serif = FontFamily.Serif
    val Accents = listOf(Emerald, Gold, Cyan, Violet, Pink, Lime, Blue, Amber)

    fun byIdx(i: Int): Color = Accents[((i % Accents.size) + Accents.size) % Accents.size]

    fun hex(h: String): Color = try {
        Color(AColor.parseColor(h))
    } catch (_: Throwable) {
        Emerald
    }

    fun styleColor(style: Int): Color = when (style) {
        1 -> Gold
        2 -> Violet
        3 -> Rose
        4 -> Blue
        5 -> Ember
        else -> Cyan
    }

    fun styleName(style: Int): String = when (style) {
        1 -> "MONARCH"
        2 -> "SHADOW"
        3 -> "CRIMSON"
        4 -> "OCEAN"
        5 -> "EMBER"
        else -> "SYSTEM"
    }

    fun blockBgName(i: Int): String = when (i) {
        1 -> "NEBULA"
        2 -> "EMBER"
        3 -> "FROST"
        else -> "INK"
    }

    fun blockBgColors(i: Int): List<Color> = when (i) {
        1 -> listOf(Color(0xFF1B0B3B), Color(0xFF03060E))
        2 -> listOf(Color(0xFF2E1105), Color(0xFF03060E))
        3 -> listOf(Color(0xFF06283C), Color(0xFF03060E))
        else -> listOf(Color(0xFF050C1A), Color(0xFF03060E))
    }
}
