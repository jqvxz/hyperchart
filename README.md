# HyperChart

An open-source, account-free native Android charting app (Kotlin + Jetpack Compose), built as an alternative inspired by TradingView.

> **Source only:** No APKs or binaries are provided. Build it yourself for personal and educational use. This project is not affiliated with or endorsed by TradingView.

## Features

- Live charts: candles, hollow candles, Heikin Ashi, bars, line, area (`1m` to `1M`)
- 14 indicators, Buy/Sell technicals gauge, pivot points
- PineLite scripting (Pine Script v5 subset) with editor
- Drawing tools, bar replay, symbol compare, saved layouts
- Watchlists, news, ISIN/CUSIP search
- 100% local storage, no login

## Installation

**Requirements:** JDK 17, Android SDK (API 35), Android 8.0+ device or emulator.

```bash
git clone https://github.com/jqvxz/hyperchart.git
cd hyperchart
```

Create `local.properties` with your SDK path (or set `ANDROID_HOME`):

```properties
sdk.dir=/path/to/Android/Sdk
```

Build and install:

```bash
./gradlew assembleRelease        # Windows: .\gradlew.bat assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

Or open the project in Android Studio and click **Run**.
