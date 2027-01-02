# MapFlip Architecture & Technical Design

This document details the system architecture, component boundaries, privacy guarantees, and design decisions of MapFlip.

---

## 1. Architectural Overview & Philosophy

MapFlip is designed as a **100% offline, privacy-first intent router** for Android. Its primary responsibility is intercepting map URLs and geo-intents from proprietary or web-based services (such as Apple Maps or DuckDuckGo) and redirecting them directly into native navigation apps on Android.

```mermaid
flowchart TD
    subgraph Inputs ["Input Channels"]
        A1["Web Link / Browser Click\n(ACTION_VIEW)"]
        A2["Android Share Sheet\n(ACTION_SEND)"]
        A3["Clipboard on Resume\n(ON_RESUME Banner)"]
        A4["Interactive Link Tester\n(In-App UI)"]
    end

    subgraph Entry ["Entry Point & Interception"]
        B["RedirectActivity\n(Translucent, NoHistory)"]
    end

    subgraph ParserLayer ["Universal Parser Pipeline"]
        C["UniversalMapParser\n(Strategy Pattern)"]
        C1["AppleMapsParser"]
        C2["GoogleMapsParser"]
        C3["OpenStreetMapParser"]
        C4["BingMapsParser"]
        C5["HereMapsParser"]
        C6["YandexMapsParser"]
        C7["WazeMapsParser"]
        C8["DuckDuckGoParser"]
        C9["PlusCodeParser\n(OLC Base20 Offline Decoder)"]
        C10["GeoCoordinateParser\n(RFC 5870, DMS, Decimal)"]
        C11["MapyMapsParser\n(Mapy.cz & Mapy.com)"]
    end

    subgraph Model ["Normalized Data Model"]
        D["ParsedLocation\n- Coordinates (Lat/Lon)\n- Query / Address\n- Waypoints (Multistop)\n- TravelMode (Drive/Walk/Bike/Transit)"]
    end

    subgraph Dispatcher ["Target Dispatcher"]
        E["NavigationIntentBuilder & NavigationLauncher"]
        F{"Pause Active?"}
        G["Forward Original URL\nto Default Browser"]
    end

    subgraph Targets ["Supported Navigation Apps (15 Destinations)"]
        H1["Google Maps"]
        H2["Waze"]
        H3["Organic Maps (FOSS)"]
        H4["CoMaps (FOSS)"]
        H5["OsmAnd / OsmAnd+ (FOSS)"]
        H6["Vela (FOSS)"]
        H7["Mapy.cz"]
        H8["HERE WeGo"]
        H9["Yandex Maps"]
        H10["Magic Earth"]
        H11["Citymapper"]
        H12["Komoot"]
        H13["TomTom AmiGO"]
        H14["Sygic"]
        H15["Locus Map / Pro"]
        H16["System App Picker"]
    end

    A1 --> B
    A2 --> B
    A3 --> B
    A4 --> C

    B --> F
    F -- "Yes" --> G
    F -- "No" --> C

    C --> C1 & C2 & C3 & C4 & C5 & C6 & C7 & C8 & C9 & C10 & C11
    C1 & C2 & C3 & C4 & C5 & C6 & C7 & C8 & C9 & C10 & C11 --> D

    D --> E
    E --> H1 & H2 & H3 & H4 & H5 & H6 & H7 & H8 & H9 & H10 & H11 & H12 & H13 & H14 & H15 & H16
```

---

## 2. Core Subsystems

### 2.1 Parser Pipeline (`UniversalMapParser`)
The parsing layer implements the **Strategy Pattern**. Each map source is an isolated, independently unit-tested implementation of `MapUrlParser`:

