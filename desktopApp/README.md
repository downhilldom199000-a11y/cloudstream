# CloudStream for Windows

This branch adds a native JVM/Compose Desktop application target to the CloudStream repository. It does not repackage the Android APK.

## Implemented in this branch

- Windows EXE and MSI packaging configuration.
- A desktop application shell with Home, Extensions, and Settings navigation.
- A provider selector and provider-specific Home catalogue with poster thumbnails, titles, category labels, and descriptions loaded from each title page.
- Provider-backed search, title details, movie/live stream extraction, and episode listing/stream extraction for series and anime.
- An inline in-app VLCJ player displayed inside the selected title page; the separate Player navigation tab has been removed. Opening a stream externally remains available as an alternative.
- Repository discovery and refresh through the shared extensions view model.
- Repository metadata persistence in the current Windows user's Java Preferences store.
- Extension package downloads with optional repository checksum verification.
- A conservative JVM loader for packages that contain compatible JVM bytecode and extend the shared `BasePlugin` API.
- A Windows GitHub Actions workflow that builds the installers and uploads them as an artifact.

## Known limitations

This is a desktop port foundation, **not yet a feature-complete CloudStream client**.

- The full Android provider browsing/search screens and homepage layouts have not been ported; the current UI provides provider homepage sections, basic provider search, and title detail/stream extraction workflows.
- Embedded playback uses VLCJ and requires a compatible 64-bit VLC/libVLC installation on Windows. The app does not currently bundle libVLC, so in-app playback depends on that runtime being installed and discoverable.
- Android DEX packages cannot be loaded by the JVM loader.
- Extensions depending on Android framework classes, Android resources, or the Android app's `Plugin` subclass are not compatible with the current desktop runtime. A JVM-compatible archive alone does not guarantee compatibility.
- General application settings and downloads do not yet have complete persistent Windows implementations.
- A successful CI package build verifies compilation and installer generation; it does not replace interactive testing on a Windows machine.

## Build on Windows

Requirements:

- JDK 17
- Android SDK (the shared Gradle project configures an Android target)
- WiX Toolset (required for MSI packaging)

From PowerShell at the repository root:

```powershell
.\gradlew.bat :desktopApp:run
.\gradlew.bat :desktopApp:packageReleaseExe :desktopApp:packageReleaseMsi
```

The CI workflow runs the packaging tasks on a Windows runner and uploads the generated EXE/MSI files as the `CloudStream-Windows-installers` artifact.

The desktop release packaging currently disables the Compose Desktop ProGuard shrinking step. The shared JVM dependency graph contains optional platform integrations (including GraalVM, Conscrypt, OpenJSSE, BouncyCastle, and RE2J) and references to excluded Material 2 classes; ProGuard treats these unresolved optional references as fatal. The release EXE/MSI tasks still run through the normal Compose Desktop packaging pipeline. Re-enable shrinking only after supplying and validating appropriate ProGuard rules against the complete desktop runtime.

## Extension compatibility

CloudStream's Android extension ecosystem is not automatically portable to desktop. This branch intentionally rejects Android DEX and Android-resource-dependent packages instead of reporting them as successfully loaded. Compatibility must be implemented and verified extension by extension.

## Playback

The Android application uses Android Media3/ExoPlayer. The Windows desktop target needs a separate desktop playback backend and an adapter for CloudStream's playback/provider contracts. The current desktop UI requests provider stream extraction and presents the stream in an inline VLCJ player on the title page. The system browser remains available as an external playback option.
