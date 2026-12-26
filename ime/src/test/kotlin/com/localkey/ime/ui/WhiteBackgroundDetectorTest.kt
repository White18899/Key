package com.localkey.ime.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhiteBackgroundDetectorTest {

    @Test
    fun launcherUsesCrystalClearOnDarkWallpaperAndSmokedOnLightWallpaper() {
        assertFalse(
            WhiteBackgroundDetector.shouldUseWhiteBgContrast(
                packageName = "com.android.launcher3",
                isNightMode = true,
                isLauncherLightWallpaper = false,
                userOverride = null
            )
        )
        assertTrue(
            WhiteBackgroundDetector.shouldUseWhiteBgContrast(
                packageName = "com.android.launcher3",
                isNightMode = true,
                isLauncherLightWallpaper = true,
                userOverride = null
            )
        )
    }

    @Test
    fun knownWhiteAppsActivateSmokedContrastEvenInDarkMode() {
        assertTrue(
            WhiteBackgroundDetector.shouldUseWhiteBgContrast(
                packageName = "in.amazon.mShop.android.shopping",
                isNightMode = true,
                isLauncherLightWallpaper = false,
                userOverride = null
            )
        )
        assertFalse(
            WhiteBackgroundDetector.shouldUseWhiteBgContrast(
                packageName = "com.google.android.youtube",
                isNightMode = false,
                isLauncherLightWallpaper = false,
                userOverride = null
            )
        )
    }

    @Test
    fun userPerAppOverrideTakesPrecedence() {
        assertTrue(
            WhiteBackgroundDetector.shouldUseWhiteBgContrast(
                packageName = "com.android.chrome",
                isNightMode = true,
                isLauncherLightWallpaper = false,
                userOverride = true
            )
        )
        assertFalse(
            WhiteBackgroundDetector.shouldUseWhiteBgContrast(
                packageName = "in.amazon.mShop.android.shopping",
                isNightMode = false,
                isLauncherLightWallpaper = true,
                userOverride = false
            )
        )
    }
}
