# InviScan (Kotlin Multiplatform)

Rewrite of the Flutter app in `../inviscan` using Kotlin Multiplatform + Compose Multiplatform.
Targets: Android and Desktop (JVM: Linux, Windows, macOS).

## Build

```bash
./gradlew :composeApp:run              # desktop
./gradlew :composeApp:desktopTest      # unit tests
./gradlew :composeApp:assembleDebug    # Android APK
```

Gradle 9.5.1 (AGP 8.13 is not compatible with Gradle 9.6+; moving past 9.5 needs AGP 9, which splits the Android app into its own module).

Scheduled scans and the command line (`inviscan --monitors`, `inviscan --scan <domain>`) are described in
[docs/MONITORS.md](docs/MONITORS.md).

A program profile or a monitor can have a weekly testing window with a time zone: scans wait for it, pause when it closes
and continue in the next one.

The installers use the icons in `composeApp/icons` and `composeApp/src/desktopMain/resources/inviscan.png`.

## Layout (`composeApp/src`)

- `commonMain`: models, `util/` (validation, scope matcher, profile args, tool manifest), `service/` (scan pipeline, prober, installer), `repository/`, `i18n/` (pt-BR + en, generated from the Flutter ARB files), `platform/` (interfaces), `ui/`.
- `jvmCommon`: JVM implementations shared by Android and desktop (process runner, files, HTTP, zip/tar.gz, sha256).
- `desktopMain` / `androidMain`: entry points, environment paths, preferences.
- `appResources/common/wordlists/ffuf/wordlist.txt`: ffuf wordlist (same 114,442 entries as the Flutter app).

## Port status

Done: models, utils, scan pipeline (subfinder, assetfinder, crt.sh, ffuf, DNS with wildcard detection, httprobe, native prober, gowitness; in the custom preset also httpx and, only on desktop, naabu and nuclei), tool installer, repositories, pt/en strings, desktop + Android wiring, UI (profile editor, settings with tools and per-stage commands, scan detail), unit tests.

Android: tool binaries ship as `jniLibs/arm64-v8a/lib<tool>.so` (gitignored; fetch with `tool/fetch_android_tools.sh`, sha256 checked against `ToolManifest.kt`), the ffuf wordlist is a bundled asset copied to app storage on start, app icon included.

Pending:
- Run the APK on a device/emulator (arm64) and check the scan end to end.
- Release: `.github/workflows/release.yml` builds .deb (x64, arm64), .msi (x64) and .dmg (arm64, x64) on `v*` tags (untested on CI) and publishes them with `SHA256SUMS.txt` after all of them are ready. The tag must match `appVersion` in `composeApp/build.gradle.kts`; raise `appVersionCode` too. The `android` job builds a signed APK when the secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` exist (locally: set `INVISCAN_KEYSTORE*` env vars and run `assembleRelease`).
