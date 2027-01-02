## 1.5.12
- Faster Cold Starts & Direct Redirects: Added precompiled ART Baseline and Startup Profiles covering the main screen and map-link hotpath
- More Reliable Link Settings Handoff: Unified setup guide and Quick Settings tile domain checks and settings intent fallback chain across OEM Android builds
- Reproducible Builds & Supply-Chain Hardening: Enabled deterministic Gradle classpath dependency locking and aligned store metadata

## 1.5.11
- Mapy Short-Link & Fallback Routing: Foreign short links (Google Maps, Apple Maps) now resolve properly or fall back cleanly to the default browser when Mapy.cz is selected as target app
- Mapy 2-Point Routes: Origin and destination coordinates without intermediate waypoints are now properly converted to `lon,lat` order for `mapy.cz/route`

## 1.5.10
- Mapy Routes & Multistop Waypoints: Decodes Mapy `rc=` planner routes and travel modes (`mrp`/`rp_c`), preserving intermediate waypoints for Google Maps, Vela, HERE WeGo, Yandex Maps, and Mapy.cz
- Mapy Place-ID Resolution: Resolves `mapy.com`/`mapy.cz` place-ID links (`?source=...&id=...`) and POI short links via HTTPS into exact coordinates and place names
- Strict Offline Build Isolation: `rc=` route and waypoint decoding runs 100% offline in the FOSS flavor without `INTERNET` permission (inspired by @brozkeff)

## 1.5.9
- Expanded Short-Link Resolution: Opaque Apple Maps (`maps.apple/p/...`, `/place`) and Mapy (`mapy.cz/s/...`, `mapy.com/s/...`) share links are now resolved asynchronously via HTTPS with strict per-ecosystem host isolation alongside Google Maps short links
- OpenStreetMap & Apple Maps Parsing: Added support for `#map=...&layers=...` hash fragments, `?lat=&lon=` and `?marker=` parameters on OpenStreetMap, and `?sll=` coordinates on Apple Maps
- Strict Offline Build Isolation: The FOSS flavor retains a pure offline no-op stub with zero `INTERNET` permission

