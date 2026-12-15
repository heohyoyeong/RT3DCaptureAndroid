package com.rt3d.capture.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Size
import android.view.Surface
import android.view.TextureView
import androidx.core.content.ContextCompat
import com.rt3d.capture.data.CameraCalibrationInfo
import com.rt3d.capture.data.CameraLensOption
import com.rt3d.capture.data.CaptureSettings
import com.rt3d.capture.data.CsvFormatter
import com.rt3d.capture.data.SessionCsvManager
import com.rt3d.capture.data.StreamType
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong

class Camera2VideoController(
    private val context: Context,
    private val onError: (String) -> Unit
) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private var cameraThread: HandlerThread? = null
    private var cameraHandler: Handler? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var mediaRecorder: MediaRecorder? = null
    private var recorderSurface: Surface? = null
    private var previewSurface: Surface? = null

    private var textureView: TextureView? = null
    private var displayRotation: Int = Surface.ROTATION_0
    private var currentSettings: CaptureSettings = CaptureSettings()
    private var currentVideoSize: Size = Size(1920, 1080)
    private var currentPreviewSize: Size = Size(1280, 720)

    @Volatile
    private var activeCsvManager: SessionCsvManager? = null

    private val frameCounter = AtomicLong(0L)
    private val droppedBufferCounter = AtomicLong(0L)

    @Volatile
    private var latestFocusDistance: Float? = null

    @Volatile
    private var observedOisMode: String? = null

    @Volatile
    private var observedEisMode: String? = null

    @Volatile
    var isRecording: Boolean = false
        private set

    data class RecordingDiagnostics(
        val droppedVideoBuffers: Long,
        val observedOisMode: String?,
        val observedEisMode: String?
    )

    fun listAvailableCameras(): List<CameraLensOption> {
        return CameraCalibrationExtractor.listCameraOptions(cameraManager)
    }

    fun getCapturedFrameCount(): Long = frameCounter.get()

    fun getRecordingDiagnostics(): RecordingDiagnostics {
        return RecordingDiagnostics(
            droppedVideoBuffers = droppedBufferCounter.get(),
            observedOisMode = observedOisMode,
            observedEisMode = observedEisMode
        )
    }

    fun attachTextureView(view: TextureView, rotation: Int, settings: CaptureSettings) {
        textureView = view
        displayRotation = rotation
        currentSettings = settings

        if (view.isAvailable) {
            openCamera(settings)
        } else {
            view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    openCamera(currentSettings)
                }

                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                    configureTransform(width, height)
                }

                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                    return true
                }

                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
            }
        }
    }

    fun updateDisplayRotation(rotation: Int) {
        displayRotation = rotation
        textureView?.let { tv ->
            if (tv.isAvailable) {
                configureTransform(tv.width, tv.height)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun openCamera(settings: CaptureSettings) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        currentSettings = settings
        val tv = textureView ?: return
        if (!tv.isAvailable) return

        closeCameraInternal()
        startCameraThread()

        val cameraId = resolveCameraId(settings.cameraId)
        val chars = cameraManager.getCameraCharacteristics(cameraId)
        currentVideoSize = CameraCalibrationExtractor.chooseVideoSize(chars, settings.resolution)
        currentPreviewSize = CameraCalibrationExtractor.choosePreviewSize(chars, currentVideoSize)

        tv.post {
            if (tv.isAvailable) {
                configureTransform(tv.width, tv.height)
            }
        }

        cameraManager.openCamera(cameraId, object : CameraDevice.StateCallback() {
            override fun onOpened(camera: CameraDevice) {
                cameraDevice = camera
                startPreviewSession()
            }

            override fun onDisconnected(camera: CameraDevice) {
                camera.close()
                cameraDevice = null
            }

            override fun onError(camera: CameraDevice, error: Int) {
                camera.close()
                cameraDevice = null
                onError("Camera error code: $error")
            }
        }, cameraHandler)
    }

    fun startRecording(
        outputMp4File: File,
        csvManager: SessionCsvManager,
        settings: CaptureSettings
    ): CameraCalibrationInfo? {
        val camera = cameraDevice ?: run {
            onError("Camera is not ready")
            return null
        }
        val tv = textureView ?: return null
        val surfaceTexture = tv.surfaceTexture ?: return null

        currentSettings = settings
        val cameraId = camera.id
        val chars = cameraManager.getCameraCharacteristics(cameraId)
        currentVideoSize = CameraCalibrationExtractor.chooseVideoSize(chars, settings.resolution)
        currentPreviewSize = CameraCalibrationExtractor.choosePreviewSize(chars, currentVideoSize)

        closeCaptureSessionOnly()
        releaseMediaRecorder()

        val orientationHint = computeOrientationHint(chars)
        val lockedFocusDist = resolveLockedFocusDistance(chars, settings)

        val calibration = CameraCalibrationExtractor.extractCalibrationInfo(
            cameraId = cameraId,
            chars = chars,
            videoSize = currentVideoSize,
            targetFps = settings.targetFps,
            orientationHintDeg = orientationHint,
            opticalStabilizationRequested = settings.enableOpticalStabilization,
            videoStabilizationRequested = settings.enableVideoStabilization,
            lockedFocusDistanceDiopters = lockedFocusDist
        )

        val recorder = prepareMediaRecorder(outputMp4File, orientationHint, settings) ?: return null
        mediaRecorder = recorder
        val recSurface = recorder.surface
        recorderSurface = recSurface

        surfaceTexture.setDefaultBufferSize(currentPreviewSize.width, currentPreviewSize.height)
        val prevSurface = Surface(surfaceTexture)
        previewSurface = prevSurface

        frameCounter.set(0L)
        droppedBufferCounter.set(0L)
        observedOisMode = null
        observedEisMode = null
        activeCsvManager = csvManager

        val outputs = listOf(OutputConfiguration(prevSurface), OutputConfiguration(recSurface))
        val executor = Executor { command -> cameraHandler?.post(command) }

        val sessionConfig = SessionConfiguration(
            SessionConfiguration.SESSION_REGULAR,
            outputs,
            executor,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    try {
                        val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                            addTarget(prevSurface)
                            addTarget(recSurface)
                            applyCaptureSettings(this, chars, settings, lockedFocusDist)
                        }
                        recorder.start()
                        isRecording = true
                        session.setRepeatingRequest(builder.build(), recordCaptureCallback, cameraHandler)
                    } catch (t: Throwable) {
                        isRecording = false
                        activeCsvManager = null
                        closeCaptureSessionOnly()
                        releaseMediaRecorder()
                        startPreviewSession()
                        onError("Failed to start recording: ${t.message}")
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    isRecording = false
                    activeCsvManager = null
                    closeCaptureSessionOnly()
                    releaseMediaRecorder()
                    startPreviewSession()
                    onError("Camera recording session configuration failed")
                }
            }
        )
        camera.createCaptureSession(sessionConfig)
        return calibration
    }

    fun stopRecording(resumePreview: Boolean = true) {
        isRecording = false
        activeCsvManager = null

        runCatching {
            captureSession?.stopRepeating()
            captureSession?.abortCaptures()
        }
        closeCaptureSessionOnly()

        runCatching {
            mediaRecorder?.stop()
        }.onFailure {
            // MediaRecorder.stop() can throw if stopped immediately after start before first frame
        }
        releaseMediaRecorder()

        if (resumePreview && cameraDevice != null && textureView?.isAvailable == true) {
            startPreviewSession()
        }
    }

    fun close() {
        if (isRecording) {
            stopRecording(resumePreview = false)
        }
        closeCameraInternal()
        stopCameraThread()
    }

    private fun startPreviewSession() {
        val camera = cameraDevice ?: return
        val tv = textureView ?: return
        val surfaceTexture = tv.surfaceTexture ?: return
        val chars = runCatching { cameraManager.getCameraCharacteristics(camera.id) }.getOrNull() ?: return

        closeCaptureSessionOnly()
        surfaceTexture.setDefaultBufferSize(currentPreviewSize.width, currentPreviewSize.height)
        val prevSurface = Surface(surfaceTexture)
        previewSurface = prevSurface

        val executor = Executor { command -> cameraHandler?.post(command) }
        val config = SessionConfiguration(
            SessionConfiguration.SESSION_REGULAR,
            listOf(OutputConfiguration(prevSurface)),
            executor,
            object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    if (cameraDevice == null) return
                    captureSession = session
                    try {
                        val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                            addTarget(prevSurface)
                            set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
                            set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                            applyStabilizationSettings(this, chars, currentSettings)
                        }
                        session.setRepeatingRequest(builder.build(), previewCaptureCallback, cameraHandler)
                    } catch (t: Throwable) {
                        onError("Preview request failed: ${t.message}")
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    onError("Camera preview configuration failed")
                }
            }
        )
        camera.createCaptureSession(config)
    }

    private val previewCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            result.get(CaptureResult.LENS_FOCUS_DISTANCE)?.let { dist ->
                latestFocusDistance = dist
            }
        }
    }

    private val recordCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val csv = activeCsvManager ?: return
            val sysElapsedNs = SystemClock.elapsedRealtimeNanos()
            val utcMs = System.currentTimeMillis()
            val idx = frameCounter.getAndIncrement()
            val sensorTimestampNs = result.get(CaptureResult.SENSOR_TIMESTAMP) ?: sysElapsedNs
            val exposureNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME)
            val rollingSkewNs = result.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW)
            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY)
            val focalLengthMm = result.get(CaptureResult.LENS_FOCAL_LENGTH)
            val focusDistance = result.get(CaptureResult.LENS_FOCUS_DISTANCE)

            if (observedOisMode == null) {
                observedOisMode = when (result.get(CaptureResult.LENS_OPTICAL_STABILIZATION_MODE)) {
                    CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF -> "OFF"
                    CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON -> "ON"
                    null -> null
                    else -> "OTHER"
                }
            }
            if (observedEisMode == null) {
                val eisMode = result.get(CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE)
                observedEisMode = when {
                    eisMode == null -> null
                    eisMode == CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF -> "OFF"
                    eisMode == CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON -> "ON"
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        eisMode == CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION -> "PREVIEW"
                    else -> "OTHER($eisMode)"
                }
            }

            val row = CsvFormatter.formatVideoFrame(
                frameIndex = idx,
                frameNumber = result.frameNumber,
                sensorTimestampNs = sensorTimestampNs,
                systemElapsedNs = sysElapsedNs,
                utcMs = utcMs,
                exposureTimeNs = exposureNs,
                rollingShutterSkewNs = rollingSkewNs,
                iso = iso,
                focalLengthMm = focalLengthMm,
                focusDistanceDiopters = focusDistance
            )
            csv.log(StreamType.VIDEO_FRAMES, row)
        }

        override fun onCaptureBufferLost(
            session: CameraCaptureSession,
            request: CaptureRequest,
            target: Surface,
            frameNumber: Long
        ) {
            if (isRecording && target == recorderSurface) {
                droppedBufferCounter.incrementAndGet()
            }
        }
    }

    private fun resolveLockedFocusDistance(
        chars: CameraCharacteristics,
        settings: CaptureSettings
    ): Float? {
        if (!settings.lockFocusDuringCapture) return null
        val minFocus = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: return null
        if (minFocus <= 0f) return null
        val target = latestFocusDistance ?: return null
        return target.coerceIn(0f, minFocus)
    }

    private fun applyStabilizationSettings(
        builder: CaptureRequest.Builder,
        chars: CameraCharacteristics,
        settings: CaptureSettings
    ) {
        val availOis = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
        if (availOis != null) {
            val desiredOis = if (settings.enableOpticalStabilization) {
                CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON
            } else {
                CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_OFF
            }
            if (availOis.contains(desiredOis)) {
                builder.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, desiredOis)
            }
        }

        val availEis = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
        if (availEis != null) {
            val desiredEis = if (settings.enableVideoStabilization) {
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
            } else {
                CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            }
            if (availEis.contains(desiredEis)) {
                builder.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, desiredEis)
            }
        }
    }

    private fun applyCaptureSettings(
        builder: CaptureRequest.Builder,
        chars: CameraCharacteristics,
        settings: CaptureSettings,
        lockedFocusDistance: Float?
    ) {
        builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
        CameraCalibrationExtractor.chooseFpsRange(chars, settings.targetFps)?.let { range ->
            builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, range)
        }
        builder.set(CaptureRequest.CONTROL_AE_LOCK, settings.lockExposureDuringCapture)
        if (settings.lockFocusDuringCapture && lockedFocusDistance != null) {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, lockedFocusDistance)
        } else {
            builder.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
        }
        applyStabilizationSettings(builder, chars, settings)
    }

    private fun computeOrientationHint(chars: CameraCharacteristics): Int {
        val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: CameraMetadata.LENS_FACING_BACK
        val deviceDegrees = when (displayRotation) {
            Surface.ROTATION_0 -> 0
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return if (facing == CameraMetadata.LENS_FACING_FRONT) {
            (sensorOrientation + deviceDegrees) % 360
        } else {
            (sensorOrientation - deviceDegrees + 360) % 360
        }
    }

    private fun prepareMediaRecorder(
        outputFile: File,
        orientationHint: Int,
        settings: CaptureSettings
    ): MediaRecorder? {
        return try {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            val hasAudioPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val enableAudio = settings.recordAudio && hasAudioPerm

            if (enableAudio) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(outputFile.absolutePath)

            val bitRate = when {
                currentVideoSize.width >= 3840 && settings.targetFps >= 60 -> 50_000_000
                currentVideoSize.width >= 3840 -> 35_000_000
                settings.targetFps >= 60 -> 28_000_000
                currentVideoSize.width >= 1920 -> 18_000_000
                else -> 10_000_000
            }
            recorder.setVideoEncodingBitRate(bitRate)
            recorder.setVideoFrameRate(settings.targetFps)
            recorder.setVideoSize(currentVideoSize.width, currentVideoSize.height)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)

            if (enableAudio) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(128_000)
                recorder.setAudioSamplingRate(44_100)
            }

            recorder.setOrientationHint(orientationHint)
            recorder.prepare()
            recorder
        } catch (t: Throwable) {
            onError("MediaRecorder prepare failed: ${t.message}")
            null
        }
    }

    private fun resolveCameraId(requestedId: String): String {
        val ids = cameraManager.cameraIdList
        if (ids.contains(requestedId)) return requestedId
        return ids.firstOrNull { id ->
            cameraManager.getCameraCharacteristics(id)
                .get(CameraCharacteristics.LENS_FACING) == CameraMetadata.LENS_FACING_BACK
        } ?: ids.first()
    }

    private fun configureTransform(viewWidth: Int, viewHeight: Int) {
        val tv = textureView ?: return
        if (viewWidth == 0 || viewHeight == 0) return
        val matrix = Matrix()
        val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
        val bufferRect = RectF(
            0f,
            0f,
            currentPreviewSize.height.toFloat(),
            currentPreviewSize.width.toFloat()
        )
        val centerX = viewRect.centerX()
        val centerY = viewRect.centerY()

        if (displayRotation == Surface.ROTATION_90 || displayRotation == Surface.ROTATION_270) {
            bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
            matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
            val scale = maxOf(
                viewHeight.toFloat() / currentPreviewSize.height,
                viewWidth.toFloat() / currentPreviewSize.width
            )
            matrix.postScale(scale, scale, centerX, centerY)
            matrix.postRotate((90 * (displayRotation - 2)).toFloat(), centerX, centerY)
        } else {
            // Portrait center-crop fill so the preview isn't stretched
            val previewRatio = currentPreviewSize.height.toFloat() / currentPreviewSize.width.toFloat()
            val viewRatio = viewWidth.toFloat() / viewHeight.toFloat()
            val scaleX: Float
            val scaleY: Float
            if (viewRatio > previewRatio) {
                scaleX = 1f
                scaleY = viewRatio / previewRatio
            } else {
                scaleX = previewRatio / viewRatio
                scaleY = 1f
            }
            matrix.setScale(scaleX, scaleY, centerX, centerY)
        }
        tv.setTransform(matrix)
    }

    private fun closeCaptureSessionOnly() {
        runCatching { captureSession?.close() }
        captureSession = null
        previewSurface?.release()
        previewSurface = null
    }

    private fun releaseMediaRecorder() {
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        recorderSurface?.release()
        recorderSurface = null
    }

    private fun closeCameraInternal() {
        closeCaptureSessionOnly()
        releaseMediaRecorder()
        runCatching { cameraDevice?.close() }
        cameraDevice = null
    }

    private fun startCameraThread() {
        if (cameraThread?.isAlive == true) return
        val thread = HandlerThread("RT3D-CameraThread").apply { start() }
        cameraThread = thread
        cameraHandler = Handler(thread.looper)
    }

    private fun stopCameraThread() {
        cameraThread?.quitSafely()
        runCatching { cameraThread?.join(1000) }
        cameraThread = null
        cameraHandler = null
    }
}
