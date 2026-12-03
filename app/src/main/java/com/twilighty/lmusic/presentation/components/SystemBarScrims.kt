package com.twilighty.lmusic.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Darkens the area behind the status bar so the clock and icons stay readable while
 * content scrolls under them. Dark themes get a black fade; light themes fade from the
 * surface colour, because black would fight the dark status-bar icons.
 */
@Composable
fun StatusBarScrim(modifier: Modifier = Modifier, extraHeight: Dp = 28.dp) {
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val surface = MaterialTheme.colorScheme.surface
    val isDark = surface.red < 0.5f
    val brush = remember(surface, isDark) {
        val top = if (isDark) Color.Black.copy(alpha = 0.72f) else surface.copy(alpha = 0.94f)
        val mid = if (isDark) Color.Black.copy(alpha = 0.38f) else surface.copy(alpha = 0.6f)
        Brush.verticalGradient(0f to top, 0.55f to mid, 1f to Color.Transparent)
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(statusBarHeight + extraHeight)
            .background(brush)
    )
}

/**
 * The coloured fade behind the bottom navigation bar and mini player. [height] covers the
 * bar, the mini player and a lead-in; [visibility] follows the nav bar's show/hide animation.
 * It stops short of opaque so the content still shows around the liquid-glass bar (the bar
 * itself blurs the page content, not this scrim).
 */
@Composable
fun BottomNavScrim(
    height: Dp,
    visibility: Float,
    modifier: Modifier = Modifier,
) {
    if (visibility <= 0.01f || height <= 0.dp) return
    val scheme = MaterialTheme.colorScheme
    val brush = remember(scheme.surface, scheme.primary, scheme.tertiary) {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.3f to scheme.primary.copy(alpha = 0.10f),
            0.55f to scheme.tertiary.copy(alpha = 0.14f),
            0.78f to scheme.surface.copy(alpha = 0.62f),
            1f to scheme.surface.copy(alpha = 0.8f)
        )
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { alpha = visibility }
            .background(brush)
    )
}