## 1.5.8
- Google Maps Short-Link Resolution for Non-Google Apps (Play Flavor): Opaque share links (`maps.app.goo.gl/...`, `goo.gl/maps/...`) are now resolved asynchronously on demand in the `play` build via HTTPS-only Google redirects so Waze, Organic Maps, OsmAnd, and other apps receive exact coordinates or place queries (thanks to @wewark, PR #29)
- Strict FOSS Isolation & Performance: The `foss` flavor remains 100% offline with a no-op stub and zero `INTERNET` permission; `play` resolution runs off the main thread (`redirectAsync` / `launchFromUiAsync`) with early exit as soon as a `3xx` `Location` header parses into a destination

## 1.5.7
- Expanded Localization to 26 Languages: Added Czech, Slovak, Finnish, Ukrainian, Hungarian, and Greek (including native Android per-app language selection)
- Extended Test Coverage: Added subtitle formatting, placeholder, and registry consistency tests across all 26 supported languages

## 1.5.6
- More Reliable Share Sheet Extraction: Now handles formatted `CharSequence` (`SpannableString`) extras as well as `ClipData` text and URI fallbacks
- Expanded Link & Domain Support: Added support for `maps.apple` short links, `beta.maps.apple.com`, localized Waze live-map paths (`/<locale>/live-map`), `www.here.com`, root `maps.yandex.*` links, and `en.mapy.cz`/`de.mapy.cz` with stricter host validation
- Smarter Short-Link Fallback: Unresolvable short links from other providers are forwarded directly to the default browser instead of being passed as literal search queries to target apps; refined launch failure telemetry

## 1.5.5
- Faster Single-Pass Link Resolution: `UniversalMapParser.resolve()` unifies URL extraction, service identification, and parsing into a single pass
- Modern Edge-to-Edge Theming: Removed deprecated XML status bar and navigation bar attributes (handled directly via `enableEdgeToEdge()`)
- Security & Manifest Hardening: Added strict network security config and `allowBackup="false"` to the `:baselineprofile` module and documented component export boundaries

## 1.5.4
- More Reliable Clipboard Detection: Re-checks the clipboard once the window gains focus (fixing Android 10+ timing issues on app switch) and falls back to URI and `coerceToText` ClipData items
- Improved Google Maps Parsing: Accepts copied Google Maps links even without a leading `https://` scheme
- Better Link Tester Feedback: Displays a toast when tapping Paste while the clipboard is empty or inaccessible

## 1.5.3
- Expanded Coordinate & Link Parsing: Offline decoding of OpenStreetMap short links (`osm.org/go/...`), support for Degrees and Decimal Minutes (DM), space-separated coordinates, and high-precision coordinates (>10 decimal places)
- Improved Link Tester: Displays the detected map service and clearly indicates when an input is not recognized as a supported map link
- Error Handling & Reliability: Added toast feedback for failed share-sheet redirects, guarded Quick Settings tile launches, read-only pause state checks, unified service detection, and format-string validation tests across all 20 languages

## 1.5.2
- Security & Privacy: Redacted full URIs in warning logs for rejected non-web links and hardened release workflow environment handling
- Documentation: Updated architecture and changelog documentation

## 1.5.1
- More Reliable Redirection: Improved package pinning for Mapy.cz short links and direct browser handoff for web fallbacks
- Cleaner App Picker: MapFlip is consistently excluded from the system chooser to prevent redundant self-redirection
- Internal Improvements: Simplified architecture, clearer responsibilities, and expanded unit test coverage

## 1.5.0
- Improved Link Detection: More reliable interception of HERE share links (`share.here.com`) and integer Google Maps coordinates
- Smarter Fallback Handling: Unified app installation checks and fallback routing in Clipboard Banner and Link Tester
- Enhanced Reliability: Stricter host matching, safer Plus Code length validation, and cleaner state initialization
- Performance Optimization: Dedicated Baseline Profile (`:baselineprofile`) for faster cold startup and instant link redirection
- Internal Improvements: Improved error logging and dead-code cleanup

## 1.4.4
- Improved Redirection: Optimized detection of map links, routes, and waypoints
- More Precise Locations: More reliable handling of addresses, coordinates, and map views
- Enhanced Stability: Bug fixes and smoother handoff to preferred navigation apps
- Interface Refinements: Better usability and automatic settings adjustments

## 1.4.3
- Enhanced Robustness: Clock-skew protection and immediate synchronous storage for first install timestamp
- Repository Hygiene: Added pull request template and optimized workflow triggers
- Documentation Polish: Updated contribution guidelines covering 20 languages and regional variants
- General Improvements: Internal stability optimizations and code cleanups

## 1.4.2
- Dynamic Subtitle Adjustment: Reliable display of the selected target app in the subtitle across all languages (including Japanese, Chinese, Korean, Arabic, Russian)
- Improved Link Detection: Consistent punctuation and balanced parentheses handling across all supported map services
- Enhanced Reliability: Improved parsing robustness and null-safety for Mapy.cz and Mapy.com links
- Internal Improvements: Cleaned up build configuration and faster package resolution

## 1.4.1
- Broader Link Support: Improved handling for Plus Code web links (`plus.codes`), Waze short links (`ul.waze.com`), and labeled Geo URIs
- Smarter App Handoff: More reliable package detection for multi-edition map apps and improved address search routing for Komoot
- UI & Localization Polish: Dynamic subtitle matching your selected navigation app, expanded clipboard service labels, and refined translations

## 1.4.0
- Improved App Picker: The navigation app list in settings is now smoothly scrollable and fully accessible across all screen sizes
- Smarter Redirection: More reliable validation of shared text and improved handoff to your default browser and web fallbacks
- Usability & Polish: Enhanced keyboard navigation (ESC), larger touch targets, and unified status colors

## 1.3.10
- Enhanced Reliability: Improved background processing and more stable link redirection
- General Improvements: Internal optimizations and bug fixes for a smoother experience

## 1.3.9
- New Navigation App: Mapy.cz can now be selected as your preferred navigation app
- Better Detection: Improved support for international Google Maps links
- Enhanced Reliability: Safer and more stable link redirections
- Detail Polish: Full multilingual subtitle coverage and bug fixes

## 1.3.8
- More reliable redirection: Improved detection and smoother handoff to your preferred navigation app
- Faster response: Smoother processing and optimized background operations
- General improvements: Stability fixes for an even better experience

## 1.3.7
- Improved Reliability: More accurate location detection and optimized map link redirection
- Expanded Language Support: Enhanced translations and regional language options
- Stability Improvements: Bug fixes for an even smoother experience

## 1.3.6
- Improved Reliability: Optimized background detection and redirection for map links
- Stability Improvements: Bug fixes and refinements when handling shared locations and routes
- Performance Polish: Smoother user interface and general optimizations

## 1.3.5
- New Map Service: Added support for Mapy.cz and Mapy.com web links
- Accurate Coordinates: Locations, searches, and routes from Mapy are parsed directly and offline
- Guaranteed Privacy: 100% offline with zero network permissions

## 1.3.4
- New Navigation Apps: Added support for CoMaps and Vela
- Improved App Selection: Installed navigation apps are now displayed first in settings
- Optimized Redirection: More reliable formatting and target routing for map links

## 1.3.3
- More Reliable Navigation: Improved handover of locations and routes to external navigation apps
- Preserved Location Details: Place names remain visible even when turn-by-turn directions are selected
- Stability Improvements: Smoother and more dependable map link handling

## 1.3.2
- Improved Localization: Full translations for all 20 languages and optimized Norwegian system language detection
- Enhanced Stability: Robust geographic coordinate validation and safe fallback for malformed map links
- Detail Improvements: More reliable web fallback opening in browser

## 1.3.1
- Refined Interface: Faster loading and even smoother navigation
- Enhanced Reliability: More robust automatic detection and redirection of shared map links
- Detail Improvements: Optimized app version recognition and general bug fixes

## 1.3.0
- Choose Your Navigation App: Support for 12 map apps (incl. Organic Maps, OsmAnd, Waze) and system picker
- Broader Support: Intercepts Apple Maps, Google Maps, OpenStreetMap, Bing, DuckDuckGo, HERE WeGo, Yandex Maps, GPS coordinates & Plus Codes
- Travel Modes: Preserves driving, walking, cycling, and public transit routes
- Setup Guide: Step-by-step assistance for link verification on Android 12+
- System Integration: Themed monochrome icon & Quick Settings tile

## 1.2.22
- Visual Setup Guide: An easy step-by-step guide showing how to unlock web links directly for your preferred maps app
- Clear Status Overview: See at a glance how many map links are active and whether any need to be added
- Quick Alternatives: Helpful tips for opening map links instantly via the share menu or clipboard without extra setup

## 1.2.21
- New Navigation Apps: Now supports Sygic and Locus Map (including Locus Map Pro)
- DuckDuckGo Maps: Intercepts map and directions links shared from DuckDuckGo
- Seamless Web Search: Regular web search queries continue to open directly in your browser
- Accurate Handoff: Reliable transfer of coordinates and destinations to offline navigation apps

## 1.2.20
- New Navigation Apps: Now supports Magic Earth, Citymapper, Komoot, and TomTom AmiGO
- Smarter Detection: Intercepts Google Maps links, raw coordinates, and Plus Codes
- Travel Modes: Preserves walking, cycling, and public transit navigation
- Android 13+ Integration: Themed monochrome app icon and per-app language settings
- Reliability: Subtle redirection notification and smart fallback if a target app was removed

## 1.2.19
- Legal & Transparency: Added Legal Notice (Impressum) link next to Privacy Policy in footer
- Localization: Localized legal notice title across all 19 supported languages
- User Interface: Refined footer layout with clean direct links

## 1.2.18
- Quick Settings: Tile now reflects setup status ("Setup required") and navigates to system settings
- Clipboard: Fixed non-map URL false positives, added strict validation & launch error toast
- Pause Mode: Night pause before 6 AM now correctly stops at 6 AM of the same morning
- Quality: Expanded test suite to 81 unit tests (timezones, date boundaries, character encoding)

## 1.2.17
- UX: Added status badges ("Installed" / "Not installed") in target app picker
- Accessibility: Increased touch target for "Paste" button in Link Tester to 48 dp
- GPS Precision: Optimized coordinates formatting to 6 decimal places (~11 cm)
- Map Services: Added HERE WeGo and Yandex Maps as target apps and unified multi-map parsing
- Open Source: Added GitHub issue templates for bug reports and feature requests

## 1.2.16
- Security & Open Source Hygiene: Completely decoupled telemetry credentials (Aptabase Ingest Key & Host) from public source code into secure build configurations
- Resilience & Reliability: Graceful no-op fallback for telemetry when credentials are omitted in test or fork builds

## 1.2.15
- Stability & Crash Prevention: Shielded all clipboard interactions in the Link Tester against empty data or permission boundaries
- GPS Precision: Enhanced coordinate formatting to 6 decimal places (~11 cm accuracy) for pinpoint navigation
- Complete Localization: Localized action banners, screen reader labels, and toasts across all 19 supported languages
- Seamless Redirects: Suppressed exit transitions for invisible link forwarding
- Parser Hardening: Improved web fallback handling for special characters in map URLs

## 1.2.14
- Stability Fix: Fixes a critical crash on application launch when a temporary pause period had expired
- Resilience: Hardened system service and clipboard access during startup

## 1.2.13
- Automatic Clipboard Detection: Instantly detects copied map links upon opening the app and provides a 1-tap banner to launch them in your preferred navigation app
- Refined User Interface: Cleaned up status layout and improved readability in pause mode
- Polish & Reliability: Enhanced link handling verification for modern Android versions and overall performance tuning

## 1.2.12
- Stability & Performance: More reliable background processing and improved app responsiveness
- Enhanced Compatibility: Refined link redirection for modern Android versions and third-party map apps
- Polish: General quality improvements and optimizations under the hood

## 1.2.11
- Stability & Performance: More reliable background processing and improved app responsiveness
- Enhanced Compatibility: Refined link redirection for modern Android versions and third-party map apps
- Polish: General quality improvements and optimizations under the hood

## 1.2.10
- Direct Share Support: Share map links directly from WhatsApp or browsers to MapFlip via the Android share menu to open them instantly in your preferred navigation app
- Smarter Link Tester: Automatic clipboard detection on expand plus new buttons to share and quickly clear inputs
- More Map Services: Added support for HERE WeGo and Waze web links, as well as HERE WeGo and Yandex Maps as target navigation apps

## 1.2.9
- Link Tester Clipboard Support: Converted destination links can now be copied directly to the clipboard by tapping the link box or using the dedicated "Copy link" button
- Enhanced Workflow: Easily share and export converted navigation URLs
- Complete localization for all 20 supported languages

## 1.2.8
- Dynamic Link Tester: The test button label now automatically adapts to your selected navigation app (e.g. "Test in Waze", "Test in Organic Maps", "Test in OsmAnd")
- Reliable Intent Fallback: Fixed an issue where redirecting to third-party navigation apps (such as Waze or OsmAnd) could incorrectly fall back to Google Maps
- Enhanced Compatibility: Automatic detection of app variants (e.g. OsmAnd+)

## 1.2.7
- Choose Your Navigation App: Select your preferred maps app in Settings (e.g. Google Maps, Waze, Organic Maps, OsmAnd) or choose to be asked every time
- More Map Services: Now also seamlessly handles links from Bing Maps, OpenStreetMap, and Yandex Maps
- Refined Look: Streamlined settings layout and updated setup guide

## 1.2.6
- Improved Reliability: Enhanced coordinate pin dropping and Apple ID location parsing for navigation apps
- Accessibility & Ergonomics: Optimized TalkBack screen reader support and larger touch targets
- Architecture Modernization: Centralized reactive preferences and state management

## 1.2.5
- Appearance Theme Option: Choose between System default, Light, and Dark mode in Settings
- Cleaner Home Screen: In-app Link Tester is now collapsible to keep the layout tidy
- Streamlined Experience: Refined setup guidance and settings overview
- Complete localization for all 20 supported languages

## 1.2.4
- Cleaner Home Screen: Key status information and pause control right at a glance
- New Settings & Info Menu: Quick access to language options, help, privacy info, and support
- Enhanced Look & Feel: Refined colors, typography, and contrast for both light and dark themes

## 1.2.3
- Smarter Link Detection: Automatically detects even more shared Apple Maps links, navigation routes, and chat messages
- In-App Link Tester: Paste and test any Apple Maps link directly inside the app with a single tap
- 6 New Languages: Added support for Korean, Simplified Chinese, Traditional Chinese, Arabic, Russian, and Indonesian (20 languages total)
- Haptic Feedback: Subtle touch vibrations when interacting with buttons and switches

## 1.2.2
- Modernized user interface: Added premium typography styling and subtle glassmorphic borders to cards
- Improved animations: New animated pulsing radar status indicator for active redirects
- Responsive layouts: Centered and scaled column presentation for tablets, foldables, and landscape mode
- Dialog ergonomics: Modal sheets and dialogs can now be dismissed using physical ESC key and backdrop clicks

## 1.2.1
- Improved Quick Settings Tile: Tapping the active tile now collapses the shade and opens the app directly showing the pause duration options
- Quick One-Tap Resume: Tapping a paused tile continues to instantly reactivate the app with a single click
- Internal gradle cleanups

## 1.2.0
- New feature: Temporarily pause redirect (for 1 hour, 8 hours, or until next morning) with automatic reactivation
- Pause state details are now shown in the Quick Settings Tile
- Internal improvements and cleanups

## 1.1.6
- New feature: Temporarily pause redirect (for 1 hour, 8 hours, or until next morning) with automatic reactivation
- Pause state details are now shown in the Quick Settings Tile

## 1.1.5
- Introduced static VersionCode for reliable reproducible builds
- Internal stability updates for the build process

## 1.1.4
- Optimized build configuration for reproducible builds (JDK 21, dependenciesInfo)
- Internal adjustments

## 1.1.3
- Added graphic assets and store metadata
- Internal cleanup of resources

## 1.1.2
- Internal security updates for build processes
- Metadata updates to prepare for release distribution

## 1.1.1
- Cleaned up settings: simplified the menu and improved readability
- Expanded build configuration

## 1.1.0
- Added direct rating button to easily rate the app
- Added a clear privacy note in the app (100% local, no data tracking)
- Optimized store description for better visibility

## 1.0.9
- Link Tester now displays in the correct language – including English, Japanese, and all others
- Paste button label no longer gets squashed, regardless of translation length

## 1.0.8
- Added in-app Link Tester & Clipboard button for quick link testing
- Improved stability and robustness for link conversions

## 1.0.7
- Added Quick Settings Tile for the Android notification shade
- Quickly pause and resume redirects directly from control center

## 1.0.6
- Added in-app multi-language support for all 14 store languages
- Automatic system language detection with easy language picker menu

## 1.0.5
- Fixed browser forwarding for paused links on modern Android versions
- Reliable opening of original map links when paused

## 1.0.4
- Fixed an issue when opening links while redirect is paused
- Seamlessly opens Apple Maps links in web browser when paused

## 1.0.3
- Added in-app pause toggle switch to temporarily suspend redirects
- Status indicator now highlights paused state

## 1.0.2
- Improved recognition of map links shared in chat apps and messages
- Added support for route links with start and destination locations
- Faster and even more reliable redirect to Google Maps

## 1.0.1
- Added direct feedback button to report issues and suggestions
- New pulsing indicator visualizes active background service status
- Improved overall performance and stability

## 1.0.0
- Initial release of MapFlip
- Automatically redirect Apple Maps links to Google Maps
- Runs completely invisibly in the background
- Privacy-friendly with no data collection
