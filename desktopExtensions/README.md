# Desktop extension rebuilds

This module contains JVM rebuilds of providers from [Abodabodd/re-3arabi](https://github.com/Abodabodd/re-3arabi).

## Current pilot
- Asia2TV 2 provider source adapted from upstream Kotlin.
- Android annotation discovery is replaced with an explicit desktop Plugin entry point.
- Output is a .cs3 archive containing JVM bytecode and a manifest.

Build from repository root:

    .\gradlew.bat :desktopExtensions:packageAsia2tvDesktop

Output: desktopExtensions/build/desktop-packages/Asia2tv-Desktop.cs3

The package still requires a real runtime smoke test before being marked compatible.
Upstream source: Abodabodd/re-3arabi, directory Aia2tv 2, version 5.