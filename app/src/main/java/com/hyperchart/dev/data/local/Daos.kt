package com.hyperchart.dev.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlists ORDER BY id ASC")
    fun observeWatchlists(): Flow<List<WatchlistEntity>>

    @Query("SELECT * FROM watchlists ORDER BY id ASC")
    suspend fun getWatchlistsOnce(): List<WatchlistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWatchlist(watchlist: WatchlistEntity): Long

    @Query("DELETE FROM watchlists WHERE id = :id")
    suspend fun deleteWatchlist(id: Long)

    @Query("SELECT * FROM watchlist_items WHERE watchlistId = :watchlistId ORDER BY sortOrder ASC, id ASC")
    fun observeItems(watchlistId: Long): Flow<List<WatchlistItemEntity>>

    @Query("SELECT symbol FROM watchlist_items")
    fun observeAllFavoriteSymbols(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: WatchlistItemEntity)

    @Query("DELETE FROM watchlist_items WHERE watchlistId = :watchlistId AND symbol = :symbol")
    suspend fun removeItem(watchlistId: Long, symbol: String)

    @Query("UPDATE watchlist_items SET isFlagged = NOT isFlagged WHERE id = :itemId")
    suspend fun toggleFlag(itemId: Long)
}

@Dao
interface LayoutDao {
    @Query("SELECT * FROM chart_layouts ORDER BY updatedAt DESC")
    fun observeLayouts(): Flow<List<ChartLayoutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLayout(layout: ChartLayoutEntity): Long

    @Query("DELETE FROM chart_layouts WHERE id = :id")
    suspend fun deleteLayout(id: Long)
}

@Dao
interface DrawingDao {
    @Query("SELECT * FROM drawings WHERE symbol = :symbol ORDER BY createdAt ASC")
    fun observeDrawings(symbol: String): Flow<List<DrawingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDrawing(drawing: DrawingEntity)

    @Query("DELETE FROM drawings WHERE id = :id")
    suspend fun deleteDrawing(id: String)

    @Query("DELETE FROM drawings WHERE symbol = :symbol")
    suspend fun clearDrawingsForSymbol(symbol: String)
}

@Dao
interface ScriptDao {
    @Query("SELECT * FROM custom_scripts ORDER BY isBuiltIn ASC, updatedAt DESC")
    fun observeScripts(): Flow<List<CustomScriptEntity>>

    @Query("SELECT COUNT(*) FROM custom_scripts")
    suspend fun countScripts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScript(script: CustomScriptEntity): Long

    @Query("DELETE FROM custom_scripts WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomScript(id: Long)
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM symbol_notes WHERE symbol = :symbol")
    fun observeNote(symbol: String): Flow<SymbolNoteEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: SymbolNoteEntity)
}

@Dao
interface CacheDao {
    @Query("SELECT * FROM cached_quotes WHERE symbol IN (:symbols)")
    suspend fun getQuotes(symbols: List<String>): List<CachedQuoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putQuotes(quotes: List<CachedQuoteEntity>)

    @Query("SELECT * FROM cached_candles WHERE symbol = :symbol AND timeframe = :timeframe")
    suspend fun getCandles(symbol: String, timeframe: String): CachedCandleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCandles(entity: CachedCandleEntity)

    @Query("DELETE FROM cached_candles")
    suspend fun clearCandleCache()

    @Query("DELETE FROM cached_quotes")
    suspend fun clearQuoteCache()
}
