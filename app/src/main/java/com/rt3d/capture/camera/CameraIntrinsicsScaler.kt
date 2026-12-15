package com.rt3d.capture.camera

import com.rt3d.capture.data.ScaledIntrinsics

object CameraIntrinsicsScaler {

    /**
     * Scales Camera2 LENS_INTRINSIC_CALIBRATION [fx, fy, cx, cy, skew] defined in the sensor's
     * pre-correction active array coordinate frame into center-cropped video frame coordinates.
     */
    fun scaleToVideo(
        intrinsicCalibration: List<Float>,
        sensorArrayWidth: Int,
        sensorArrayHeight: Int,
        videoWidth: Int,
        videoHeight: Int
    ): ScaledIntrinsics? {
        if (intrinsicCalibration.size < 4 || sensorArrayWidth <= 0 || sensorArrayHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) {
            return null
        }
        val fx = intrinsicCalibration[0]
        val fy = intrinsicCalibration[1]
        val cx = intrinsicCalibration[2]
        val cy = intrinsicCalibration[3]
        val skew = if (intrinsicCalibration.size >= 5) intrinsicCalibration[4] else 0f

        val sensorW = sensorArrayWidth.toFloat()
        val sensorH = sensorArrayHeight.toFloat()
        val sensorAspect = sensorW / sensorH
        val videoAspect = videoWidth.toFloat() / videoHeight.toFloat()

        val cropW: Float
        val cropH: Float
        val cropX: Float
        val cropY: Float
        if (videoAspect > sensorAspect) {
            cropW = sensorW
            cropH = sensorW / videoAspect
            cropX = 0f
            cropY = (sensorH - cropH) / 2f
        } else {
            cropH = sensorH
            cropW = sensorH * videoAspect
            cropX = (sensorW - cropW) / 2f
            cropY = 0f
        }

        val scaleX = videoWidth.toFloat() / cropW
        val scaleY = videoHeight.toFloat() / cropH

        return ScaledIntrinsics(
            width = videoWidth,
            height = videoHeight,
            fx = fx * scaleX,
            fy = fy * scaleY,
            cx = (cx - cropX) * scaleX,
            cy = (cy - cropY) * scaleY,
            skew = skew * scaleX
        )
    }

    /**
     * Rotates unrotated sensor-oriented video intrinsics clockwise by orientationHintDeg
     * (0, 90, 180, 270) to match decoded MP4 frames in tools such as OpenCV/FFmpeg.
     */
    fun rotateClockwise(intrinsics: ScaledIntrinsics, orientationHintDeg: Int): ScaledIntrinsics {
        val norm = ((orientationHintDeg % 360) + 360) % 360
        return when (norm) {
            90 -> ScaledIntrinsics(
                width = intrinsics.height,
                height = intrinsics.width,
                fx = intrinsics.fy,
                fy = intrinsics.fx,
                cx = intrinsics.height.toFloat() - intrinsics.cy,
                cy = intrinsics.cx,
                skew = -intrinsics.skew
            )
            180 -> ScaledIntrinsics(
                width = intrinsics.width,
                height = intrinsics.height,
                fx = intrinsics.fx,
                fy = intrinsics.fy,
                cx = intrinsics.width.toFloat() - intrinsics.cx,
                cy = intrinsics.height.toFloat() - intrinsics.cy,
                skew = intrinsics.skew
            )
            270 -> ScaledIntrinsics(
                width = intrinsics.height,
                height = intrinsics.width,
                fx = intrinsics.fy,
                fy = intrinsics.fx,
                cx = intrinsics.cy,
                cy = intrinsics.width.toFloat() - intrinsics.cx,
                skew = -intrinsics.skew
            )
            else -> intrinsics
        }
    }
}
