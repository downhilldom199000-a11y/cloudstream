package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.content.res.Resources

/**
 * Desktop compatibility entry point matching CloudStream's Android Plugin class.
 *
 * Plugins that only need the CloudStream provider APIs can use load(Context) as on Android.
 * The supplied Context is deliberately minimal and does not provide Android services/resources.
 */
abstract class Plugin : BasePlugin() {
    @Throws(Throwable::class)
    open fun load(context: Context) {
        load()
    }

    var resources: Resources? = null
    var openSettings: ((context: Context) -> Unit)? = null
}
