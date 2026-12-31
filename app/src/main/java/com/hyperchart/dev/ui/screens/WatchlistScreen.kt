package com.hyperchart.dev.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperchart.dev.data.local.WatchlistEntity
import com.hyperchart.dev.data.local.WatchlistItemEntity
import com.hyperchart.dev.domain.model.AssetClass
import com.hyperchart.dev.domain.model.CurrencyConverter
import com.hyperchart.dev.domain.model.DisplayCurrency
import com.hyperchart.dev.domain.model.InstrumentQuote
import com.hyperchart.dev.ui.chart.ChartMath
import com.hyperchart.dev.ui.components.SymbolBadge
import com.hyperchart.dev.ui.components.TabFilterPill
import com.hyperchart.dev.ui.components.TabPillBarRow
import com.hyperchart.dev.ui.components.TabScrollingHeader
import com.hyperchart.dev.ui.theme.LocalHyperChartColors
import com.hyperchart.dev.ui.theme.tabular

/**
 * Categorized Watchlist screen using a unified scrolling LazyColumn header
 * so the top bar and filter pills scroll smoothly with the content.
 */
@Composable
fun WatchlistScreen(
    watchlists: List<WatchlistEntity>,
    activeWatchlistId: Long,
    items: List<WatchlistItemEntity>,
    quotesMap: Map<String, InstrumentQuote>,
    flaggedOnly: Boolean,
    compactRows: Boolean = false,
    displayCurrency: DisplayCurrency = DisplayCurrency.NATIVE,
    fxRates: Map<String, Double> = CurrencyConverter.defaultUsdRates,
    onSelectWatchlist: (Long) -> Unit,
    onCreateWatchlist: (String) -> Unit,
    onToggleFlaggedOnly: () -> Unit,
    onToggleItemFlag: (Long) -> Unit,
    onRemoveItem: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSymbol: (String) -> Unit
) {
    val colors = LocalHyperChartColors.current
    var showAddListDialog by remember { mutableStateOf(false) }
    var newListName by remember { mutableStateOf("") }
    val collapsedSections = remember { mutableStateMapOf<AssetClass, Boolean>() }

    val filteredItems = remember(items, flaggedOnly) {
        if (flaggedOnly) items.filter { it.isFlagged } else items
    }

    val grouped = remember(filteredItems) {
        AssetClass.entries.mapNotNull { ac ->
            val list = filteredItems.filter { it.assetClass == ac.name }
            if (list.isEmpty()) null else ac to list
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        // Unified scrolling header (scrolls with content, matching Explore tab)
        item(key = "top_header", contentType = "top_header") {
            TabScrollingHeader(
                title = "Watchlist",
                trailing = {
                    IconButton(onClick = onOpenSearch, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Search, contentDescription = "Search symbols", tint = colors.textPrimary)
                    }
                }
            )
        }

        // Unified horizontal pill bar (locked 36.dp height matching Settings, Explore & Scripts)
        item(key = "top_pills", contentType = "top_pills") {
            TabPillBarRow {
                Surface(
                    onClick = onToggleFlaggedOnly,
                    shape = RoundedCornerShape(12.dp),
                    color = if (flaggedOnly) colors.bearishSubtle else colors.surfaceCard,
                    border = if (flaggedOnly) BorderStroke(1.dp, colors.bearish) else null,
                    modifier = Modifier.height(36.dp)
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (flaggedOnly) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = "Flagged filter",
                            tint = if (flaggedOnly) colors.bearish else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                watchlists.forEach { wl ->
                    TabFilterPill(
                        label = wl.name,
                        selected = wl.id == activeWatchlistId,
                        onClick = { onSelectWatchlist(wl.id) }
                    )
                }

                Surface(
                    onClick = { newListName = ""; showAddListDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceCard,
                    modifier = Modifier.height(36.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add list", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                    }
                }
            }
        }

        if (grouped.isEmpty()) {
            item(key = "empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("No instruments in this list", style = MaterialTheme.typography.titleMedium, color = colors.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onOpenSearch) {
                        Text("+ Search & Add Symbols", color = colors.accent)
                    }
                }
            }
        } else {
            grouped.forEach { (assetClass, list) ->
                val isCollapsed = collapsedSections[assetClass] == true
                item(key = "header_${assetClass.name}", contentType = "section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { collapsedSections[assetClass] = !isCollapsed }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isCollapsed) Icons.AutoMirrored.Outlined.KeyboardArrowRight else Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = assetClass.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                if (!isCollapsed) {
                    items(
                        items = list,
                        key = { "${it.id}_${it.symbol}" },
                        contentType = { "watchlist_row" }
                    ) { item ->
                        val quote = quotesMap[item.symbol]
                        WatchlistRow(
                            item = item,
                            quote = quote,
                            compact = compactRows,
                            displayCurrency = displayCurrency,
                            fxRates = fxRates,
                            onClick = { onOpenSymbol(item.symbol) },
                            onToggleFlag = { onToggleItemFlag(item.id) },
                            onRemove = { onRemoveItem(item.symbol) }
                        )
                        HorizontalDivider(
                            color = colors.border.copy(alpha = 0.4f),
                            modifier = Modifier.padding(start = 66.dp, end = 16.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAddListDialog) {
        AlertDialog(
            onDismissRequest = { showAddListDialog = false },
            title = { Text("New Watchlist") },
            text = {
                OutlinedTextField(
                    value = newListName,
                    onValueChange = { newListName = it },
                    placeholder = { Text("e.g. Tech Growth, Crypto") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateWatchlist(newListName)
                    showAddListDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showAddListDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun WatchlistRow(
    item: WatchlistItemEntity,
    quote: InstrumentQuote?,
    compact: Boolean,
    displayCurrency: DisplayCurrency,
    fxRates: Map<String, Double>,
    onClick: () -> Unit,
    onToggleFlag: () -> Unit,
    onRemove: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    val ac = quote?.assetClass ?: runCatching { AssetClass.valueOf(item.assetClass) }.getOrDefault(AssetClass.STOCKS)
    val mult = CurrencyConverter.multiplier(quote?.currency ?: "USD", ac, displayCurrency, fxRates)
    val prefix = CurrencyConverter.prefixFor(displayCurrency, ac)
    val price = (quote?.price ?: 0.0) * mult
    val change = (quote?.change ?: 0.0) * mult
    val pct = quote?.changePercent ?: 0.0
    val isUp = change >= 0.0
    val deltaColor = if (isUp) colors.bullish else colors.bearish
    val sign = if (isUp) "+" else ""
    val vPad = if (compact) 7.dp else 11.dp
    val badgeSize = if (compact) 32.dp else 38.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = vPad),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.clickable(onClick = onToggleFlag)) {
            SymbolBadge(
                text = item.badgeText.ifBlank { item.displaySymbol },
                colorHex = item.badgeColorHex,
                size = badgeSize
            )
            if (item.isFlagged) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(10.dp)
                        .background(colors.bearish, CircleShape)
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.displaySymbol,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                if (quote?.isDelayed == true) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "D",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.warning,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (!compact) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (price > 0) "$prefix${ChartMath.formatPrice(price)}" else "—",
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = colors.textPrimary,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "$sign$prefix${ChartMath.formatPrice(change)}  $sign${"%.2f".format(pct)}%",
                style = MaterialTheme.typography.bodyMedium.tabular(),
                color = deltaColor,
                fontSize = 12.sp
            )
        }

        IconButton(onClick = onRemove, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = "Toggle Watchlist Star",
                tint = colors.warning,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
