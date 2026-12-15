package com.rt3d.capture.data

import android.hardware.SensorManager

enum class VideoResolution(val width: Int, val height: Int, val label: String) {
    HD_720P(1280, 720, "720p"),
    FHD_1080P(1920, 1080, "1080p"),
    UHD_4K(3840, 2160, "4K")
}

enum class SensorRate(val delayUs: Int, val label: String) {
    FASTEST(SensorManager.SENSOR_DELAY_FASTEST, "Fastest"),
    HZ_200(5_000, "200 Hz"),
    HZ_100(10_000, "100 Hz"),
    HZ_50(20_000, "50 Hz")
}

data class CaptureSettings(
    val cameraId: String = "0",
    val resolution: VideoResolution = VideoResolution.FHD_1080P,
    val targetFps: Int = 30,
    val sensorRate: SensorRate = SensorRate.FASTEST,
    val recordAccel: Boolean = true,
    val recordGyro: Boolean = true,
    val recordMag: Boolean = true,
    val recordRotationVector: Boolean = true,
    val recordBarometer: Boolean = true,
    val recordGps: Boolean = true,
    val recordNmea: Boolean = false,
    val recordAudio: Boolean = false,
    val lockExposureDuringCapture: Boolean = false,
    val lockFocusDuringCapture: Boolean = false,
    val enableOpticalStabilization: Boolean = false,
    val enableVideoStabilization: Boolean = false
)

data class CameraLensOption(
    val cameraId: String,
    val label: String,
    val focalLengthMm: Float?
)
