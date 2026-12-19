# Flowride

Native Android ride tracker built for electric scooters with 3D vector maps, photorealistic 3D vehicle markers, headlight & brake-light motion effects, traffic layer, honest road-ice weather diagnostics, enlarged custom speedometers, personal heatmaps, local music soundtrack logging, Mi Smart Band 9 / Health Connect sync, extended analytics, and Spotify-style **Year Wrapped**.

## Features

- **Clean Pinnable Map HUD**:
  - All map tools (`Камера`, `Приборка`, `Теплокарта`, `3D-здания`, `Пробки`, `Итоги года`) live inside a single collapsible dropdown menu.
  - Tap **📌** next to any tool to pin/unpin it directly on the main screen.
- **3D Vehicle Markers & Motion Effects**:
  - Photorealistic top-down 3D renders with ambient drop shadows: **Самокат** (dual-motor e-scooter), **Велосипед** (carbon urban bike), **Стрелка** (titanium chevron), **Точка**, or **Своё фото** (circular custom crop).
  - Non-blinking by default (pulsing ring is an optional toggle in Settings).
  - **Dynamic Headlight Beam** ahead of the vehicle that intensifies with speed, **Rear Crimson Brake Light** on hard deceleration, and radial **Dash Mode speed lines**.
- **3D Vector Maps, Traffic & Offline Storage (MapLibre Native)**:
  - OpenFreeMap Dark+, Liberty, Fiord, and CARTO Dark Matter styles (OSM-powered, no API keys required).
  - **3D Extruded Buildings** (`FillExtrusionLayer` from OpenMapTiles `render_height`) with `48°` camera tilt toggle.
  - **Traffic Layer**: optional live TomTom Traffic flow raster overlay (free key from `developer.tomtom.com`) with major-arteries OSM highlight fallback when no key is set or offline.
  - Personal Heatmap, GPX Route Guide overlay, Music Pin Markers (`♪`), and native offline vector tiles (`OfflineManager`).
- **Expanded Weather & Road-Ice Safety (Open-Meteo)**:
  - Tap the temperature pill on the map for the full sheet: surface verdict (`ГОЛОЛЁД`, `СКОЛЬЗКО`, `МОКРО`, `СИЛЬНЫЙ ВЕТЕР`, `СУХО`), cold-battery notice, **real measured factors** (no fabricated grip percentages!), feels-like temp, humidity, dew point, precipitation/snowfall, wind gusts + direction, visibility, pressure (mmHg), and 6-hour forecast.
- **Dashboard / HUD Mode & Enlarged Speedometers**:
  - 4 enlarged switchable gauges: **Спорт Дуга**, **Неон Призма**, **Стрелка**, **Цифры OLED** (default max `65 км/ч`, configurable `25..120 км/ч`).
  - Portrait & Landscape handlebar layouts, over-speed warning flash, OLED pixel shift, and **Hold-to-Stop** (~850 ms).
- **2 Hz GPS Telemetry, Crash Recovery & Quick Settings Tile**:
  - `500 ms` / `250 ms` high-frequency Foreground Service with `1 Hz` notification throttling.
  - Automatic recovery dialog for unfinished rides and a safe **Flowride** Quick Settings Tile.
- **Extended Analytics & Spotify-Style «Итоги года» (Year Wrapped)**:
  - Weekly/Monthly/All-time summaries, Mon–Sun activity bars, time-of-day chips, elevation gain, temperature extremes, streak, rider archetype, and Top-5 soundtrack songs.
  - 6-slide interactive story deck + `1080×1920` story PNG generator.
  - Seasonal **«Новый год ❄»** theme and gentle non-blocking snowfall (Dec 15 – Jan 10, always selectable in Settings).
- **Real-Only Default History & Debug Mode**:
  - Shows only real rides by default with zero test-ride clutter; enable **Debug Mode** in Settings for mock rides and ride-type filters.
- **Offline Local Music & Mi Smart Band 9 / Health Connect**:
  - Captures local music players (`MediaSession`) offline while filtering out Nothing OS widgets (`com.nothing.*`).
  - Lists already-bonded wearables (`TRANSPORT_LE`), launches Mi Fitness workouts (`com.xiaomi.wearable`), and imports HR samples via **Android Health Connect** (`1.1.0`).
- **8 Curated Dark Themes, Privacy & Export**:
  - **Титан**, **Монохром**, **Янтарь**, **Изумруд**, **Карбон**, **Полярный**, **Неон Лайм**, **Новый год ❄**.
  - Interactive Privacy Zone Map Picker, OSM/OSRM road-snapping, GPX / GeoJSON / PNG ride card export, full JSON backup/restore, and Tasker / NFC / Webhook triggers.

## Tech Stack

- Kotlin 2.0, Jetpack Compose, Material 3, Gradle 8.11.1, AGP 8.9.1
- Compile SDK 36, Target SDK 35, Min SDK 29
- MapLibre Native Android SDK `12.3.1`
- Room (SQLite, schema **v8** with migrations `1→2→3→4→5→6→7→8`)
- Android Health Connect `1.1.0`, Play Services Location, WorkManager, OkHttp, kotlinx.serialization

## Build & Test

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

## Releases

Download the latest APK from [GitHub Releases](../../releases).

## Credits

- Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors
- Vector tiles by [OpenFreeMap](https://openfreemap.org/) & [CARTO](https://carto.com/)
- Weather by [Open-Meteo](https://open-meteo.com/)
- Routing & map-matching by [OSRM](https://project-osrm.org/) / [routing.openstreetmap.de](https://routing.openstreetmap.de/)
- Optional live traffic tiles by [TomTom Traffic API](https://developer.tomtom.com/)

## License

MIT — see [LICENSE](LICENSE).
