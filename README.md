# HyperChart

An open-source, 100% local native Android financial charting client (Kotlin + Jetpack Compose) — built as a free, account-free open-source rewrite inspired by TradingView.

> **Source-Only Notice & Disclaimer:** No prebuilt APKs or binaries are provided in this repository. Build the app locally from source for personal/educational use. HyperChart is an independent open-source project and is not affiliated with, endorsed by, or sponsored by TradingView.

## Features

- **Multi-Asset Live Charts:** Candlesticks, Hollow Candles, Heikin Ashi, OHLC Bars, Line, and Area across `1m`–`1M` timeframes (Stocks, ETFs, Funds, Indices, Crypto, Forex, Futures).
- **Technical Indicators & Technicals Gauge:** 14 built-in overlays/oscillators (`SMA`, `EMA`, `WMA`, `VWAP`, `Bollinger Bands`, `Supertrend`, `Parabolic SAR`, `Ichimoku`, `RSI`, `MACD`, `Stochastic`, `ATR`, `CCI`, `OBV`) plus multi-indicator Buy/Sell consensus and Pivot Points.
- **PineLite Scripting:** Built-in Pine Script v5 subset interpreter and syntax-highlighted editor.
- **Interactive Drawings & Layouts:** Trendlines, Rays, Fibonacci Retracements, Rectangles, Risk/Reward boxes, Bar Replay, Symbol Compare, and local layout persistence.
- **Zero Accounts:** All watchlists, drawings, notes, and scripts are stored locally on-device via Room SQLite.

## Build & Installation (From Source)

### Prerequisites

- **JDK 17**
- **Android SDK** (`API 35` / Android 15 platform & build-tools)
- An Android device (Android 8.0+ / `minSdk 26`) with USB Debugging enabled, or an Android Emulator

### 1. Clone the repository

```bash
git clone https://github.com/jqvxz/hyperchart.git
cd hyperchart
```

### 2. Configure Android SDK path

Set `ANDROID_HOME` in your environment, or create a `local.properties` file in the project root:

```properties
sdk.dir=/path/to/your/Android/Sdk
```

### 3. Build the optimized release APK locally

```bash
# macOS / Linux
./gradlew assembleRelease

# Windows (PowerShell)
.\gradlew.bat assembleRelease
```

### 4. Install onto your connected device

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

Alternatively, open the folder directly in **Android Studio** and click **Run**.