* **`AppleMapsParser`**: Parses `maps.apple.com`, `beta.maps.apple.com`, `maps.apple`, and `applemaps://` queries (`?q=`, `?ll=`, `?sll=`, `?address=`, `?saddr=&daddr=`, place slugs `/p/...`, `isShortLink`).
* **`GoogleMapsParser`**: Handles `maps.google.com`, `google.com/maps`, `goo.gl/maps`, and international ccTLD domains (`google.es`, `google.co.uk`, `google.fr`, etc.).
* **`OpenStreetMapParser`**: Extracts nodes, ways, relations, `?lat=&lon=`, `?marker=`, `#map=...&layers=...` hash fragments from `openstreetmap.org` / `osm.org`, and decodes `osm.org/go/` shortlinks completely offline via bit-interleaving.
* **`BingMapsParser`**: Parses `bing.com/maps` coordinates (`cp=`) and search queries.
* **`HereMapsParser`**: Supports path-based coordinates (`/l/lat,lon,zoom`) and query parameters (`map=lat,lon`).
* **`YandexMapsParser`**: Handles Yandex inverted coordinate order (`ll=lon,lat`).
* **`WazeMapsParser`**: Extracts destination coordinates from `waze.com/ul`, `live-map/directions` (including localized `/<locale>/live-map` paths), and `waze.com/location`.
* **`DuckDuckGoParser`**: Handles map search and directions links via Share Sheet, Clipboard detection, and interactive Link Tester.
* **`PlusCodeParser`**: 100% offline mathematical decoding of Open Location Codes (Google Plus Codes, Base20 algorithm) without network lookup.
* **`GeoCoordinateParser`**: Extracts standard `geo:` URIs (RFC 5870), Degree-Minute-Second (DMS), Degrees-Decimal-Minutes (DM), and decimal coordinate pairs (comma, semicolon, or space-separated, including >10 decimal places) with strict sanity filtering.
* **`MapyMapsParser`**: Parses `mapy.cz` and `mapy.com` coordinates (longitude first), searches, documented routes (including intermediate `waypoints`), and offline 6-bit delta-encoded `rc=` planner routes (`mrp`/`rp_c` travel modes).
* **`GoogleMapsShortLinkResolver`** (`play` flavor): Resolves opaque Google, Apple, and Mapy short links as well as Mapy place IDs (`source=...&id=...` via SSR `_escaped_fragment_`) off the main thread.

All parsers implement `MapUrlParser` (including `serviceName` and `analyticsId`) and share consistent URL extraction, punctuation stripping, and balanced parenthesis preservation via `trimExtractedUrl()`, ensuring coordinates or queries embedded inside text or parentheses (e.g. `(https://.../?q=Place+(City))`) remain valid. `UniversalMapParser.resolve()` performs URL extraction, service identification, and parsing in a single pass (`ResolvedMapUrl`), eliminating duplicate host checks across `NavigationLauncher` and `MainScreen`.

