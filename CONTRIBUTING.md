# Contributing to MapFlip

Thank you for your interest in contributing to MapFlip!

## Local Development

1. Clone the repository:
   ```bash
   git clone https://github.com/thefraggle/mapflip.git
   cd mapflip
   ```
2. Build the FOSS debug APK:
   ```bash
   ./gradlew assembleFossDebug
   ```
3. Run unit tests:
   ```bash
   ./gradlew test
   ```

Debug and unit-test builds work out of the box without any extra signing setup. Only locally signed release builds require copying [keystore.properties.example](keystore.properties.example) to `keystore.properties` (git-ignored). For system design details, see [Architecture & Technical Design](docs/ARCHITECTURE.md).

## Pull Request Guidelines

- **Branch naming:** `feature/your-feature` or `fix/your-fix`.
- **Commit messages:** Follow [Conventional Commits](https://www.conventionalcommits.org/) (e.g., `feat: ...`, `fix: ...`, `docs: ...`).
- Ensure all tests pass locally before opening a pull request.
- Add or update unit tests for any new parser or feature.

## Translations

MapFlip supports 25 languages across 26 regional options (including Brazilian and European Portuguese, as well as Simplified and Traditional Chinese). Translations are managed in [Strings.kt](app/src/main/java/de/goork/mapflip/ui/Strings.kt) and registered in [locales_config.xml](app/src/main/res/xml/locales_config.xml). Corrections and new language additions are always welcome!
