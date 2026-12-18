package com.bacamanga

import com.bacamanga.core.DisplayRefreshRateHelper
import com.bacamanga.core.DisplayRefreshRateHelper.RefreshModeSpec
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayRefreshRateHelperTest {

    @Test
    fun `filters supported refresh rates for active physical resolution including 60 90 120 144 Hz`() {
        val modes = listOf(
            RefreshModeSpec(1080, 2400, 60f),
            RefreshModeSpec(1080, 2400, 90f),
            RefreshModeSpec(1080, 2400, 120f),
            RefreshModeSpec(1080, 2400, 144f),
            RefreshModeSpec(1080, 2400, 120f), // duplicate
            RefreshModeSpec(1440, 3200, 60f)   // different physical resolution
        )

        val supported = DisplayRefreshRateHelper.filterSupportedRefreshRates(
            modes = modes,
            activeWidth = 1080,
            activeHeight = 2400
        )

        assertEquals(listOf(60f, 90f, 120f, 144f), supported)
    }

    @Test
    fun `ignores invalid non-positive refresh rates`() {
        val modes = listOf(
            RefreshModeSpec(1080, 2400, 0f),
            RefreshModeSpec(1080, 2400, -1f),
            RefreshModeSpec(1080, 2400, 60f)
        )

        val supported = DisplayRefreshRateHelper.filterSupportedRefreshRates(
            modes = modes,
            activeWidth = 1080,
            activeHeight = 2400
        )

        assertEquals(listOf(60f), supported)
    }
}
