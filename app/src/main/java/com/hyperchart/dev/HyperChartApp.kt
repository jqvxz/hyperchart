package com.hyperchart.dev

import android.app.Application
import com.hyperchart.dev.data.local.AppDatabase
import com.hyperchart.dev.data.local.PreferencesStore
import com.hyperchart.dev.data.remote.LiveTickStreamer
import com.hyperchart.dev.data.remote.YahooFinanceClient
import com.hyperchart.dev.data.repository.MarketRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class HyperChartApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(application: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(application.cacheDir, "http_cache"), 16L * 1024L * 1024L))
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .dispatcher(Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 16
        })
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    val database: AppDatabase = AppDatabase.getInstance(application)
    val preferences: PreferencesStore = PreferencesStore(application)
    val yahooClient: YahooFinanceClient = YahooFinanceClient(okHttpClient)
    val liveStreamer: LiveTickStreamer = LiveTickStreamer(okHttpClient, appScope)
    val repository: MarketRepository = MarketRepository(database, yahooClient, liveStreamer)
}
