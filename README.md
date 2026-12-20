# Flowride

Native Android ride tracker built for electric scooters with dual 3D map engines (**OpenFreeMap / MapLibre** + **Yandex MapKit Lite** live Russian traffic), minimalist cursor markers, high-rate **Drag Timer Mode**, honest winter road-ice & snow-depth diagnostics, enlarged custom speedometers, auto Day/Night maps, searchable Settings, GitHub Releases auto-updater, local music soundtrack logging, Mi Smart Band 9 / Health Connect sync, extended analytics, and Spotify-style **Year Wrapped**.

## Features

- **Spacious Map Tools Panel & Pinnable HUD**:
  - Wide 2-column Quick-Controls panel (`Камера`, `Приборка`, `Теплокарта`, `3D-здания`, `Пробки`, `Навигатор A → Б`, `Драг-замер`, seasonal `Итоги года`) with dimmed backdrop.
  - Tap **📌** on any tile to pin/unpin it to the map screen, and toggle **compact icon-only mode** for a clutter-free ride screen.
- **Minimalist Position Markers & Motion Effects**:
  - **Курсор** (default): sleek floating 2-facet geometric dart with soft ambient shadow (no bulky white plate).
  - **Точка + курс**: precision GPS dot with forward heading arc.
  - **Своё фото**: slim-bezel circular custom photo crop.
  - Dynamic **LED headlight beam**, **rear crimson brake light**, and **Dash Mode speed lines** (toggleable in Settings).
- **Dual Map Engine: Offline OSM 3D + Native Yandex MapKit Lite Live Traffic**:
  - **MapLibre / OpenFreeMap**: Dark+, Bright (day), Liberty, Fiord, and CARTO Dark Matter with **3D Extruded Buildings**, 1-tap **`2D`/`3D` tilt toggle**, subtle zoom-scaled house numbers, Personal Heatmap, GPX Guide overlay, and offline vector tile storage.
  - **Yandex MapKit Lite (`4.45.0-lite`)**: real native in-app **Russian live traffic layer** with live congestion score (requires a free key from `developer.tech.yandex.ru` → MapKit Mobile SDK).
  - **Auto Day/Night Map Switching**: offline astronomical sunrise/sunset calculator (`SolarTimeHelper`).
  - Lightweight **A → Б Navigator**: Photon/Nominatim Russian address search, long-press routing on map, OSRM bike polyline, and step-by-step turn instructions.
- **Dedicated Drag / Acceleration Timer Mode**:
  - High-rate GPS (`100 ms / 50 ms`, `GRANULARITY_FINE`) + live `GnssStatus` satellite counter and Hz badge.
  - Disciplines: `Всё сразу`, `0–20`, `0–30`, `0–40`, `0–50`, `0–60`, `100 м`, `200 м`, `400 м` with sub-tick linear interpolation, jitter protection, and saved personal bests.
  - Strict GPS quality warning whenever signal isn't ideal (`≤ 5 м`, fresh fix, `≥ 8` satellites).
- **Honest Weather, Snow Depth & Winter Battery Safety**:
  - **Open-Meteo** (`snow_depth` in cm, 24h snowfall, soil temperature, 24h freeze-thaw detection, sunrise/sunset, 6-hour forecast) + optional **Yandex Weather (Meteum)** API key.
  - Honest road-surface verdict accounting for city cleaning & reagents (zero fabricated percentages).
  - Explicit **cold-weather safety warning** to disable/minimize regenerative braking at `≤ 0°C` and warm the battery before charging.
- **Searchable Categorized Settings, Auto-Updater & Feedback**:
  - Instant search bar filtering across 7 collapsible category cards with live summaries.
  - Built-in **GitHub Releases auto-updater** (daily background check or manual button, APK download progress bar, `FileProvider` install).
  - Direct **Telegram feedback form** (`@gnomecore`).
- **Dashboard / HUD Mode & Enlarged Speedometers**:
  - 4 switchable gauges (**Спорт Дуга**, **Неон Призма**, **Стрелка**, **Цифры OLED**), configurable max scale (`25..120 км/ч`), over-speed warning, OLED pixel shift, and **Hold-to-Stop** (`~850 ms`).
- **2 Hz Telemetry, Analytics, Music & Wearables**:
  - `500 ms / 250 ms` Foreground Service, crash recovery dialog, **Flowride** Quick Settings Tile, **Back gesture** double-back exit/minimize protection.
  - Real-only default ride history (+ Debug Mode for test rides), **Year Wrapped** 6-slide stories (`1080×1920` PNG), **«Новый год ❄»** theme & snowfall.
  - Offline local music logging (filtering `com.nothing.*` widgets), Mi Smart Band 9 / Mi Fitness launcher & **Health Connect** (`1.1.0`) HR sync.
  - Privacy Zone Map Picker, OSM/OSRM road-snapping, GPX / GeoJSON / PNG card export, full JSON backup/restore, and Tasker / NFC / Webhook triggers.

## Tech Stack

- Kotlin 2.0, Jetpack Compose, Material 3, Gradle 8.11.1, AGP 8.9.1
- Compile SDK 36, Target SDK 35, Min SDK 29 (`arm64-v8a`, `armeabi-v7a`)
- MapLibre Native Android SDK `12.3.1` + Yandex MapKit Lite `4.45.0-lite`
- Room (SQLite, schema **v10** with migrations `1→2→3→4→5→6→7→8→9→10`)
- Android Health Connect `1.1.0`, Play Services Location, WorkManager, OkHttp, kotlinx.serialization

## Build & Test

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

## Releases

Download the latest APK from [GitHub Releases](../../releases) — or update directly inside the app under **Настройки → Обновления и обратная связь**.

## Feedback

Telegram: [@gnomecore](https://t.me/gnomecore)

## Credits

- Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors
- Vector tiles by [OpenFreeMap](https://openfreemap.org/) & [CARTO](https://carto.com/)
- Live Russian traffic & optional weather by [Yandex MapKit Lite](https://yandex.ru/maps-api/) & [Yandex Weather](https://yandex.ru/dev/weather/)
- Weather by [Open-Meteo](https://open-meteo.com/)
- Routing, geocoding & map-matching by [OSRM](https://project-osrm.org/) / [routing.openstreetmap.de](https://routing.openstreetmap.de/) / [Photon](https://photon.komoot.io/) / [Nominatim](https://nominatim.openstreetmap.org/)

## License

GNU General Public License v3.0 (GPL-3.0) — see [LICENSE](LICENSE).
