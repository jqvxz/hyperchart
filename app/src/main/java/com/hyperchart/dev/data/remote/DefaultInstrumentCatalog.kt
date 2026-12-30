package com.hyperchart.dev.data.remote

import com.hyperchart.dev.domain.model.AssetClass
import com.hyperchart.dev.domain.model.InstrumentQuote
import com.hyperchart.dev.domain.model.SearchSortBy
import java.util.Locale

/**
 * Curated multi-asset catalog with real ISIN & CUSIP codes for instant search,
 * default watchlists, and offline resilience.
 */
object DefaultInstrumentCatalog {
    private val items: List<InstrumentQuote> = listOf(
        // Indices
        InstrumentQuote("^DJI", "DJI", "Dow Jones Industrial Average", AssetClass.INDICES, "DJI", "USD", 43280.15, -26.00, -0.06, volume = 312_000_000, badgeText = "30", badgeColorHex = 0xFF0095D9, isDelayed = true),
        InstrumentQuote("DX-Y.NYB", "DXY", "U.S. Dollar Currency Index", AssetClass.INDICES, "ICE", "USD", 106.92, 0.15, 0.14, volume = 18_500_000, badgeText = "$", badgeColorHex = 0xFF089981),
        InstrumentQuote("^NDX", "NDQ", "US 100 Index (Nasdaq 100)", AssetClass.INDICES, "NASDAQ", "USD", 21450.70, -118.40, -0.55, volume = 520_000_000, badgeText = "100", badgeColorHex = 0xFF0088CC, isDelayed = true),
        InstrumentQuote("^GSPC", "SPX", "S&P 500 Index", AssetClass.INDICES, "SNP", "USD", 5985.40, -20.55, -0.34, volume = 2_400_000_000, badgeText = "500", badgeColorHex = 0xFFD92B4B, isDelayed = true),
        InstrumentQuote("^VIX", "VIX", "CBOE Volatility Index", AssetClass.INDICES, "CBOE", "USD", 15.68, 0.13, 0.84, volume = 45_000_000, badgeText = "VIX", badgeColorHex = 0xFF2E9E3A, isDelayed = true),
        InstrumentQuote("^RUT", "RUT", "US 2000 Small Cap Index", AssetClass.INDICES, "RUSSELL", "USD", 2291.80, 3.20, 0.14, volume = 340_000_000, badgeText = "2K", badgeColorHex = 0xFF9C27B0, isDelayed = true),

        // Stocks (with real ISIN & CUSIP)
        InstrumentQuote("AAPL", "AAPL", "Apple Inc.", AssetClass.STOCKS, "NASDAQ", "USD", 243.40, -0.36, -0.15, volume = 48_200_000, marketCap = 3_680_000_000_000L, isin = "US0378331005", cusip = "037833100", badgeText = "AA", badgeColorHex = 0xFF3A3D45),
        InstrumentQuote("MSFT", "MSFT", "Microsoft Corporation", AssetClass.STOCKS, "NASDAQ", "USD", 436.12, 3.25, 0.75, volume = 21_400_000, marketCap = 3_240_000_000_000L, isin = "US5949181045", cusip = "594918104", badgeText = "MS", badgeColorHex = 0xFF0078D4),
        InstrumentQuote("NVDA", "NVDA", "NVIDIA Corporation", AssetClass.STOCKS, "NASDAQ", "USD", 138.60, 4.12, 3.06, volume = 215_000_000, marketCap = 3_390_000_000_000L, isin = "US67066G1040", cusip = "67066G104", badgeText = "NV", badgeColorHex = 0xFF76B900),
        InstrumentQuote("GOOGL", "GOOGL", "Alphabet Inc.", AssetClass.STOCKS, "NASDAQ", "USD", 191.24, -2.95, -1.52, volume = 26_100_000, marketCap = 2_350_000_000_000L, isin = "US02079K3059", cusip = "02079K305", badgeText = "G", badgeColorHex = 0xFF4285F4),
        InstrumentQuote("AMZN", "AMZN", "Amazon.com, Inc.", AssetClass.STOCKS, "NASDAQ", "USD", 221.30, 1.85, 0.84, volume = 34_800_000, marketCap = 2_320_000_000_000L, isin = "US0231351067", cusip = "023135106", badgeText = "AZ", badgeColorHex = 0xFFFF9900),
        InstrumentQuote("TSLA", "TSLA", "Tesla, Inc.", AssetClass.STOCKS, "NASDAQ", "USD", 384.24, -1.59, -0.41, volume = 78_900_000, marketCap = 1_230_000_000_000L, isin = "US88160R1014", cusip = "88160R101", badgeText = "T", badgeColorHex = 0xFFE31937),
        InstrumentQuote("NFLX", "NFLX", "Netflix, Inc.", AssetClass.STOCKS, "NASDAQ", "USD", 893.03, -12.57, -1.39, volume = 4_100_000, marketCap = 385_000_000_000L, isin = "US64110L1061", cusip = "64110L106", badgeText = "N", badgeColorHex = 0xFFE50914),
        InstrumentQuote("META", "META", "Meta Platforms, Inc.", AssetClass.STOCKS, "NASDAQ", "USD", 598.40, 6.10, 1.03, volume = 14_500_000, marketCap = 1_510_000_000_000L, isin = "US30303M1027", cusip = "30303M102", badgeText = "M", badgeColorHex = 0xFF0668E1),

        // ETFs & Mutual Funds
        InstrumentQuote("SPY", "SPY", "SPDR S&P 500 ETF Trust", AssetClass.ETFS, "NYSE ARCA", "USD", 596.80, -2.01, -0.34, volume = 54_000_000, marketCap = 612_000_000_000L, isin = "US78462F1030", cusip = "78462F103", badgeText = "SPY", badgeColorHex = 0xFF1E88E5),
        InstrumentQuote("QQQ", "QQQ", "Invesco QQQ Trust ETF", AssetClass.ETFS, "NASDAQ", "USD", 518.20, -2.84, -0.54, volume = 32_500_000, marketCap = 310_000_000_000L, isin = "US46090E1038", cusip = "46090E103", badgeText = "QQQ", badgeColorHex = 0xFF00ACC1),
        InstrumentQuote("VOO", "VOO", "Vanguard S&P 500 ETF", AssetClass.ETFS, "NYSE ARCA", "USD", 548.90, -1.78, -0.32, volume = 5_800_000, marketCap = 580_000_000_000L, isin = "US9229083632", cusip = "922908363", badgeText = "VOO", badgeColorHex = 0xFF96151D),
        InstrumentQuote("GLD", "GLD", "SPDR Gold Shares ETF", AssetClass.ETFS, "NYSE ARCA", "USD", 242.15, 1.32, 0.55, volume = 6_400_000, marketCap = 74_000_000_000L, isin = "US78463V1070", cusip = "78463V107", badgeText = "GLD", badgeColorHex = 0xFFD4AF37),
        InstrumentQuote("VFIAX", "VFIAX", "Vanguard 500 Index Fund Admiral", AssetClass.FUNDS, "NASDAQ", "USD", 551.40, -1.80, -0.33, volume = 1_200_000, marketCap = 520_000_000_000L, isin = "US9229087104", cusip = "922908710", badgeText = "VF", badgeColorHex = 0xFF8E24AA),
        InstrumentQuote("FXAIX", "FXAIX", "Fidelity 500 Index Fund", AssetClass.FUNDS, "NASDAQ", "USD", 207.85, -0.68, -0.33, volume = 980_000, marketCap = 560_000_000_000L, isin = "US3159117502", cusip = "315911750", badgeText = "FX", badgeColorHex = 0xFF43A047),

        // Crypto
        InstrumentQuote("BTC-USD", "BTCUSD", "Bitcoin / US Dollar", AssetClass.CRYPTO, "BINANCE", "USD", 94280.50, 1840.20, 1.99, volume = 42_500_000_000L, marketCap = 1_860_000_000_000L, badgeText = "BTC", badgeColorHex = 0xFFF7931A),
        InstrumentQuote("ETH-USD", "ETHUSD", "Ethereum / US Dollar", AssetClass.CRYPTO, "BINANCE", "USD", 3412.80, 62.40, 1.86, volume = 19_200_000_000L, marketCap = 410_000_000_000L, badgeText = "ETH", badgeColorHex = 0xFF627EEA),
        InstrumentQuote("SOL-USD", "SOLUSD", "Solana / US Dollar", AssetClass.CRYPTO, "BINANCE", "USD", 196.45, 7.12, 3.76, volume = 5_400_000_000L, marketCap = 94_000_000_000L, badgeText = "SOL", badgeColorHex = 0xFF9945FF),

        // Forex
        InstrumentQuote("EURUSD=X", "EURUSD", "Euro / U.S. Dollar", AssetClass.FOREX, "FX", "USD", 1.0428, -0.0014, -0.13, volume = 850_000_000, badgeText = "EU", badgeColorHex = 0xFF1565C0),
        InstrumentQuote("GBPUSD=X", "GBPUSD", "British Pound / U.S. Dollar", AssetClass.FOREX, "FX", "USD", 1.2562, 0.0021, 0.17, volume = 540_000_000, badgeText = "GB", badgeColorHex = 0xFF283593),
        InstrumentQuote("USDJPY=X", "USDJPY", "U.S. Dollar / Japanese Yen", AssetClass.FOREX, "FX", "JPY", 157.42, 0.38, 0.24, volume = 620_000_000, badgeText = "JP", badgeColorHex = 0xFFC62828),

        // Futures
        InstrumentQuote("ES=F", "ES1!", "E-Mini S&P 500 Futures", AssetClass.FUTURES, "CME", "USD", 6012.25, -18.50, -0.31, volume = 1_450_000, badgeText = "ES", badgeColorHex = 0xFF00838F),
        InstrumentQuote("GC=F", "GOLD", "Gold Futures", AssetClass.FUTURES, "COMEX", "USD", 2638.40, 14.20, 0.54, volume = 195_000, badgeText = "AU", badgeColorHex = 0xFFC9A227)
    )

