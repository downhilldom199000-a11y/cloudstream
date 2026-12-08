package com.lagradost.cloudstream4

import androidx.compose.runtime.Composable
import com.mihon.common.preference.JavaPreferenceStore

/** Persistent Windows/JVM preferences shared by the desktop application. */
internal val settings = AppSettings()

@Composable
actual fun rememberAppSettings(): AppSettings = settings

fun AppSettings(): AppSettings = AppSettings(
    preferences = JavaPreferenceStore(),
)
