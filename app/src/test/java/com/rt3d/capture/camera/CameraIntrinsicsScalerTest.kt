package com.rt3d.capture.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class CameraIntrinsicsScalerTest {

    @Test
    fun scaleToVideo_matchesGalaxyS23Plus4to3To16to9Crop() {
        val scaled = CameraIntrinsicsScaler.scaleToVideo(
            intrinsicCalibration = listOf(2740.5156f, 2742.6626f, 2016.4938f, 1504.8606f, 0f),
            sensorArrayWidth = 4080,
            sensorArrayHeight = 3060,
            videoWidth = 1920,
            videoHeight = 1080
        )
        assertNotNull(scaled)
        scaled!!
        assertEquals(1920, scaled.width)
        assertEquals(1080, scaled.height)
        assertEquals(1289.6544f, scaled.fx, 0.01f)
        assertEquals(1290.6648f, scaled.fy, 0.01f)
        assertEquals(948.9383f, scaled.cx, 0.01f)
        assertEquals(528.1697f, scaled.cy, 0.01f)
    }

    @Test
    fun rotateClockwise_90degSwapsAxesAndTransformsPrincipalPoint() {
        val sensorIntr = CameraIntrinsicsScaler.scaleToVideo(
            intrinsicCalibration = listOf(2740.5156f, 2742.6626f, 2016.4938f, 1504.8606f, 0f),
            sensorArrayWidth = 4080,
            sensorArrayHeight = 3060,
            videoWidth = 1920,
            videoHeight = 1080
        )!!
        val rotated = CameraIntrinsicsScaler.rotateClockwise(sensorIntr, 90)
        assertEquals(1080, rotated.width)
        assertEquals(1920, rotated.height)
        assertEquals(sensorIntr.fy, rotated.fx, 0.001f)
        assertEquals(sensorIntr.fx, rotated.fy, 0.001f)
        assertEquals(1080f - sensorIntr.cy, rotated.cx, 0.001f)
        assertEquals(sensorIntr.cx, rotated.cy, 0.001f)
    }

    @Test
    fun rotateClockwise_360FullCycleRestoresOriginal() {
        val base = CameraIntrinsicsScaler.scaleToVideo(
            intrinsicCalibration = listOf(2000f, 2010f, 1020f, 750f, 1.5f),
            sensorArrayWidth = 2000,
            sensorArrayHeight = 1500,
            videoWidth = 1280,
            videoHeight = 720
        )!!
        val r90 = CameraIntrinsicsScaler.rotateClockwise(base, 90)
        val r180 = CameraIntrinsicsScaler.rotateClockwise(r90, 90)
        val r270 = CameraIntrinsicsScaler.rotateClockwise(r180, 90)
        val r360 = CameraIntrinsicsScaler.rotateClockwise(r270, 90)

        assertEquals(base.width, r360.width)
        assertEquals(base.height, r360.height)
        assertEquals(base.fx, r360.fx, 0.001f)
        assertEquals(base.fy, r360.fy, 0.001f)
        assertEquals(base.cx, r360.cx, 0.001f)
        assertEquals(base.cy, r360.cy, 0.001f)
        assertEquals(base.skew, r360.skew, 0.001f)
    }
}
