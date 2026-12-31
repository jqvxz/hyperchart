# AGENTS.md

Guidance for AI coding agents working in **HyperChart** (`com.hyperchart.dev`).

## Project Overview

HyperChart is a 100% local, zero-account native Android financial charting app built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room SQLite**, **DataStore**, and **OkHttp**.

- **Application ID / Package:** `com.hyperchart.dev`
- **Min / Target / Compile SDK:** `26` / `35` / `35`
- **Java Toolchain:** JDK 17 (`sourceCompatibility` / `targetCompatibility` = `17`)
- **Zero Auth / Zero API Keys:** All user state (watchlists, layouts, drawings, notes, custom scripts) is stored locally on device. Market data uses keyless Yahoo Finance (`query1`/`query2` REST + `wss://streamer.finance.yahoo.com`) and Binance Vision (`data-api.binance.vision` + `wss://data-stream.binance.vision`) with Room caching and deterministic offline fallback.

## Build & Test Commands

Run from the repository root with **JDK 17**:

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build R8-optimized release APK (signed with debug key for local install)
./gradlew assembleRelease

# Windows PowerShell
.\gradlew.bat testDebugUnitTest assembleRelease --no-daemon
```

## Architecture & Key Paths

- `app/src/main/java/com/hyperchart/dev/`
  - `HyperChartApp.kt` — App container, 16 MB OkHttp disk cache & connection pool.
  - `MainActivity.kt` — Edge-to-edge host + highest native refresh rate (`preferredDisplayModeId`) setup.
  - `data/local/` — Room `AppDatabase`, `Entities`, `Daos`, and DataStore `PreferencesStore` (`UserSettings`).
  - `data/remote/` — `YahooFinanceClient` (with in-memory TTL caches & live FX rates), `LiveTickStreamer`, `YahooPricingProtoDecoder` (pure-Kotlin wire decoder), `DefaultInstrumentCatalog` (includes ISIN/CUSIP codes).
  - `data/repository/MarketRepository.kt` — Cache-first chart loading, progressive chunked quote refresh, performance/seasonals calculation.
  - `domain/indicators/` — `IndicatorEngine` (14 indicators + multi-indicator `TechnicalRating`, Oscillators, MAs, Classic Pivot Points, ATR).
  - `domain/script/` — `PineLiteEngine` (sandboxed Pine Script v5 subset parser & evaluator) and `BuiltInScripts`.
  - `ui/chart/` — `ChartCanvas` (hardware-accelerated multi-pane Compose `Canvas` with 120Hz inertial fling), `ChartViewport`, `DrawingRenderer` (drag-to-draw, anchor handle & body hit-testing), `ChartShareHelper`.
  - `ui/navigation/AppShell.kt` — Isolated per-tab composable scopes so live ticks never recompose the root shell or inactive tabs.
  - `ui/components/CommonComponents.kt` — `TabScrollingHeader`, `TabPillBarRow`, `TabFilterPill`, `FloatingSplitBottomBar`, `SymbolBadge`, GPU-cached `MiniSparkline`.
  - `ui/screens/` — `ChartScreen`, `WatchlistScreen`, `ExploreNewsScreen`, `AnalysisHubAndSheets`, `ScriptsAndSettingsScreens`.
- `app/src/test/java/com/hyperchart/dev/` — Unit tests (`IndicatorEngineTest`, `PineLiteEngineTest`, `CoreEnginesTest`).

## Repository & Engineering Rules

1. **Never commit binaries or APKs:** `.apk`, `.aab`, `build/`, `local.properties`, and keystores are strictly gitignored. Do not attach APKs to GitHub Releases.
2. **Tab Header & Spacing Consistency:** All 4 main tabs (`Watchlist`, `Explore`, `Scripts`, `Settings`) must use a single root `LazyColumn` with `TabScrollingHeader` (`36.dp` locked row height, `22.sp` Bold) and `TabPillBarRow` (`36.dp` locked height) as the first scrolling items so headers move with content and align identically across tabs.
3. **120Hz Performance & Compose Stability:**
   - Keep `StateFlow` collection scoped inside individual tab composables in `AppShell.kt`.
   - Keep `LazyColumn`/`LazyRow` keys globally unique (`itemsIndexed` fallback for unseeded IDs) and always provide `contentType`.
   - Avoid allocating `Path`, `Brush`, `DateTimeFormatter`, or calling `textMeasurer.measure` uncached inside `Canvas` draw loops; use `drawWithCache` or cached/reusable instances.
   - Keep `ChartCanvas` `pointerInput(Unit)` stable via `rememberUpdatedState` so live WebSocket ticks never interrupt active gestures.
4. **Drawing Gesture Isolation:** Whenever a drawing tool is armed (`activeDrawingTool != null`) or an unlocked drawing handle/body is grabbed, consume 1-finger pointer events immediately so the background chart never pans.
5. **R8 / ProGuard:** Any new `@Entity`, `@Serializable`, or reflected domain class must remain covered by `app/proguard-rules.pro` and `app/compose_stability.conf`. Always verify `:app:assembleRelease` after model/serialization changes.
