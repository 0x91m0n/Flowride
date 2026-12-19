# VoltTrack

Native Android ride tracker built for electric scooters with 3D vector maps, traffic layer, offline tile storage, road-ice weather safety, enlarged custom speedometers, personal heatmaps, local music soundtrack logging, Mi Smart Band 9 / Health Connect sync, extended analytics, and Spotify-style **Year Wrapped**.

## Features

- **Clean Pinnable Map HUD**:
  - All map tools (`Камера`, `Приборка`, `Теплокарта`, `3D-здания`, `Пробки`, `Итоги года`) live in a single collapsible dropdown menu.
  - Tap the **📌 Pin** icon next to any tool to keep it permanently on the main screen.
- **Customizable Non-Blinking Rider Marker**:
  - Choose between **Самокат**, **Велосипед**, **Стрелка**, **Точка**, or upload **your own photo** (circular cropped avatar).
  - Pulsing animation is **OFF by default** (toggleable in Settings).
- **Debug Mode**:
  - Real rides are shown by default with zero test-ride clutter; enable **Debug Mode** in Settings to unlock mock rides and ride type filters.
- **3D Vector Maps, Traffic & Offline Storage (MapLibre Native)**:
  - OpenFreeMap Dark+, Liberty, Fiord, and CARTO Dark Matter styles (no API keys required).
  - **3D Extruded Buildings** (`FillExtrusionLayer` from OpenMapTiles `render_height`) with 1-tap `3D` camera tilt toggle.
  - **Traffic Layer**: optional live TomTom Traffic flow raster overlay (free key from `developer.tomtom.com`) with automatic major-arteries OSM highlight fallback when no key is set or offline.
  - House numbers overlay, speed-gradient two-layer track (`lineMetrics = true`), pulsing directional rider cone, **Personal Heatmap**, **GPX Route Guide** overlay, and **Music Pin Markers (`♪`)**.
  - Native offline tile downloads (5 km / 15 km regions) via `OfflineManager`.

- **Expanded Weather & Road Surface / Black Ice Safety**:
  - Tapping the temperature pill on the map opens the detailed weather sheet powered by **Open-Meteo**.
  - **Black Ice & Slippery Road Analyzer**: computes surface verdict (`ГОЛОЛЁД`, `СКОЛЬЗКО`, `МОКРО`, `СИЛЬНЫЙ ВЕТЕР`, `СУХО`), grip score (`0–100%`), cold-battery warning, and practical e-scooter tips.
  - Feels-like temperature, humidity, dew point, precipitation/snowfall, wind gusts + direction, visibility, pressure (mmHg), and a 6-hour forecast strip.

- **Dashboard / HUD Mode & Enlarged Speedometers**:
  - 4 enlarged switchable speedometer gauges: **Спорт Дуга**, **Неон Призма**, **Стрелка**, **Цифры OLED**.
  - Configurable max scale (`25..120 км/ч`, default **65 км/ч**) and optional over-speed warning flash + haptic pulse.
  - Portrait & Landscape handlebar layouts with OLED burn-in pixel shift and **Hold-to-Stop** (~850 ms) safety button.

- **Telemetry, Crash Recovery & Quick Settings Tile**:
  - **2 Hz GPS** Foreground Service (`500 ms` / `250 ms` min) with throttled `1 Hz` notification updates.
  - **Crash Recovery**: detects unfinished rides on startup (*Продолжить запись / Сохранить / Удалить*).
  - **Quick Settings Tile** (`VoltRideTileService`) to start/stop rides from the Android shade / lock screen safely.

- **Extended Analytics & Spotify-Style «Итоги года» (Year Wrapped)**:
  - Summary analytics (`Неделя` / `Месяц` / `Всё время`) with Mon–Sun activity bars, time-of-day distribution, elevation gain, coldest/warmest temp, best streak, HR stats, rider archetype, and Top-5 soundtrack songs.
  - **Year Wrapped** 6-slide interactive story deck + `1080×1920` story PNG share card generator.
  - Seasonal **«Новый год ❄»** theme and gentle non-blocking snowfall overlay (auto-surfaced Dec 15 – Jan 10, always selectable in Settings).
  - Interactive chart scrubbing synced to the map, custom ride titles & notes, `1080×1350` ride PNG share card, and full JSON backup/restore.

- **Offline Local Music & Mi Smart Band 9 / Health Connect**:
  - Captures local music players (`MediaSession`) offline while ignoring Nothing OS widgets (`com.nothing.*`).
  - Large handlebar-friendly compact bar + full expandable player with seek slider and ±10s controls.
  - Lists already-bonded wearable devices (`TRANSPORT_LE`), launches Mi Fitness workouts (`com.xiaomi.wearable`), and imports heart rate samples via **Android Health Connect** (`1.1.0`).

- **8 Curated Dark Themes**:
  - **Титан** (default), **Монохром**, **Янтарь**, **Изумруд**, **Карбон**, **Полярный**, **Неон Лайм**, **Новый год ❄**.

## Tech Stack

- Kotlin 2.0, Jetpack Compose, Material 3, Gradle 8.11.1, AGP 8.9.1
- Compile SDK 36, Target SDK 35, Min SDK 29
- MapLibre Native Android SDK `12.3.1`
- Room (SQLite, schema **v7** with migrations `1→2→3→4→5→6→7`)
- Android Health Connect `1.1.0`
- Play Services Location, WorkManager, OkHttp, kotlinx.serialization

## Build & Test

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

## Releases

Prebuilt APK binaries are published on the [GitHub Releases](../../releases) page.

## Credits

- Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors
- Vector tiles by [OpenFreeMap](https://openfreemap.org/) & [CARTO](https://carto.com/)
- Weather by [Open-Meteo](https://open-meteo.com/)
- Routing & map-matching by [OSRM](https://project-osrm.org/) / [routing.openstreetmap.de](https://routing.openstreetmap.de/)
- Optional live traffic tiles by [TomTom Traffic API](https://developer.tomtom.com/)

## License

MIT — see [LICENSE](LICENSE).
