package com.akhilesh.vdownloader.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

object Brand {
    val Violet = Color(0xFF8B5CF6)
    val Pink = Color(0xFFFF4D8D)
    val Amber = Color(0xFFFFB020)
    val Cyan = Color(0xFF22D3EE)
    val Green = Color(0xFF34D399)
    val YouTube = Color(0xFFFF2D2D)
    val Bg = Color(0xFF0E0B1F)
    val Surface = Color(0xFF1A1533)
    val SurfaceHigh = Color(0xFF262046)

    val gradient = Brush.linearGradient(listOf(Violet, Pink, Amber))
    val gradientH = Brush.horizontalGradient(listOf(Violet, Pink, Amber))
    val instagram = Brush.linearGradient(listOf(Color(0xFF833AB4), Color(0xFFFD1D1D), Color(0xFFFCB045)))

    /** Colour for a site badge. */
    fun siteColor(site: String): Brush = when {
        site.contains("youtube", true) -> Brush.linearGradient(listOf(YouTube, Color(0xFFB00000)))
        site.contains("instagram", true) -> instagram
        site.contains("twitter", true) || site == "X" -> Brush.linearGradient(listOf(Color(0xFF1D9BF0), Color(0xFF0B5FA0)))
        site.contains("facebook", true) -> Brush.linearGradient(listOf(Color(0xFF1877F2), Color(0xFF0D4FB0)))
        site.contains("tiktok", true) -> Brush.linearGradient(listOf(Cyan, Pink))
        else -> Brush.linearGradient(listOf(Violet, Cyan))
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Brand.Pink, onPrimary = Color.White,
        secondary = Brand.Violet, onSecondary = Color.White,
        tertiary = Brand.Amber, onTertiary = Color.Black,
        background = Brand.Bg, onBackground = Color(0xFFF3F0FF),
        surface = Brand.Surface, onSurface = Color(0xFFF3F0FF),
        surfaceVariant = Brand.SurfaceHigh, onSurfaceVariant = Color(0xFFB9B2D9),
        surfaceContainer = Brand.Surface, surfaceContainerHigh = Brand.SurfaceHigh,
        surfaceContainerHighest = Brand.SurfaceHigh, surfaceContainerLow = Brand.Surface,
        secondaryContainer = Color(0xFF3B2A6E), onSecondaryContainer = Color.White,
        primaryContainer = Color(0xFF5A1A3A), onPrimaryContainer = Color.White,
        error = Color(0xFFFF5A5F), errorContainer = Color(0xFF4A1020), onErrorContainer = Color(0xFFFFD9DC),
        outline = Color(0xFF4A4270),
    )
    val shapes = Shapes(
        small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(26.dp),
    )
    MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
}
