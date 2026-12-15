package com.rt3d.capture.camera

import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.MediaRecorder
import android.util.Range
import android.util.Size
import com.rt3d.capture.data.CameraCalibrationInfo
import com.rt3d.capture.data.CameraLensOption
import com.rt3d.capture.data.VideoResolution
import java.util.Locale
import kotlin.math.abs

object CameraCalibrationExtractor {

    fun listCameraOptions(cameraManager: CameraManager): List<CameraLensOption> {
        val options = mutableListOf<CameraLensOption>()
        for (id in cameraManager.cameraIdList) {
            val chars = runCatching { cameraManager.getCameraCharacteristics(id) }.getOrNull() ?: continue
            val facing = chars.get(CameraCharacteristics.LENS_FACING)
            val facingLabel = when (facing) {
                CameraMetadata.LENS_FACING_BACK -> "Back"
                CameraMetadata.LENS_FACING_FRONT -> "Front"
                CameraMetadata.LENS_FACING_EXTERNAL -> "Ext"
                else -> "Cam"
            }
            val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val focal = focalLengths?.firstOrNull()
            val focalStr = focal?.let { String.format(Locale.US, " (%.1fmm)", it) } ?: ""
            options += CameraLensOption(
                cameraId = id,
                label = "$id · $facingLabel$focalStr",
                focalLengthMm = focal
            )
        }
        return options
    }

    fun chooseVideoSize(
        chars: CameraCharacteristics,
        requested: VideoResolution
    ): Size {
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: return Size(requested.width, requested.height)
        val supported = map.getOutputSizes(MediaRecorder::class.java)
            ?.filter { it.width <= 3840 && it.height <= 2160 }
            .orEmpty()
        if (supported.isEmpty()) return Size(requested.width, requested.height)

        supported.firstOrNull { it.width == requested.width && it.height == requested.height }?.let {
            return it
        }

        val targetPixels = requested.width.toLong() * requested.height.toLong()
        return supported.minByOrNull { size ->
            val pixels = size.width.toLong() * size.height.toLong()
            abs(pixels - targetPixels)
        } ?: Size(requested.width, requested.height)
    }

    fun choosePreviewSize(
        chars: CameraCharacteristics,
        videoSize: Size
    ): Size {
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: return Size(1280, 720)
        val supported = map.getOutputSizes(SurfaceTexture::class.java).orEmpty()
        if (supported.isEmpty()) return Size(1280, 720)

        val targetRatio = videoSize.width.toDouble() / videoSize.height.toDouble()
        val matchingRatio = supported.filter {
            val r = it.width.toDouble() / it.height.toDouble()
            abs(r - targetRatio) < 0.05 && it.width <= 1920
        }
        val pool = matchingRatio.ifEmpty { supported.filter { it.width <= 1920 }.ifEmpty { supported.toList() } }
        return pool.maxByOrNull { it.width.toLong() * it.height.toLong() } ?: Size(1280, 720)
    }

    fun chooseFpsRange(
        chars: CameraCharacteristics,
        targetFps: Int
    ): Range<Int>? {
        val ranges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?: return null
        // Prefer fixed FPS range [target, target] for consistent SLAM frame intervals
        ranges.firstOrNull { it.lower == targetFps && it.upper == targetFps }?.let { return it }
        // Next prefer ranges ending at targetFps with highest lower bound
        ranges.filter { it.upper == targetFps }.maxByOrNull { it.lower }?.let { return it }
        // Next prefer ranges containing targetFps
        ranges.filter { targetFps in it.lower..it.upper }.maxByOrNull { it.lower }?.let { return it }
        return ranges.maxByOrNull { it.upper }
    }

