# CloudStream for Windows

This fork is being prepared as a Windows desktop distribution of CloudStream. The Android application in `:app` remains part of the project and is not replaced by the desktop target.

## Current implementation status

- [x] A dedicated `windows-desktop-port` development branch.
- [x] Compose Desktop packaging configured for Windows EXE and MSI installers.
- [x] A Windows GitHub Actions workflow that attempts to build and upload both installers.
- [ ] A desktop application shell connected to CloudStream's existing screens and navigation.
- [ ] Windows-compatible media playback and playback controls.
- [ ] Persistent Windows storage, settings, and downloads.
- [ ] Extension discovery, loading, and runtime compatibility verification.
- [ ] End-to-end tests on a Windows machine.

The current desktop entry point is still a small Compose sample. Installer configuration is not proof that the application is feature-complete or that it builds successfully. The first Windows Actions run must be checked before publishing any installer.

## Build locally on Windows

Requirements:

- JDK 17
- Android SDK with platform 37 (the shared Gradle project configures an Android target)
- WiX Toolset (required by Compose Desktop MSI packaging)

From PowerShell at the repository root:

```powershell
.\gradlew.bat :desktopApp:run
.\gradlew.bat :desktopApp:packageReleaseExe :desktopApp:packageReleaseMsi
```

The CI workflow uses the same packaging tasks and uploads the generated EXE/MSI files as a workflow artifact.

## Extension compatibility

The shared extension API is built around JVM-compatible code, which gives this project a useful starting point. However, extensions that call Android framework APIs, Android services, Android UI classes, or Android-only media APIs will not automatically work on Windows. Compatibility must be measured extension by extension, with desktop adapters added where practical. No claim of full Android extension compatibility is made at this stage.

## Playback

CloudStream's Android player is based on Android Media3/ExoPlayer. A Windows desktop player backend and an adapter for the app's playback contracts are still required. Until that work is implemented and tested, this fork should be considered a desktop build foundation, not a working streaming client.
