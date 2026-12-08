package android.content

import android.content.res.Resources

/**
 * Minimal desktop stand-in for the Android Context surface used by simple CloudStream plugins.
 * This is not an Android runtime; unsupported framework APIs must fail clearly at load time.
 */
open class Context {
    private val desktopResources = Resources()

    open fun getApplicationContext(): Context = this
    open fun getPackageName(): String = "com.lagradost.cloudstream4.desktop"
    open fun getResources(): Resources = desktopResources
}
