package com.hyperchart.dev.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.hyperchart.dev.domain.model.ChartType
import com.hyperchart.dev.domain.model.DisplayCurrency
import com.hyperchart.dev.domain.model.PriceScaleMode
import com.hyperchart.dev.domain.model.Timeframe
import com.hyperchart.dev.ui.theme.CandlePalette
import com.hyperchart.dev.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "hyperchart_prefs")

enum class GridMode(val label: String) {
    BOTH("Both"),
    HORIZONTAL("Horizontal"),
    VERTICAL("Vertical"),
    NONE("Hidden")
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val candlePalette: CandlePalette = CandlePalette.TRADINGVIEW,
    val displayCurrency: DisplayCurrency = DisplayCurrency.NATIVE,
    val compactWatchlist: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val defaultTimeframe: Timeframe = Timeframe.D1,
    val defaultChartType: ChartType = ChartType.CANDLESTICK,
    val defaultScaleMode: PriceScaleMode = PriceScaleMode.LINEAR,
    val autoScale: Boolean = true,
    val gridMode: GridMode = GridMode.BOTH,
    val showGrid: Boolean = true,
    val showVolume: Boolean = true,
    val showLivePriceLine: Boolean = true,
    val showCountdown: Boolean = true,
    val showHighLowLabels: Boolean = true,
    val showIndicatorLegend: Boolean = true,
    val crosshairMagnet: Boolean = true,
    val rightMarginBars: Int = 6,
    val keepDrawingToolActive: Boolean = false,
    val defaultDrawingWidthDp: Float = 2f,
    val liveStreamingEnabled: Boolean = true,
    val autoRefreshSeconds: Int = 30,
    val lastActiveSymbol: String = "^DJI",
    val activeWatchlistId: Long = 1L
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CANDLE_PALETTE = stringPreferencesKey("candle_palette")
        val DISPLAY_CURRENCY = stringPreferencesKey("display_currency")
        val COMPACT_WATCHLIST = booleanPreferencesKey("compact_watchlist")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val DEFAULT_TF = stringPreferencesKey("default_timeframe")
        val DEFAULT_CHART_TYPE = stringPreferencesKey("default_chart_type")
        val DEFAULT_SCALE_MODE = stringPreferencesKey("default_scale_mode")
        val AUTO_SCALE = booleanPreferencesKey("auto_scale")
        val GRID_MODE = stringPreferencesKey("grid_mode")
        val SHOW_GRID = booleanPreferencesKey("show_grid")
        val SHOW_VOLUME = booleanPreferencesKey("show_volume")
        val SHOW_LIVE_PRICE = booleanPreferencesKey("show_live_price")
        val SHOW_COUNTDOWN = booleanPreferencesKey("show_countdown")
        val SHOW_HIGH_LOW = booleanPreferencesKey("show_high_low")
        val SHOW_IND_LEGEND = booleanPreferencesKey("show_ind_legend")
        val CROSSHAIR_MAGNET = booleanPreferencesKey("crosshair_magnet")
        val RIGHT_MARGIN_BARS = intPreferencesKey("right_margin_bars")
        val KEEP_DRAWING_ACTIVE = booleanPreferencesKey("keep_drawing_active")
        val DEFAULT_DRAWING_WIDTH = floatPreferencesKey("default_drawing_width")
        val LIVE_STREAMING = booleanPreferencesKey("live_streaming")
        val AUTO_REFRESH_SEC = intPreferencesKey("auto_refresh_sec")
        val LAST_SYMBOL = stringPreferencesKey("last_symbol")
        val ACTIVE_WATCHLIST = longPreferencesKey("active_watchlist")
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val gridMode = prefs[Keys.GRID_MODE]?.let { runCatching { GridMode.valueOf(it) }.getOrNull() }
            ?: if (prefs[Keys.SHOW_GRID] == false) GridMode.NONE else GridMode.BOTH
        UserSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            candlePalette = prefs[Keys.CANDLE_PALETTE]?.let { runCatching { CandlePalette.valueOf(it) }.getOrNull() } ?: CandlePalette.TRADINGVIEW,
            displayCurrency = prefs[Keys.DISPLAY_CURRENCY]?.let { runCatching { DisplayCurrency.valueOf(it) }.getOrNull() } ?: DisplayCurrency.NATIVE,
            compactWatchlist = prefs[Keys.COMPACT_WATCHLIST] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            defaultTimeframe = prefs[Keys.DEFAULT_TF]?.let { runCatching { Timeframe.valueOf(it) }.getOrNull() } ?: Timeframe.D1,
            defaultChartType = prefs[Keys.DEFAULT_CHART_TYPE]?.let { runCatching { ChartType.valueOf(it) }.getOrNull() } ?: ChartType.CANDLESTICK,
            defaultScaleMode = prefs[Keys.DEFAULT_SCALE_MODE]?.let { runCatching { PriceScaleMode.valueOf(it) }.getOrNull() } ?: PriceScaleMode.LINEAR,
            autoScale = prefs[Keys.AUTO_SCALE] ?: true,
            gridMode = gridMode,
            showGrid = gridMode != GridMode.NONE,
            showVolume = prefs[Keys.SHOW_VOLUME] ?: true,
            showLivePriceLine = prefs[Keys.SHOW_LIVE_PRICE] ?: true,
            showCountdown = prefs[Keys.SHOW_COUNTDOWN] ?: true,
            showHighLowLabels = prefs[Keys.SHOW_HIGH_LOW] ?: true,
            showIndicatorLegend = prefs[Keys.SHOW_IND_LEGEND] ?: true,
            crosshairMagnet = prefs[Keys.CROSSHAIR_MAGNET] ?: true,
            rightMarginBars = prefs[Keys.RIGHT_MARGIN_BARS] ?: 6,
            keepDrawingToolActive = prefs[Keys.KEEP_DRAWING_ACTIVE] ?: false,
            defaultDrawingWidthDp = prefs[Keys.DEFAULT_DRAWING_WIDTH] ?: 2f,
            liveStreamingEnabled = prefs[Keys.LIVE_STREAMING] ?: true,
            autoRefreshSeconds = prefs[Keys.AUTO_REFRESH_SEC] ?: 30,
            lastActiveSymbol = prefs[Keys.LAST_SYMBOL] ?: "^DJI",
            activeWatchlistId = prefs[Keys.ACTIVE_WATCHLIST] ?: 1L
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    suspend fun setCandlePalette(palette: CandlePalette) = context.dataStore.edit { it[Keys.CANDLE_PALETTE] = palette.name }
    suspend fun setDisplayCurrency(currency: DisplayCurrency) = context.dataStore.edit { it[Keys.DISPLAY_CURRENCY] = currency.name }
    suspend fun setCompactWatchlist(compact: Boolean) = context.dataStore.edit { it[Keys.COMPACT_WATCHLIST] = compact }
    suspend fun setHapticsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    suspend fun setDefaultTimeframe(tf: Timeframe) = context.dataStore.edit { it[Keys.DEFAULT_TF] = tf.name }
    suspend fun setDefaultChartType(ct: ChartType) = context.dataStore.edit { it[Keys.DEFAULT_CHART_TYPE] = ct.name }
    suspend fun setDefaultScaleMode(sm: PriceScaleMode) = context.dataStore.edit { it[Keys.DEFAULT_SCALE_MODE] = sm.name }
    suspend fun setAutoScale(enabled: Boolean) = context.dataStore.edit { it[Keys.AUTO_SCALE] = enabled }
    suspend fun setGridMode(mode: GridMode) = context.dataStore.edit {
        it[Keys.GRID_MODE] = mode.name
        it[Keys.SHOW_GRID] = mode != GridMode.NONE
    }
    suspend fun setShowGrid(show: Boolean) = setGridMode(if (show) GridMode.BOTH else GridMode.NONE)
    suspend fun setShowVolume(show: Boolean) = context.dataStore.edit { it[Keys.SHOW_VOLUME] = show }
    suspend fun setShowLivePriceLine(show: Boolean) = context.dataStore.edit { it[Keys.SHOW_LIVE_PRICE] = show }
    suspend fun setShowCountdown(show: Boolean) = context.dataStore.edit { it[Keys.SHOW_COUNTDOWN] = show }
    suspend fun setShowHighLowLabels(show: Boolean) = context.dataStore.edit { it[Keys.SHOW_HIGH_LOW] = show }
    suspend fun setShowIndicatorLegend(show: Boolean) = context.dataStore.edit { it[Keys.SHOW_IND_LEGEND] = show }
    suspend fun setCrosshairMagnet(magnet: Boolean) = context.dataStore.edit { it[Keys.CROSSHAIR_MAGNET] = magnet }
    suspend fun setRightMarginBars(bars: Int) = context.dataStore.edit { it[Keys.RIGHT_MARGIN_BARS] = bars.coerceIn(0, 24) }
    suspend fun setKeepDrawingToolActive(keep: Boolean) = context.dataStore.edit { it[Keys.KEEP_DRAWING_ACTIVE] = keep }
    suspend fun setDefaultDrawingWidthDp(width: Float) = context.dataStore.edit { it[Keys.DEFAULT_DRAWING_WIDTH] = width }
    suspend fun setLiveStreaming(enabled: Boolean) = context.dataStore.edit { it[Keys.LIVE_STREAMING] = enabled }
    suspend fun setAutoRefreshSeconds(sec: Int) = context.dataStore.edit { it[Keys.AUTO_REFRESH_SEC] = sec }
    suspend fun setLastActiveSymbol(symbol: String) = context.dataStore.edit { it[Keys.LAST_SYMBOL] = symbol }
    suspend fun setActiveWatchlistId(id: Long) = context.dataStore.edit { it[Keys.ACTIVE_WATCHLIST] = id }
}