### 2.2 Navigation Intent Dispatcher (`NavigationIntentBuilder` & `NavigationLauncher`)
Translates the normalized `ParsedLocation` into platform-native intents and dispatches them consistently across `RedirectActivity`, `ClipboardBanner`, and `LinkTesterCard`:
1. **App-Specific Schemes**: Directly targets installed navigation apps via custom URI schemes and package targets (e.g. `geo:`, `google.navigation:`, `waze://`, `om://`, `cm://`, `yandexmaps://`, `citymapper://`, `komoot://`, `amigo://`, `com.sygic.aura://`, `https://wego.here.com/`, `https://mapy.cz/`). Both 2-point (`https://mapy.cz/route?start=&end=`) and multistop (`https://mapy.com/fnc/v1/route`) Mapy routes automatically convert coordinates to `lon,lat` order (`toMapyLonLat`).
2. **Travel Mode Preservation**: Carries over driving, walking, cycling, and public transit modes from source links into compatible navigation intents.
3. **Smart Fallback & Default Browser Resolution**:
   - **App Verification & Browser Fallback**: `NavigationLauncher` verifies app installation before launch, catches `ActivityNotFoundException`, displays a localized toast notice, and gracefully falls back to Google Maps, the system app chooser, or normalized web fallbacks (prioritizing the user's default browser via `MATCH_DEFAULT_ONLY`). Opaque short-link `WebFallback` URLs that a target app cannot resolve natively—verified per target via `<Service>Parser.canParse(fallbackUrl)` in `canTargetResolveWebFallbackNatively` (including `MapyMapsParser.canParse` for `MAPY_CZ`)—are routed directly to the default browser instead of being passed through to incompatible target apps.
   - **Async Short-Link & Place-ID Resolution (`play` flavor)**: Opaque share links from Google Maps (`maps.app.goo.gl/...`, `goo.gl/maps/...`), Apple Maps (`maps.apple/p/...`, `/place`), and Mapy (`mapy.cz/s/...`, `mapy.com/s/...`, plus Mapy place-ID links via `_escaped_fragment_` SSR metadata) are resolved asynchronously off the main thread (`redirectAsync` / `launchFromUiAsync`) through a bounded HTTPS-only redirect and SSR/meta-tag lookup restricted per ecosystem (`GoogleMapsShortLinkResolver`, with early exit on parseable `3xx` `Location` headers) and re-parsed into coordinates, search queries, or multistop directions when the selected target app cannot resolve them natively; the `foss` flavor compiles a no-op stub (`isSupported = false`) so it remains 100% offline with zero threading overhead.
   - **Multistop Waypoints, Loop Protection & Log Hygiene**: Multistop `waypoints` on `Navigation` and `Directions` are preserved for compatible target apps (`GOOGLE_MAPS`, `VELA`, `HERE_WEGO`, `YANDEX_MAPS`, `MAPY_CZ`). When launching the system chooser, MapFlip explicitly excludes itself via `Intent.EXTRA_EXCLUDE_COMPONENTS` to prevent recursive redirection loops. If `forwardOriginalUrl` rejects a non-HTTP(S) URI, only the URI scheme is logged (`Log.w`) to avoid leaking coordinates or query parameters.

### 2.3 Android 12+ Deep Link Verification (`DomainVerificationHelper`)
Android 12 (API 31+) restricts unverified HTTP/HTTPS link handling:
* MapFlip provides a visual **`SetupGuideBottomSheet`** that guides users through link activation in 3 numbered steps.
* **`DomainVerificationChecker` & Port Seam**: `DomainVerificationHelper` delegates to `DomainVerificationChecker` behind an injectable `DomainVerificationPort` (`AndroidDomainVerificationPort` in production). It inspects `hostToStateMap` in a single pass to determine whether declared domain hosts (36 hosts across supported map services) are verified or selected (`DOMAIN_STATE_SELECTED` / `DOMAIN_STATE_VERIFIED`) and exposes `hasEnabledLinks`.
* **Unified Settings Intent Fallback**: Both `SetupGuideBottomSheet` and `MapFlipTileService` share `buildLinkSettingsIntents` / `openLinkSettings`, opening `ACTION_APP_OPEN_BY_DEFAULT_SETTINGS` on API 31+ with automatic fallback to `ACTION_APPLICATION_DETAILS_SETTINGS` on OEM ROMs where the Open-by-default screen is unavailable.
* Live badge in the main screen reflects real-time link enablement status.

### 2.4 Pause Subsystem & Quick Settings Tile
* **`PreferencesRepository`**: Manages pause states (1 hour, 8 hours, until tomorrow morning 06:00 AM with timezone boundary arithmetic, or indefinitely) and reactive preferences via `StateFlow`.
* **`MapFlipTileService`**: System Quick Settings tile allowing 1-tap toggling of the pause state directly from the notification shade without launching the app.

---

## 3. Flavor Separation & Privacy Architecture

MapFlip is built with a strict separation between open-source distribution and store distribution:

| Feature / Property | `foss` Flavor (F-Droid & GitHub) | `play` Flavor (Google Play Store) |
|---|---|---|
| **Internet Permission** | **None** (`android.permission.INTERNET` omitted) | Declared for anonymous telemetry and on-demand short-link resolution (Google, Apple, Mapy) |
| **Telemetry Implementation** | **100% No-Op Stub** (`Analytics.kt` empty methods) | Lightweight HTTP dispatcher for self-hosted Aptabase |
| **Telemetry Payload** | Zero (no network sockets possible at kernel level) | Anonymous event name & app version (no coordinates or URLs) |
| **Google Play Services** | None | In-App Review API prompt only |
| **Monetization / Ads** | Zero | Zero |

### Kernel-Level Verification & Manifest Hardening
In the `foss` flavor, `aapt2 dump permissions` confirms that `android.permission.INTERNET` is completely absent. Because the Linux kernel does not assign GID 3003 (`AID_INET`) to the app's process, it is mathematically and physically impossible for the app to open network sockets. Both `:app` and `:baselineprofile` enforce `android:allowBackup="false"` and strict HTTPS-only `network_security_config.xml` (`cleartextTrafficPermitted="false"`), while exported components in `:app` (`MainActivity`, `RedirectActivity`, `MapFlipTileService`) are explicitly bounded and validated.

---

## 4. Testing & Quality Assurance

* **Unit Test Suite**: 280+ unit, integration, and Compose UI tests (Robolectric, `VersionConsistencyTest`, 26-locale `StringsTest`) covering parsers, timezones, encoding, locales, and domain verification.
* **Modern Edge-to-Edge & Precompiled Baseline Profiles**: `MainActivity` uses `enableEdgeToEdge()` without deprecated XML status/navigation bar color attributes, paired with checked-in ART Baseline & Startup Profiles (`baseline-prof.txt` / `startup-prof.txt` under `app/src/{fossRelease,playRelease}/generated/baselineProfiles/`) compiled by R8 into obfuscated release builds for fast cold starts.
* **Deterministic Dependency Locking**: `app/gradle.lockfile` and `baselineprofile/gradle.lockfile` lock all application, unit-test, and instrumentation compile/runtime classpaths across `play` and `foss` flavors for reproducible builds and supply-chain scanning.
* **Clean Code & Zero External Dependencies**: The core FOSS build relies solely on AndroidX and standard Kotlin/Compose libraries.
