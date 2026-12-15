package com.rt3d.capture.data

import kotlinx.serialization.Serializable

@Serializable
data class SessionMetadata(
    val schemaVersion: Int = 1,
    val sessionId: String,
    val startTimeUtcMs: Long,
    val startTimeIso: String,
    val startElapsedRealtimeNs: Long,
    val endTimeUtcMs: Long? = null,
    val endElapsedRealtimeNs: Long? = null,
    val durationMs: Long? = null,
    val device: DeviceInfo,
    val camera: CameraCalibrationInfo? = null,
    val sensors: List<SensorSpecInfo> = emptyList(),
    val settings: CaptureSettingsSnapshot,
    val sampleCounts: SampleCounts = SampleCounts()
)

@Serializable
data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val device: String,
    val androidVersion: String,
    val sdkInt: Int
)

@Serializable
data class ScaledIntrinsics(
    val width: Int,
    val height: Int,
    val fx: Float,
    val fy: Float,
    val cx: Float,
    val cy: Float,
    val skew: Float
)

@Serializable
data class CameraCalibrationInfo(
    val cameraId: String,
    val lensFacing: String,
    val sensorOrientationDeg: Int,
    val orientationHintDeg: Int = 0,
    val timestampSource: String,
    val videoWidth: Int,
    val videoHeight: Int,
    val targetFps: Int,
    val intrinsicCalibration: List<Float>? = null, // [fx, fy, cx, cy, skew] in pre-correction active array
    val sensorVideoIntrinsics: ScaledIntrinsics? = null,
    val orientedVideoIntrinsics: ScaledIntrinsics? = null,
    val distortionCoefficients: List<Float>? = null,
    val poseRotation: List<Float>? = null,
    val poseTranslation: List<Float>? = null,
    val poseReference: String? = null,
    val activeArraySize: String? = null,
    val preCorrectionActiveArraySize: String? = null,
    val pixelArraySize: String? = null,
    val physicalSizeMm: String? = null,
    val availableFocalLengthsMm: List<Float> = emptyList(),
    val opticalStabilizationSupported: Boolean = false,
    val videoStabilizationSupported: Boolean = false,
    val opticalStabilizationRequested: Boolean = false,
    val videoStabilizationRequested: Boolean = false,
    val observedOpticalStabilizationMode: String? = null,
    val observedVideoStabilizationMode: String? = null,
    val lockedFocusDistanceDiopters: Float? = null
)

@Serializable
data class SensorSpecInfo(
    val stream: String,
    val name: String,
    val vendor: String,
    val type: Int,
    val resolution: Float,
    val maxRange: Float,
    val minDelayUs: Int,
    val maxDelayUs: Int
)

@Serializable
data class CaptureSettingsSnapshot(
    val resolution: String,
    val targetFps: Int,
    val sensorRate: String,
    val recordAccel: Boolean,
    val recordGyro: Boolean,
    val recordMag: Boolean,
    val recordRotationVector: Boolean,
    val recordBarometer: Boolean,
    val recordGps: Boolean,
    val recordNmea: Boolean,
    val recordAudio: Boolean,
    val lockExposureDuringCapture: Boolean,
    val lockFocusDuringCapture: Boolean,
    val enableOpticalStabilization: Boolean = false,
    val enableVideoStabilization: Boolean = false
)

@Serializable
data class SampleCounts(
    val videoFrames: Long = 0,
    val mp4ExtractedFrames: Long = 0,
    val droppedVideoBuffers: Long = 0,
    val accel: Long = 0,
    val gyro: Long = 0,
    val mag: Long = 0,
    val rotationVector: Long = 0,
    val barometer: Long = 0,
    val gps: Long = 0,
    val gnssStatus: Long = 0,
    val nmea: Long = 0
)

data class LiveTelemetryState(
    val isRecording: Boolean = false,
    val currentSessionId: String? = null,
    val elapsedMs: Long = 0L,
    val accel: FloatArray? = null,
    val gyro: FloatArray? = null,
    val mag: FloatArray? = null,
    val rotation: FloatArray? = null,
    val pressureHpa: Float? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val altitudeM: Double? = null,
    val gpsAccuracyM: Float? = null,
    val speedMps: Float? = null,
    val satellitesTotal: Int = 0,
    val satellitesUsed: Int = 0,
    val avgCn0DbHz: Float = 0f,
    val videoFrameCount: Long = 0L,
    val imuSampleCount: Long = 0L,
    val gpsFixCount: Long = 0L,
    val estimatedImuHz: Int = 0
)

data class SessionSummary(
    val sessionId: String,
    val directoryPath: String,
    val startTimeIso: String,
    val durationMs: Long,
    val totalSizeBytes: Long,
    val fileCount: Int,
    val metadata: SessionMetadata?
)
