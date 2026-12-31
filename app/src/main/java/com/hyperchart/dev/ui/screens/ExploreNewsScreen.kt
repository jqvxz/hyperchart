package com.hyperchart.dev.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperchart.dev.data.remote.DefaultInstrumentCatalog
import com.hyperchart.dev.domain.model.AssetClass
import com.hyperchart.dev.domain.model.CurrencyConverter
import com.hyperchart.dev.domain.model.DisplayCurrency
import com.hyperchart.dev.domain.model.InstrumentQuote
import com.hyperchart.dev.domain.model.NewsArticle
import com.hyperchart.dev.ui.chart.ChartMath
import com.hyperchart.dev.ui.components.MiniSparkline
import com.hyperchart.dev.ui.components.SymbolBadge
import com.hyperchart.dev.ui.components.TabFilterPill
import com.hyperchart.dev.ui.components.TabPillBarRow
import com.hyperchart.dev.ui.components.TabScrollingHeader
import com.hyperchart.dev.ui.theme.LocalHyperChartColors
import com.hyperchart.dev.ui.theme.tabular
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Explore / Market Overview & Top Stories News Feed replicating Reference Screenshot 4.
 */
@Composable
fun ExploreNewsScreen(
    quotesMap: Map<String, InstrumentQuote>,
    news: List<NewsArticle>,
    displayCurrency: DisplayCurrency = DisplayCurrency.NATIVE,
    fxRates: Map<String, Double> = CurrencyConverter.defaultUsdRates,
    onOpenSearch: () -> Unit = {},
    onOpenSymbol: (String) -> Unit,
    onRefreshNews: (String) -> Unit
) {
    val colors = LocalHyperChartColors.current
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf<AssetClass?>(null) }

    val allQuotes = remember(quotesMap) {
        DefaultInstrumentCatalog.all().map { base -> quotesMap[base.symbol] ?: base }
    }
    val sparkCards = remember(allQuotes, selectedCategory) {
        val list = if (selectedCategory == null) {
            allQuotes.filter { it.assetClass == AssetClass.INDICES || it.symbol in listOf("BTC-USD", "EURUSD=X") }
        } else {
            allQuotes.filter { it.assetClass == selectedCategory }
        }
        list.ifEmpty { allQuotes.take(6) }
    }
    val gainers = remember(allQuotes) { allQuotes.sortedByDescending { it.changePercent }.take(6) }
    val losers = remember(allQuotes) { allQuotes.sortedBy { it.changePercent }.take(6) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        // Unified scrolling header matching all tabs
        item(key = "top_header", contentType = "top_header") {
            TabScrollingHeader(
                title = "Explore",
                trailing = {
                    IconButton(onClick = onOpenSearch, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Search, contentDescription = "Search markets", tint = colors.textPrimary)
                    }
                }
            )
        }

        // Horizontal Category Chips (locked 36.dp height matching Settings, Watchlist & Scripts)
        item(key = "top_pills", contentType = "top_pills") {
            TabPillBarRow {
                TabFilterPill("Overview", selectedCategory == null) {
                    selectedCategory = null
                    onRefreshNews("stock market finance")
                }
                listOf(AssetClass.STOCKS, AssetClass.ETFS, AssetClass.CRYPTO, AssetClass.FUTURES, AssetClass.FOREX).forEach { ac ->
                    TabFilterPill(ac.displayName, selectedCategory == ac) {
                        selectedCategory = ac
                        onRefreshNews("${ac.displayName} market news")
                    }
                }
            }
        }

        // 2-Row Horizontal Sparkline Grid (matching Screenshot 4: S&P 500, Dow 30, Nasdaq, US 2000)
        item(key = "spark_grid", contentType = "spark_grid") {
            val topRow = sparkCards.filterIndexed { i, _ -> i % 2 == 0 }
            val bottomRow = sparkCards.filterIndexed { i, _ -> i % 2 == 1 }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(topRow, key = { it.symbol }, contentType = { "spark_card" }) { q ->
                        SparklineMarketCard(q, displayCurrency, fxRates) { onOpenSymbol(q.symbol) }
                    }
                }
                if (bottomRow.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(bottomRow, key = { it.symbol }, contentType = { "spark_card" }) { q ->
                            SparklineMarketCard(q, displayCurrency, fxRates) { onOpenSymbol(q.symbol) }
                        }
                    }
                }
            }
        }

        // Top Stories News Section (Screenshot 4)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 22.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Top Stories",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = { onRefreshNews(selectedCategory?.displayName ?: "stock market finance") }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh news", tint = colors.textMuted, modifier = Modifier.size(20.dp))
                }
            }
        }

        if (news.isEmpty()) {
            item {
                Text(
                    text = "Fetching live market headlines...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        } else {
            itemsIndexed(news.take(10), key = { idx, it -> "${idx}_${it.id}" }, contentType = { _, _ -> "news_row" }) { _, article ->
                NewsStoryRow(article = article) {
                    if (article.link.startsWith("http")) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.link)))
                        }
                    } else if (article.relatedSymbols.isNotEmpty()) {
                        onOpenSymbol(article.relatedSymbols.first())
                    }
                }
                HorizontalDivider(
                    color = colors.border.copy(alpha = 0.35f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // Market Movers (Gainers & Losers)
        item {
            Text(
                text = "Top Gainers",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(gainers, key = { "g_${it.symbol}" }, contentType = { "mover_card" }) { q ->
                    MoverCard(q, displayCurrency, fxRates) { onOpenSymbol(q.symbol) }
                }
            }
        }

        item {
            Text(
                text = "Top Losers",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(losers, key = { "l_${it.symbol}" }, contentType = { "mover_card" }) { q ->
                    MoverCard(q, displayCurrency, fxRates) { onOpenSymbol(q.symbol) }
                }
            }
        }
    }
}