    fun all(): List<InstrumentQuote> = items

    fun findBySymbol(symbol: String): InstrumentQuote? =
        items.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) || it.displaySymbol.equals(symbol, ignoreCase = true) }

    fun searchLocal(query: String): List<InstrumentQuote> {
        val q = query.trim().uppercase(Locale.US)
        if (q.isEmpty()) return items
        return items.filter { item ->
            item.symbol.uppercase(Locale.US).contains(q) ||
                item.displaySymbol.uppercase(Locale.US).contains(q) ||
                item.name.uppercase(Locale.US).contains(q) ||
                (item.isin?.uppercase(Locale.US)?.contains(q) == true) ||
                (item.cusip?.uppercase(Locale.US)?.contains(q) == true)
        }
    }

    fun filterAndSort(
        list: List<InstrumentQuote>,
        assetClass: AssetClass?,
        sortBy: SearchSortBy
    ): List<InstrumentQuote> {
        val filtered = if (assetClass == null) list else list.filter { it.assetClass == assetClass }
        return when (sortBy) {
            SearchSortBy.RELEVANCE -> filtered
            SearchSortBy.PRICE_DESC -> filtered.sortedByDescending { it.price }
            SearchSortBy.PRICE_ASC -> filtered.sortedBy { it.price }
            SearchSortBy.VOLUME_DESC -> filtered.sortedByDescending { it.volume }
            SearchSortBy.MARKET_CAP_DESC -> filtered.sortedByDescending { it.marketCap }
            SearchSortBy.CHANGE_DESC -> filtered.sortedByDescending { it.changePercent }
        }
    }

    fun badgeColorFor(symbol: String, assetClass: AssetClass): Long {
        findBySymbol(symbol)?.let { return it.badgeColorHex }
        val palette = when (assetClass) {
            AssetClass.INDICES -> listOf(0xFF0095D9, 0xFFD92B4B, 0xFF089981, 0xFF9C27B0)
            AssetClass.CRYPTO -> listOf(0xFFF7931A, 0xFF627EEA, 0xFF9945FF, 0xFF00B8D4)
            AssetClass.FOREX -> listOf(0xFF1565C0, 0xFF2E7D32, 0xFFC62828, 0xFF283593)
            AssetClass.ETFS, AssetClass.FUNDS -> listOf(0xFF1E88E5, 0xFF00ACC1, 0xFF8E24AA, 0xFF43A047)
            AssetClass.FUTURES -> listOf(0xFFC9A227, 0xFF00838F, 0xFFD84315)
            AssetClass.STOCKS -> listOf(0xFF2962FF, 0xFF089981, 0xFFE53935, 0xFF5E35B1, 0xFF00897B, 0xFFFB8C00)
        }
        return palette[kotlin.math.abs(symbol.hashCode()) % palette.size]
    }
}
