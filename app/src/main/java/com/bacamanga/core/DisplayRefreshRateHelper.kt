package com.bacamanga.core

import android.app.Activity
import android.os.Build
import android.util.Log

private const val DISPLAY_TAG = "BacaMangaDisplay"

/**
 * Configures adaptive refresh rate behavior without locking the device to 60 Hz
 * or forcing an unsupported refresh rate (60/90/120/144 Hz+ are handled natively
 * by Android Choreographer & Compose frame scheduling).
 */
object DisplayRefreshRateHelper {

    data class RefreshModeSpec(
        val physicalWidth: Int,
        val physicalHeight: Int,
        val refreshRate: Float
    )

    fun configureAdaptiveRefreshRate(activity: Activity) {
        val window = activity.window ?: return
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { activity.display }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager?.defaultDisplay
        }

        val currentMode = display?.mode
        val modeSpecs = display?.supportedModes
            ?.map { RefreshModeSpec(it.physicalWidth, it.physicalHeight, it.refreshRate) }
            .orEmpty()
        val supportedRates = filterSupportedRefreshRates(
            modes = modeSpecs,
            activeWidth = currentMode?.physicalWidth,
            activeHeight = currentMode?.physicalHeight
        )

        // Ensure we never override preferredDisplayModeId or preferredRefreshRate to a locked rate;
        // keeping 0 / 0f allows Android's adaptive display policy to scale cleanly (60/90/120/144 Hz).
        val attrs = window.attributes
        if (attrs.preferredDisplayModeId != 0 || attrs.preferredRefreshRate != 0f) {
            attrs.preferredDisplayModeId = 0
            attrs.preferredRefreshRate = 0f
            window.attributes = attrs
        }

        // On Android 15+ (API 35+), keep system Adaptive Refresh Rate (ARR) enabled with touch boost
        // so scrolling boosts to max supported Hz on touch and scales down smoothly during fling decay.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                window.setFrameRateBoostOnTouchEnabled(true)
                window.setFrameRatePowerSavingsBalanced(true)
            }
        }

        Log.d(
            DISPLAY_TAG,
            "Adaptive refresh rate active: activeHz=${currentMode?.refreshRate ?: 0f}, supportedHz=$supportedRates"
        )
    }

    internal fun filterSupportedRefreshRates(
        modes: List<RefreshModeSpec>,
        activeWidth: Int?,
        activeHeight: Int?
    ): List<Float> {
        return modes
            .asSequence()
            .filter { it.refreshRate > 0f }
            .filter { mode ->
                activeWidth == null || activeHeight == null ||
                    (mode.physicalWidth == activeWidth && mode.physicalHeight == activeHeight)
            }
            .map { it.refreshRate }
            .distinct()
            .sorted()
            .toList()
    }
}
