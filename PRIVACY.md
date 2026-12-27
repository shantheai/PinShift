# PinShift Privacy Policy

Last updated: December 2026

PinShift is designed to keep your saved data on your device without requiring an account or operating any PinShift-owned backend servers.

## 1. Local Data Storage

PinShift stores the following data locally on your device:
- **Saved Favorites, Custom Routes, and Simulation History** in a local Room database (`pinshift_local.db`)
- **Simulation Settings and Last Selected Coordinates** in Jetpack DataStore (`pinshift_settings.preferences_pb`)

History is automatically pruned to the most recent 100 entries. You can delete individual favorites, routes, or clear history at any time inside the **Saved** tab.

## 2. Android Backup & Device Transfer

Cloud backup is **disabled** (`backup_rules.xml` and `data_extraction_rules.xml`) so your plaintext simulation history and saved coordinates are never uploaded to Google Drive. On Android 12+, direct device-to-device transfer preserves `pinshift_local.db` (and its WAL/SHM files) and `datastore/pinshift_settings.preferences_pb`.

## 3. Third-Party Network Requests

PinShift communicates with OpenStreetMap services using a unified `User-Agent` header (`PinShiftAndroid/1.0 (https://github.com/shantheai/PinShift)`):
- **OpenFreeMap Vector Tiles (`tiles.openfreemap.org`)** (Vector Map / Detailed Street / Dark Vector layers and Hybrid labels) and **Esri ArcGIS Imagery (`server.arcgisonline.com`)** (Satellite Hybrid imagery layer): Map tile requests reveal the approximate map area you are viewing.
- **OpenStreetMap Nominatim (`nominatim.openstreetmap.org`)**:
  - **Place Search**: Sends the text query you type into the search bar.
  - **Automatic Reverse-Geocoding**: Enabled by default to resolve human-readable place names for the selected coordinates (rate-limited to ≥ 1.1 seconds between calls with local caching). You can disable automatic reverse-geocoding at any time in **Settings → Privacy & Geocoding**.
- **OpenStreetMap FOSSGIS Routing (`routing.openstreetmap.de`)** and **OSRM Demo Fallback (`router.project-osrm.org`, driving only)**: When creating or launching a Route with **Drive**, **Cycle**, or **Walk** selected, your placed route stops are sent to compute a road-following path (rate-limited and cached locally). Select **Direct** in Route mode to use straight lines without routing requests.

## 4. System-Wide Mock Location Injection

When you start a simulation, PinShift injects fabricated GPS fixes system-wide via Android's `LocationManager` test providers (`GPS`, `NETWORK`) and Google Play Services `FusedLocationProviderClient` mock mode. Other apps on your device that request location will receive these simulated coordinates while the service runs. When you grant location permission, PinShift may read your device's current location locally to center the map on first launch or when you tap the recenter button; if **Auto Reverse-Geocode** is enabled, those selected coordinates are also sent to Nominatim to display a place label.

## 5. Contact

Questions or issues can be reported at [github.com/shantheai/PinShift](https://github.com/shantheai/PinShift).