    fun extractCalibrationInfo(
        cameraId: String,
        chars: CameraCharacteristics,
        videoSize: Size,
        targetFps: Int,
        orientationHintDeg: Int = 0,
        opticalStabilizationRequested: Boolean = false,
        videoStabilizationRequested: Boolean = false,
        lockedFocusDistanceDiopters: Float? = null
    ): CameraCalibrationInfo {
        val facing = when (chars.get(CameraCharacteristics.LENS_FACING)) {
            CameraMetadata.LENS_FACING_BACK -> "BACK"
            CameraMetadata.LENS_FACING_FRONT -> "FRONT"
            CameraMetadata.LENS_FACING_EXTERNAL -> "EXTERNAL"
            else -> "UNKNOWN"
        }
        val orientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
        val tsSource = when (chars.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE)) {
            CameraMetadata.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME -> "REALTIME"
            CameraMetadata.SENSOR_INFO_TIMESTAMP_SOURCE_UNKNOWN -> "UNKNOWN"
            else -> "OTHER"
        }
        val intrinsics = chars.get(CameraCharacteristics.LENS_INTRINSIC_CALIBRATION)?.toList()
        val distortion = chars.get(CameraCharacteristics.LENS_DISTORTION)?.toList()
        val poseRot = chars.get(CameraCharacteristics.LENS_POSE_ROTATION)?.toList()
        val poseTrans = chars.get(CameraCharacteristics.LENS_POSE_TRANSLATION)?.toList()
        val poseRef = when (chars.get(CameraCharacteristics.LENS_POSE_REFERENCE)) {
            CameraMetadata.LENS_POSE_REFERENCE_PRIMARY_CAMERA -> "PRIMARY_CAMERA"
            CameraMetadata.LENS_POSE_REFERENCE_GYROSCOPE -> "GYROSCOPE"
            CameraMetadata.LENS_POSE_REFERENCE_UNDEFINED -> "UNDEFINED"
            CameraMetadata.LENS_POSE_REFERENCE_AUTOMOTIVE -> "AUTOMOTIVE"
            else -> null
        }
        val activeRect = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val preCorrectionRect = chars.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE)
        val activeArray = activeRect?.let { "${it.left},${it.top},${it.width()},${it.height()}" }
        val preCorrectionArray = preCorrectionRect?.let { "${it.left},${it.top},${it.width()},${it.height()}" }
        val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)?.let {
            "${it.width}x${it.height}"
        }
        val physicalSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)?.let {
            String.format(Locale.US, "%.3fx%.3f", it.width, it.height)
        }
        val focals = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList()
            ?: emptyList()

        val refRect = preCorrectionRect ?: activeRect
        val sensorVideoIntrinsics = if (intrinsics != null && refRect != null) {
            CameraIntrinsicsScaler.scaleToVideo(
                intrinsicCalibration = intrinsics,
                sensorArrayWidth = refRect.width(),
                sensorArrayHeight = refRect.height(),
                videoWidth = videoSize.width,
                videoHeight = videoSize.height
            )
        } else {
            null
        }
        val orientedVideoIntrinsics = sensorVideoIntrinsics?.let {
            CameraIntrinsicsScaler.rotateClockwise(it, orientationHintDeg)
        }

        val availOis = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
        val oisSupported = availOis?.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON) == true
        val availEis = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
        val eisSupported = availEis?.any { it != CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF } == true

        return CameraCalibrationInfo(
            cameraId = cameraId,
            lensFacing = facing,
            sensorOrientationDeg = orientation,
            orientationHintDeg = orientationHintDeg,
            timestampSource = tsSource,
            videoWidth = videoSize.width,
            videoHeight = videoSize.height,
            targetFps = targetFps,
            intrinsicCalibration = intrinsics,
            sensorVideoIntrinsics = sensorVideoIntrinsics,
            orientedVideoIntrinsics = orientedVideoIntrinsics,
            distortionCoefficients = distortion,
            poseRotation = poseRot,
            poseTranslation = poseTrans,
            poseReference = poseRef,
            activeArraySize = activeArray,
            preCorrectionActiveArraySize = preCorrectionArray,
            pixelArraySize = pixelArray,
            physicalSizeMm = physicalSize,
            availableFocalLengthsMm = focals,
            opticalStabilizationSupported = oisSupported,
            videoStabilizationSupported = eisSupported,
            opticalStabilizationRequested = opticalStabilizationRequested,
            videoStabilizationRequested = videoStabilizationRequested,
            lockedFocusDistanceDiopters = lockedFocusDistanceDiopters
        )
    }
}
