package com.asia2tv

import android.content.Context
import com.lagradost.cloudstream3.plugins.Plugin

/** Desktop entry point replacing Android annotation-based plugin discovery. */
class Asia2tvDesktopPlugin : Plugin() {
    override fun load(context: Context) {
        registerMainAPI(Asia2tvProvider())
    }
}
