<p align="center">
  <img src="app/src/main/res/drawable-nodpi/weather_fg.png" width="126" alt="Flux Weather icon">
</p>
<h1 align="center">Flux Weather</h1>
<p align="center">Compare cities, check the next rain window and plan your day.</p>
<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8 or newer">
  <img src="https://img.shields.io/badge/Jetpack-Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/Material%203-Expressive-6750A4?style=flat-square" alt="Material 3 Expressive design">
  <a href="https://github.com/jackson177/FluxWeather/actions/workflows/build.yml"><img src="https://github.com/jackson177/FluxWeather/actions/workflows/build.yml/badge.svg" alt="Build status"></a>
</p>
<p align="center">
  <a href="https://github.com/jackson177/FluxWeather/releases/download/v1.8.0/FluxWeather-1.8.0.apk"><strong>Download the signed APK · v1.8.0</strong></a> · <a href="#features">Features</a> · <a href="#install">Install</a> · <a href="#build-and-test">Build</a> · <a href="https://github.com/jackson177/FluxWeather/issues">Report an issue</a>
</p>

## What's new in 1.8.0

Tap the **⇄** button in the top bar to compare your saved cities. Swipe the sheet up to see the full list and refresh controls. Pick **High**, **Rain** or **Wind** to see the highest temperature, peak precipitation chance or strongest sustained wind for each city. Tap a city to open its forecast, or use **Refresh all** to update the readings together.

The six-hour window starts at the hour of each reading. Times are local to each city. Check the timestamps when comparing cached forecasts. A missing hour or unavailable measurement gives an incomplete result for that metric instead of an artificially low peak.

## Screenshots

| Today | Compare cities | Forecast |
| :---: | :---: | :---: |
| ![Baghdad conditions and hourly outlook](docs/screens/Today.png) | ![Saved cities ranked by precipitation chance](docs/screens/compare.png) | ![Ten-day temperature chart](docs/screens/Forecast.png) |

| Radar | Outdoor planner | Widgets |
| :---: | :---: | :---: |
| ![Temperature layer around Baghdad](docs/screens/Radar.png) | ![Suggested cycling window in light mode](docs/screens/plan.png) | ![Home screen widget layouts](docs/screens/widgets.png) |

Captured on Android 15 with sample weather.

## Features

| Screen | What you can do |
| --- | --- |
| **Today** | Swipe to preview saved cities and tap to switch. Check the four-hour summary, hourly trends and outdoor planner. Customize the cards and open details for UV, humidity, visibility or air quality. |
| **Forecast** | Explore 10 days of temperatures, precipitation chances, wind and UV. Switch between compact and detailed cards or open a date for hourly charts, gusts and daylight times. |
| **Radar** | Play recent radar frames or explore 12 hours of precipitation probability, temperature, cloud cover and wind. Tap a point for its local forecast, pinch to zoom or recenter on your city. |
| **Menu** | Reorder up to 16 cities, choose separate home and alert locations, change units, adjust motion and haptics, or switch between system, light, dark and OLED themes. Wallpaper colors are available on Android 12 and later. |

The home city powers the widget and opens at launch. Pull down to refresh all cities. If a request fails, the last saved forecast stays available with its timestamp where possible.

Map forecasts interpolate 25 model points around the center of the map. The pin shows forecast data independently of historical radar playback. Areas outside radar coverage are shaded when coverage data is available.

## Install

1. Open [Flux Weather 1.8.0](https://github.com/jackson177/FluxWeather/releases/tag/v1.8.0) and download **FluxWeather-1.8.0.apk** under Assets.
2. Open the APK on Android 8.0 or newer. If Android asks, allow installation from the app you used to open it.
3. Use **New city** to add a place. In **Menu**, tap the home icon to make it your default.

The release includes **SHA256SUMS** for download verification. Debug builds use a separate application ID and keep separate settings. The unsigned Actions artifact requires signing before installation.

## Build and test

Open the repository root in Android Studio with JDK 17 and Android SDK 35, or run the checked-in Gradle 8.9 wrapper with ANDROID_HOME set.

```sh
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

The APKs are under `app/build/outputs/apk/`. On Windows use `gradlew.bat`. GitHub Actions runs on main code pushes, pull requests and manual dispatch. The Android 15 emulator test in `tests/smoke.py` checks city comparison, navigation and forecast details, verifies that swiping previews a city without selecting it, then checks that tapping changes the selection with labeled sample data and captures the UI. It does not verify live map coverage, alerts or GPS.

To enable release signing, add GitHub Actions secrets `KEYSTORE_BASE64` (base64 of the keystore) and `KEYSTORE_PASSWORD`. Set `KEY_ALIAS` for a specific entry and `KEY_PASSWORD` if the key has a separate password. Signing only runs on main outside pull requests. Keep credentials out of source control.

## Data and privacy

Baghdad is the initial city. Search works without device location. Choosing approximate location saves a snapshot rounded to two decimal places. The app never tracks your movements. The profile menu stores a resized photo in app-private storage. Saved places, settings and cached forecasts are stored locally. Search terms and forecast coordinates go to Open-Meteo. Maps request tiles around the visible location. The APK contains the light and dark Hyla v1 icon sets for supported conditions, with mixed rain, hail and sleet from v0. Forecast points on the map send the requested coordinates to Open-Meteo. The short outlook uses up to four hourly forecasts from Open-Meteo and requires no AI service or API key.

Enable **Daily forecast** in Menu for a morning notification with the alert city’s high, low and precipitation chance. Choose 6, 7, 8 (default) or 9 AM in device time. A successful refresh after that hour sends the summary once per device date. The forecast date uses the city’s time zone. The widget or opt-in alerts schedule network updates roughly hourly. Precipitation alerts use a 60% threshold over three hourly forecasts. Dust alerts use 100 µg/m³. Android may delay background work. These reminders do not replace official warnings.

- [Open-Meteo](https://open-meteo.com/) provides forecasts, [CAMS ENSEMBLE air quality](https://open-meteo.com/en/docs/air-quality-api) and [GeoNames](https://www.geonames.org/) city search.
- [RainViewer](https://www.rainviewer.com/) provides radar. Base map © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright).
- [Froggie scenes and Google weather icons](docs/weather-artwork.md) come from the bignutty GitLab collection.
- The launcher artwork comes from the supplied Expressive Icons 32 pack. Check artwork redistribution rights and provider usage terms before public distribution.
