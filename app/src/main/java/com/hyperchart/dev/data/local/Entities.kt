package com.hyperchart.dev.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "watchlists")
data class WatchlistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "watchlist_items",
    indices = [Index(value = ["watchlistId", "symbol"], unique = true)]
)
data class WatchlistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val watchlistId: Long,
    val symbol: String,
    val displaySymbol: String,
    val name: String,
    val assetClass: String,
    val exchange: String = "",
    val badgeText: String = "",
    val badgeColorHex: Long = 0xFF2962FF,
    val isFlagged: Boolean = false,
    val sortOrder: Int = 0
)

@Entity(tableName = "chart_layouts")
data class ChartLayoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val symbol: String,
    val timeframe: String,
    val chartType: String,
    val scaleMode: String,
    val indicatorsJson: String,
    val scriptIdsJson: String,
    val compareSymbol: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "drawings",
    indices = [Index(value = ["symbol"])]
)
data class DrawingEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val type: String,
    val pointsJson: String,
    val colorHex: Long,
    val strokeWidthDp: Float,
    val isDashed: Boolean,
    val label: String,
    val isLocked: Boolean,
    val isVisible: Boolean,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_scripts")
data class CustomScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
    val code: String,
    val isOverlay: Boolean,
    val isBuiltIn: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "symbol_notes")
data class SymbolNoteEntity(
    @PrimaryKey val symbol: String,
    val note: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_quotes")
data class CachedQuoteEntity(
    @PrimaryKey val symbol: String,
    val json: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cached_candles",
    primaryKeys = ["symbol", "timeframe"]
)
data class CachedCandleEntity(
    val symbol: String,
    val timeframe: String,
    val candlesJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)
