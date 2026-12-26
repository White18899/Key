package com.localkey.ime.ui

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.view.inputmethod.EditorInfo
import com.localkey.storage.ime.GlassBackdropMode
import com.localkey.storage.ime.ImePreferences

/**
 * Decides whether Live Blur Liquid Glass needs a smoked-contrast tint for bright/white app UIs
 * (such as shopping apps, Day-mode screens, or bright Launcher wallpapers), keeping normal/dark
 * apps and dark wallpapers crystal-clear at 0% backdrop opacity.
 */
object WhiteBackgroundDetector {

    private val KNOWN_WHITE_PACKAGES = setOf(
        "in.amazon.mShop.android.shopping",
        "com.amazon.mShop.android.shopping",
        "com.flipkart.android",
        "com.myntra.android",
        "com.ril.ajio",
        "com.grofers.customerapp",
        "com.blinkit.app",
        "in.swiggy.android",
        "com.application.zomato",
        "com.bigbasket.mobileapp",
        "com.zeptoconsumerapp",
        "net.one97.paytm",
        "com.phonepe.app",
        "com.google.android.apps.nbu.paisa.user",
        "com.meesho.supply",
        "com.fsn.nds",
        "com.snapdeal.main"
    )

    private val KNOWN_DARK_PACKAGES = setOf(
        "com.localkey.app",
        "com.google.android.youtube",
        "com.google.android.apps.youtube.music",
        "com.spotify.music",
        "com.discord",
        "com.netflix.mediaclient"
    )

    fun resolve(
        context: Context,
        editorInfo: EditorInfo?,
        backdropMode: GlassBackdropMode,
        preferences: ImePreferences
    ): Boolean {
        if (backdropMode != GlassBackdropMode.LIVE_APP_BLUR) {
            return false
        }
        val pkg = editorInfo?.packageName
        val userOverride = preferences.getAppWhiteBgOverride(pkg)
        val isNightMode =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        val isLauncherLight = if (isLauncherPackage(pkg)) {
            isSystemWallpaperLight(context)
        } else {
            false
        }
        return shouldUseWhiteBgContrast(
            packageName = pkg,
            isNightMode = isNightMode,
            isLauncherLightWallpaper = isLauncherLight,
            userOverride = userOverride
        )
    }

    fun shouldUseWhiteBgContrast(
        packageName: String?,
        isNightMode: Boolean,
        isLauncherLightWallpaper: Boolean,
        userOverride: Boolean?
    ): Boolean {
        if (userOverride != null) return userOverride
        val pkg = packageName?.trim().orEmpty()
        if (isLauncherPackage(pkg)) {
            return isLauncherLightWallpaper
        }
        if (pkg in KNOWN_WHITE_PACKAGES || pkg.startsWith("com.amazon.") || pkg.startsWith("in.amazon.")) {
            return true
        }
        if (pkg in KNOWN_DARK_PACKAGES) {
            return false
        }
        return !isNightMode
    }

    fun isLauncherPackage(packageName: String?): Boolean {
        val pkg = packageName?.lowercase().orEmpty()
        return pkg.contains("launcher") || pkg.contains("trebuchet")
    }

    private fun isSystemWallpaperLight(context: Context): Boolean =
        runCatching {
            val wm = WallpaperManager.getInstance(context)
            val colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            val hints = colors?.colorHints ?: 0
            (hints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
        }.getOrDefault(false)
}
