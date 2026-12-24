package com.visionai.smartcamera

import android.media.CamcorderProfile
import com.visionai.smartcamera.camera.CameraControllerManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraVideoProfileSelectionTest {

    @Test
    fun emptyProfilesReturnsNoPreferredQualitiesAndNoFallback() {
        val ordered = CameraControllerManager.orderSupportedProfileKeys(emptySet())
        assertTrue(ordered.isEmpty())
        assertFalse(CameraControllerManager.hasAnyFallbackProfile(emptySet()))
    }

    @Test
    fun ordersAvailableProfilesWithHdFirstAndFhdFallback() {
        val available = setOf(
            CamcorderProfile.QUALITY_2160P,
            CamcorderProfile.QUALITY_480P,
            CamcorderProfile.QUALITY_1080P,
            CamcorderProfile.QUALITY_720P
        )
        val ordered = CameraControllerManager.orderSupportedProfileKeys(available)
        assertEquals(
            listOf(
                CamcorderProfile.QUALITY_720P,
                CamcorderProfile.QUALITY_1080P,
                CamcorderProfile.QUALITY_480P,
                CamcorderProfile.QUALITY_2160P
            ),
            ordered
        )
    }

    @Test
    fun filtersUnsupportedIdsAndDetectsHighOrLowFallback() {
        val available = setOf(
            CamcorderProfile.QUALITY_1080P,
            CamcorderProfile.QUALITY_LOW
        )
        assertEquals(
            listOf(CamcorderProfile.QUALITY_1080P),
            CameraControllerManager.orderSupportedProfileKeys(available)
        )
        assertTrue(CameraControllerManager.hasAnyFallbackProfile(available))
    }

    @Test
    fun fallbackProfileOnlyReturnsEmptyPreferredListWithFallbackTrue() {
        val available = setOf(CamcorderProfile.QUALITY_HIGH)
        assertTrue(CameraControllerManager.orderSupportedProfileKeys(available).isEmpty())
        assertTrue(CameraControllerManager.hasAnyFallbackProfile(available))
    }
}