@Composable
private fun CategoryPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalHyperChartColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.surfaceElevated else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, colors.border) else null
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) colors.textPrimary else colors.textMuted,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun SparklineMarketCard(
    quote: InstrumentQuote,
    displayCurrency: DisplayCurrency,
    fxRates: Map<String, Double>,
    onClick: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    val mult = CurrencyConverter.multiplier(quote.currency, quote.assetClass, displayCurrency, fxRates)
    val prefix = CurrencyConverter.prefixFor(displayCurrency, quote.assetClass)
    val isUp = quote.changePercent >= 0.0
    val deltaColor = if (isUp) colors.bullish else colors.bearish
    val sign = if (isUp) "+" else ""

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.width(156.dp).height(142.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SymbolBadge(quote.badgeText.ifBlank { quote.displaySymbol }, quote.badgeColorHex, size = 22.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = quote.displaySymbol,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column {
                Text(
                    text = "$prefix${ChartMath.formatPrice(quote.price * mult)}",
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "$sign${"%.2f".format(quote.changePercent)}% today",
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = deltaColor,
                    fontSize = 11.sp
                )
            }
            MiniSparkline(
                points = quote.sparkline,
                isPositive = isUp,
                modifier = Modifier.fillMaxWidth().height(38.dp)
            )
        }
    }
}

private val NEWS_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm · MMM dd")

@Composable
private fun NewsStoryRow(article: NewsArticle, onClick: () -> Unit) {
    val colors = LocalHyperChartColors.current
    val timeText = remember(article.publishedAtMs) {
        NEWS_TIME_FMT.format(Instant.ofEpochMilli(article.publishedAtMs).atZone(ZoneId.systemDefault()))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SymbolBadge(article.badgeText, article.badgeColorHex, size = 20.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$timeText · ${article.publisher}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = article.title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            fontWeight = FontWeight.Medium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MoverCard(
    quote: InstrumentQuote,
    displayCurrency: DisplayCurrency,
    fxRates: Map<String, Double>,
    onClick: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    val mult = CurrencyConverter.multiplier(quote.currency, quote.assetClass, displayCurrency, fxRates)
    val prefix = CurrencyConverter.prefixFor(displayCurrency, quote.assetClass)
    val isUp = quote.changePercent >= 0.0
    val deltaColor = if (isUp) colors.bullish else colors.bearish
    val sign = if (isUp) "+" else ""

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceCard,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.width(134.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SymbolBadge(quote.badgeText.ifBlank { quote.displaySymbol }, quote.badgeColorHex, size = 22.dp)
                Spacer(Modifier.width(6.dp))
                Text(quote.displaySymbol, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            Text("$prefix${ChartMath.formatPrice(quote.price * mult)}", style = MaterialTheme.typography.bodyMedium.tabular(), color = colors.textPrimary)
            Text("$sign${"%.2f".format(quote.changePercent)}%", style = MaterialTheme.typography.labelMedium.tabular(), color = deltaColor)
        }
    }
}
