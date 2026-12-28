<p align="center">
  <img src="app/src/main/res/drawable-nodpi/weather_fg.png" width="126" alt="Flux Weather icon">
</p>
<h1 align="center">Flux Weather</h1>
<p align="center">Local conditions, the next 24 hours, a 10-day outlook and weather maps.</p>
<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8 or newer">
  <img src="https://img.shields.io/badge/Jetpack-Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/Material%203-Expressive-6750A4?style=flat-square" alt="Material 3 Expressive design">
  <a href="https://github.com/jackson177/FluxWeather/actions/workflows/build.yml"><img src="https://github.com/jackson177/FluxWeather/actions/workflows/build.yml/badge.svg" alt="Build status"></a>
</p>
<p align="center">
  <a href="#features">Features</a> · <a href="#install">Install</a> · <a href="#build-and-test">Build</a> · <a href="https://github.com/jackson177/FluxWeather/issues">Report an issue</a>
</p>

## Features

| Tab | What you can do |
| --- | --- |
| **Today** | Swipe between the first and last saved cities. Tap a card to select that city for Today, Forecast and Radar. A check marks your active city. Use New city to search for another place. The button shrinks to a plus as you scroll down and expands when you scroll back up. Switch the hourly strip between temperature, precipitation probability and wind. Tap an hour for details. See the next four hours in a local forecast summary and tap the wide map to open radar. Check sunrise, sunset, daylight progress at the reading time, peak UV, humidity, dust, PM2.5, US AQI and approximate moon phase. |
| **Forecast** | Find the warmest day and peak precipitation chance. Compare 10 days of highs, lows and precipitation chances. Expand a date for conditions throughout the day, gusts and daylight times. |
| **Radar** | Play recent radar frames or explore 12 hours of precipitation probability, temperature, cloud cover and wind. Tap the map to inspect a location and its precipitation chart. The pin shows forecast data independently of historical radar playback. Drag to pan, pinch or use + and − to zoom and tap the location button to recenter. Temperature contours, cloud shading, wind arrows and rain probability shading interpolate 25 model points around the map center. These are illustrations of forecasts. Tap the map for local values. The map shades areas outside radar coverage when coverage data is available. |
| **Menu** | Use the home icon to choose the launch and widget city, the bell to pick an alert city and the arrows to reorder up to 16 places. Manage units, motion, haptics, extra conditions, alerts and system, light, dark or OLED themes. Wallpaper colors are available on Android 12 and later. |

Swipe between tabs or tap the bottom bar. The selection pill follows your finger and the icons fill as it passes.

The home-screen widget follows your home city. Tap the update time on Today or Forecast to refresh. If a request fails, the app shows the last saved reading with its timestamp when available. A dash means the value is unavailable.

## Install

Open a successful [Android build](https://github.com/jackson177/FluxWeather/actions/workflows/build.yml) and download **FluxWeather-debug** under Artifacts. Unzip it and install the APK on Android 8.0 or newer. The debug package uses a separate ID. A new runner can generate a different debug key, so updating a test install may require uninstalling it and losing its local settings.

**FluxWeather-unsigned** is for signing, not installation. When signing is configured, **FluxWeather-signed** contains the verified release APK and SHA-256 checksum. Keep the original signing key for future updates.

## Build and test

Open the repository root in Android Studio with JDK 17 and Android SDK 35, or run the checked-in Gradle 8.9 wrapper with ANDROID_HOME set.

```sh
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

The APKs are under `app/build/outputs/apk/`. On Windows use `gradlew.bat`. GitHub Actions runs on main code pushes, pull requests and manual dispatch. The Android 14 emulator test in `tests/smoke.py` checks navigation, verifies that swiping previews a city without selecting it, then checks that tapping changes the selection with labeled sample data and captures the UI. It does not verify live map coverage, alerts or GPS.

To enable release signing, add GitHub Actions secrets `KEYSTORE_BASE64` (base64 of the keystore) and `KEYSTORE_PASSWORD`. Set `KEY_ALIAS` for a specific entry and `KEY_PASSWORD` if the key has a separate password. Signing only runs on main outside pull requests. Keep credentials out of source control.

## Data and privacy

Baghdad is the initial city. Search works without device location. Choosing approximate location saves a snapshot rounded to two decimal places. The app never tracks your movements. The profile menu stores a resized photo in app-private storage. Saved places, settings and cached forecasts are stored locally. Search terms and forecast coordinates go to Open-Meteo. Maps request tiles around the visible location. The APK contains the light and dark Hyla v1 icon sets for supported conditions, with mixed rain, hail and sleet from v0. Forecast points on the map send the requested coordinates to Open-Meteo. The short outlook uses the following four hourly forecasts from Open-Meteo and requires no AI service or API key.

Enable **Daily forecast** in Menu for a morning notification with the alert city’s high, low and precipitation chance. Choose 6, 7, 8 (default) or 9 AM in device time. A successful refresh after that hour sends the summary once per device date. The forecast date uses the city’s time zone. The widget or opt-in alerts schedule network updates roughly hourly. Precipitation alerts use a 60% threshold over three hourly forecasts. Dust alerts use 100 µg/m³. Android may delay background work. These reminders do not replace official warnings.

- [Open-Meteo](https://open-meteo.com/) provides forecasts, [CAMS ENSEMBLE air quality](https://open-meteo.com/en/docs/air-quality-api) and [GeoNames](https://www.geonames.org/) city search.
- [RainViewer](https://www.rainviewer.com/) provides radar. Base map © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright).
- [Froggie scenes and Google weather icons](docs/weather-artwork.md) come from the bignutty GitLab collection.
- The launcher artwork comes from the supplied Expressive Icons 32 pack. Check artwork redistribution rights and provider usage terms before public distribution.
