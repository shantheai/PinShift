# PinShift

PinShift is an Android GPS location simulator built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, and MapLibre Android (`org.maplibre.android`).

## Features

- **Static Pin Mode** with optional natural drift and configurable accuracy/altitude
- **Virtual Joystick Mode** with live heading/intensity control, cardinal haptic ticks, and cruise lock
- **Multi-Point Route Playback** with road-following OSRM routing (`Drive`, `Cycle`, `Walk`, or `Direct`) and `One Way`, `Loop`, and `Ping-Pong` modes (up to 500 waypoints)
- **Saved Locations & History** to store, edit, label, and re-launch favorite locations and simulation history (automatically pruned to the latest 100 entries)
- **Vector & Hybrid Maps** powered by MapLibre Android (`org.maplibre.android`, OpenGL ES) with OpenFreeMap vector styles (`Liberty`, `Bright`, `Dark`) and Esri ArcGIS `World_Imagery` Satellite Hybrid (smooth overzoom up to zoom 22)
- **Silent Notification Panel Control** (`IMPORTANCE_MIN`) that stays inside the pull-down shade with **Pause/Resume** and **Turn Off** actions routed via `BroadcastReceiver` for reliable dismissal

## System-Wide Mock Location Disclosure

PinShift injects simulated coordinates **system-wide** using two Android channels simultaneously:
1. `LocationManager` test providers (`GPS_PROVIDER` and `NETWORK_PROVIDER`)
2. Google Play Services `FusedLocationProviderClient` mock mode (when available)

Any app on the device requesting location updates while PinShift is active will receive the simulated coordinates. Android automatically flags these fixes as mock locations; some apps may detect or ignore them.

## Device Setup

1. Enable **Developer Options** on your Android device (Settings → About phone → tap **Build number** 7 times).
2. Open **Settings → System → Developer options → Select mock location app** and choose **PinShift**.
3. Open PinShift, grant **Location** permission, and (on Android 13+) grant **Notifications** permission to use the silent pull-down panel controls.

## Building & Signing

- **Debug APK**: `./gradlew :app:assembleDebug`
- **Unit Tests**: `./gradlew :app:testDebugUnitTest`
- **Release APK** (R8 shrinking enabled): requires environment variables pointing to your upload keystore (`keyAlias = "upload"`):
  ```bash
  KEYSTORE_PATH=/path/to/release.jks \
  STORE_PASSWORD=your_store_password \
  KEY_PASSWORD=your_key_password \
  ./gradlew :app:assembleRelease
  ```
- **CI Workflows**:
  - `.github/workflows/build-release-apk.yml`: runs on `v*` tags and manual dispatch (`workflow_dispatch`), signs with GitHub Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`), and publishes the release APK.
  - `.github/workflows/build-apk.yml`: manual-only (`workflow_dispatch`) debug prerelease builder. Optionally set `DEBUG_KEYSTORE_BASE64` for consistent tester signatures across updates.

> **Note on `namespace`**: `applicationId` is `com.aistudio.pinshift.vrktmz`, while `namespace` remains `com.example` to preserve generated `R` class and platform directory compatibility. Intent actions are scoped to `BuildConfig.APPLICATION_ID`.

## Privacy & License

- See [`PRIVACY.md`](PRIVACY.md) for data storage, optional cloud backup, and third-party network disclosures.
- Licensed under the [MIT License](LICENSE).
- Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors; vector styles by [OpenFreeMap](https://openfreemap.org/); satellite imagery by Esri/Maxar; rendered with [MapLibre Native Android](https://github.com/maplibre/maplibre-native).
