package com.hyperchart.dev.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperchart.dev.ui.AppTab
import com.hyperchart.dev.ui.theme.LocalHyperChartColors
import com.hyperchart.dev.ui.theme.MotionTokens
import com.hyperchart.dev.ui.theme.rememberReducedMotion

/**
 * Pixel-locked top scrolling header shared by Watchlist, Explore, Scripts, and Settings.
 * Fixed 36.dp row height + 22.sp Bold title + 12.dp top / 6.dp bottom padding guarantees
 * all 4 tab headings sit at the exact same pixel height regardless of trailing buttons.
 */
@Composable
fun TabScrollingHeader(
    title: String,
    trailing: @Composable () -> Unit = {}
) {
    val colors = LocalHyperChartColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
            .height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.3).sp,
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Box(
            modifier = Modifier.height(36.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            trailing()
        }
    }
}

/**
 * Pixel-locked 36.dp horizontal filter/action pill bar shared beneath TabScrollingHeader
 * across Watchlist, Explore, Scripts, and Settings so content below starts at the exact same Y.
 */
@Composable
fun TabPillBarRow(
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp)
            .height(36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

/**
 * Unified 36.dp height filter/category pill matching Settings & Explore tabs identically.
 */
@Composable
fun TabFilterPill(
    label: String,
    selected: Boolean,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.surfaceElevated else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, colors.border) else null,
        modifier = Modifier.height(36.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) colors.textPrimary else colors.textMuted,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SymbolBadge(
    text: String,
    colorHex: Long,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val label = text.ifBlank { "?" }.take(3)
    val fontSize = when {
        size <= 26.dp -> 9.sp
        label.length >= 3 -> 10.sp
        else -> 12.sp
    }
    Box(
        modifier = modifier
            .size(size)
            .background(Color(colorHex), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * GPU-cached sparkline using drawWithCache so Path & Brush objects are built ONCE
 * and replayed with zero allocations during 120Hz LazyColumn / LazyRow flings.
 */
@Composable
fun MiniSparkline(
    points: List<Double>,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalHyperChartColors.current
    val strokeColor = if (isPositive) colors.bullish else colors.bearish
    Spacer(
        modifier = modifier.drawWithCache {
            val data = if (points.size >= 2) points else listOf(10.0, 10.2, 9.9, 10.4, 10.1, if (isPositive) 10.8 else 9.6)
            val minV = data.min()
            val maxV = data.max()
            val range = (maxV - minV).coerceAtLeast(1e-6)
            val stepX = size.width / (data.size - 1).coerceAtLeast(1)

            val line = Path()
            val fill = Path()
            data.forEachIndexed { i, v ->
                val x = i * stepX
                val y = (size.height * (1.0 - (v - minV) / range)).toFloat().coerceIn(2f, size.height - 2f)
                if (i == 0) {
                    line.moveTo(x, y)
                    fill.moveTo(x, size.height)
                    fill.lineTo(x, y)
                } else {
                    line.lineTo(x, y)
                    fill.lineTo(x, y)
                }
            }
            fill.lineTo(size.width, size.height)
            fill.close()

            val fillBrush = Brush.verticalGradient(
                colors = listOf(strokeColor.copy(alpha = 0.28f), strokeColor.copy(alpha = 0.0f)),
                startY = 0f,
                endY = size.height
            )
            val strokeStyle = Stroke(width = 1.8.dp.toPx())

            onDrawBehind {
                drawPath(fill, brush = fillBrush)
                drawPath(line, color = strokeColor, style = strokeStyle)
            }
        }
    )
}

/**
 * TradingView's signature split floating pill navigation bar (Screenshots 3 & 4):
 * Left pill = 4 tabs (Watchlist, Explore, Scripts, Settings)
 * Right detached circular FAB = Jump to Full-Screen Chart
 */
@Composable
fun FloatingSplitBottomBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    onOpenChart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHyperChartColors.current
    val reducedMotion = rememberReducedMotion()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = colors.floatingPillBg,
            border = BorderStroke(1.dp, colors.floatingPillBorder),
            shadowElevation = 10.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomPillItem(Icons.Outlined.BookmarkBorder, "Watchlist", activeTab == AppTab.WATCHLIST, reducedMotion) {
                    onSelectTab(AppTab.WATCHLIST)
                }
                BottomPillItem(Icons.Outlined.Explore, "Explore", activeTab == AppTab.EXPLORE, reducedMotion) {
                    onSelectTab(AppTab.EXPLORE)
                }
                BottomPillItem(Icons.Outlined.Code, "Scripts", activeTab == AppTab.SCRIPTS, reducedMotion) {
                    onSelectTab(AppTab.SCRIPTS)
                }
                BottomPillItem(Icons.Outlined.Menu, "Settings", activeTab == AppTab.SETTINGS, reducedMotion) {
                    onSelectTab(AppTab.SETTINGS)
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        // Detached circular Chart FAB (Screenshot 3 & 4)
        Surface(
            onClick = onOpenChart,
            shape = CircleShape,
            color = colors.floatingPillBg,
            border = BorderStroke(1.dp, colors.floatingPillBorder),
            shadowElevation = 10.dp,
            modifier = Modifier.size(54.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.CandlestickChart,
                    contentDescription = "Open Chart",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun BottomPillItem(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    val bg by animateColorAsState(
        targetValue = if (selected) colors.surfaceCard else Color.Transparent,
        animationSpec = MotionTokens.smoothTween(MotionTokens.TAB_SLIDE_MS, reducedMotion),
        label = "navPillBg"
    )
    val tint by animateColorAsState(
        targetValue = if (selected) colors.textPrimary else colors.textMuted,
        animationSpec = MotionTokens.smoothTween(MotionTokens.TAB_SLIDE_MS, reducedMotion),
        label = "navPillTint"
    )
    Box(
        modifier = Modifier
            .size(width = 50.dp, height = 42.dp)
            .background(bg, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(22.dp))
    }
}
