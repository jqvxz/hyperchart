package com.hyperchart.dev.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        WatchlistEntity::class,
        WatchlistItemEntity::class,
        ChartLayoutEntity::class,
        DrawingEntity::class,
        CustomScriptEntity::class,
        SymbolNoteEntity::class,
        CachedQuoteEntity::class,
        CachedCandleEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun watchlistDao(): WatchlistDao
    abstract fun layoutDao(): LayoutDao
    abstract fun drawingDao(): DrawingDao
    abstract fun scriptDao(): ScriptDao
    abstract fun noteDao(): NoteDao
    abstract fun cacheDao(): CacheDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "hyperchart_local.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}
