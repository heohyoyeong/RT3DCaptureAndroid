package com.rt3d.capture.ui

import android.app.Application
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.view.TextureView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rt3d.capture.camera.Camera2VideoController
import com.rt3d.capture.camera.Mp4PtsExtractor
import com.rt3d.capture.data.CameraLensOption
import com.rt3d.capture.data.CaptureSettings
import com.rt3d.capture.data.CaptureSettingsSnapshot
import com.rt3d.capture.data.DeviceInfo
import com.rt3d.capture.data.LiveTelemetryState
import com.rt3d.capture.data.SampleCounts
import com.rt3d.capture.data.SessionCsvManager
import com.rt3d.capture.data.SessionMetadata
import com.rt3d.capture.data.SessionRepository
import com.rt3d.capture.data.SessionSummary
import com.rt3d.capture.data.StreamType
import com.rt3d.capture.sensors.GnssDataLogger
import com.rt3d.capture.sensors.SensorDataLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class CaptureViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SessionRepository(application)
    private val sensorLogger = SensorDataLogger(application)
    private val gnssLogger = GnssDataLogger(application)
    private val cameraController = Camera2VideoController(application) { errorMsg ->
        _statusMessage.value = errorMsg
    }

    private val _settings = MutableStateFlow(CaptureSettings())
    val settings: StateFlow<CaptureSettings> = _settings.asStateFlow()

    private val _cameraOptions = MutableStateFlow<List<CameraLensOption>>(emptyList())
    val cameraOptions: StateFlow<List<CameraLensOption>> = _cameraOptions.asStateFlow()

    private val _telemetry = MutableStateFlow(LiveTelemetryState())
    val telemetry: StateFlow<LiveTelemetryState> = _telemetry.asStateFlow()

    private val _sessions = MutableStateFlow<List<SessionSummary>>(emptyList())
    val sessions: StateFlow<List<SessionSummary>> = _sessions.asStateFlow()

    private val _availableStorageMb = MutableStateFlow(0L)
    val availableStorageMb: StateFlow<Long> = _availableStorageMb.asStateFlow()

    private val _isFinalizing = MutableStateFlow(false)
    val isFinalizing: StateFlow<Boolean> = _isFinalizing.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var activeCsvManager: SessionCsvManager? = null
    private var activeSessionDir: File? = null
    private var activeMetadata: SessionMetadata? = null
    private var recordingStartElapsedMs: Long = 0L

    init {
        val cams = cameraController.listAvailableCameras()
        _cameraOptions.value = cams
        if (cams.isNotEmpty() && cams.none { it.cameraId == _settings.value.cameraId }) {
            _settings.value = _settings.value.copy(cameraId = cams.first().cameraId)
        }
        refreshStorageAndSessions()
        startTelemetryLoop()
    }

    fun onPermissionsGranted(hasLocation: Boolean) {
        sensorLogger.startPreview(_settings.value)
        if (hasLocation) {
            gnssLogger.startPreview()
        }
    }

    fun attachPreview(textureView: TextureView, displayRotation: Int) {
        cameraController.attachTextureView(textureView, displayRotation, _settings.value)
    }

    fun updateDisplayRotation(rotation: Int) {
        cameraController.updateDisplayRotation(rotation)
    }

    fun updateSettings(newSettings: CaptureSettings) {
        if (_telemetry.value.isRecording) return
        val cameraChanged = newSettings.cameraId != _settings.value.cameraId ||
            newSettings.resolution != _settings.value.resolution ||
            newSettings.enableOpticalStabilization != _settings.value.enableOpticalStabilization ||
            newSettings.enableVideoStabilization != _settings.value.enableVideoStabilization
        _settings.value = newSettings
        sensorLogger.startPreview(newSettings)
        if (cameraChanged) {
            cameraController.openCamera(newSettings)
        }
    }

    fun toggleRecording() {
        if (_isFinalizing.value) return
        if (_telemetry.value.isRecording) {
            stopCapture()
        } else {
            startCapture()
        }
    }

    private fun startCapture() {
        val currentSettings = _settings.value
        val (sessionId, sessionDir) = repository.createSessionDirectory()
        val enabledStreams = buildEnabledStreams(currentSettings)
        val csvManager = SessionCsvManager(sessionDir, enabledStreams)

        val mp4File = File(sessionDir, "video.mp4")
        val startUtcMs = System.currentTimeMillis()
        val startElapsedNs = SystemClock.elapsedRealtimeNanos()
        recordingStartElapsedMs = SystemClock.elapsedRealtime()
        val startIso = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(startUtcMs).atOffset(ZoneOffset.UTC))

        val cameraCalibration = cameraController.startRecording(mp4File, csvManager, currentSettings)
        if (cameraCalibration == null) {
            csvManager.closeAndFlush()
            sessionDir.deleteRecursively()
            return
        }

        val sensorSpecs = sensorLogger.startRecording(csvManager, currentSettings)
        if (currentSettings.recordGps) {
            gnssLogger.startRecording(csvManager, currentSettings.recordNmea)
        }

        val initialMetadata = SessionMetadata(
            sessionId = sessionId,
            startTimeUtcMs = startUtcMs,
            startTimeIso = startIso,
            startElapsedRealtimeNs = startElapsedNs,
            device = DeviceInfo(
                manufacturer = Build.MANUFACTURER,
                model = Build.MODEL,
                device = Build.DEVICE,
                androidVersion = Build.VERSION.RELEASE,
                sdkInt = Build.VERSION.SDK_INT
            ),
            camera = cameraCalibration,
            sensors = sensorSpecs,
            settings = currentSettings.toSnapshot()
        )
        repository.writeMetadata(sessionDir, initialMetadata)

        activeCsvManager = csvManager
        activeSessionDir = sessionDir
        activeMetadata = initialMetadata
        _telemetry.value = _telemetry.value.copy(
            isRecording = true,
            currentSessionId = sessionId,
            elapsedMs = 0L
        )
    }

    private fun stopCapture() {
        val csvManager = activeCsvManager ?: return
        val sessionDir = activeSessionDir ?: return
        val baseMetadata = activeMetadata ?: return

        _isFinalizing.value = true
        _telemetry.value = _telemetry.value.copy(isRecording = false)

        cameraController.stopRecording(resumePreview = true)
        val diagnostics = cameraController.getRecordingDiagnostics()
        sensorLogger.stopRecording(resumePreview = true)
        gnssLogger.stopRecording()

        val endUtcMs = System.currentTimeMillis()
        val endElapsedNs = SystemClock.elapsedRealtimeNanos()
        val durationMs = SystemClock.elapsedRealtime() - recordingStartElapsedMs

        viewModelScope.launch(Dispatchers.IO) {
            val counts = csvManager.closeAndFlush()
            val mp4File = File(sessionDir, "video.mp4")
            val ptsCsvFile = File(sessionDir, StreamType.MP4_PTS.fileName)
            val mp4FrameCount = runCatching {
                Mp4PtsExtractor.extractPtsCsv(mp4File, ptsCsvFile)
            }.getOrDefault(0L)

            val finalCounts = counts.copy(
                mp4ExtractedFrames = mp4FrameCount,
                droppedVideoBuffers = diagnostics.droppedVideoBuffers
            )
            val updatedCamera = baseMetadata.camera?.copy(
                observedOpticalStabilizationMode = diagnostics.observedOisMode,
                observedVideoStabilizationMode = diagnostics.observedEisMode
            )
            val finalMetadata = baseMetadata.copy(
                endTimeUtcMs = endUtcMs,
                endElapsedRealtimeNs = endElapsedNs,
                durationMs = durationMs,
                camera = updatedCamera,
                sampleCounts = finalCounts
            )
            repository.writeMetadata(sessionDir, finalMetadata)

            activeCsvManager = null
            activeSessionDir = null
            activeMetadata = null

            val updatedSessions = repository.listSessions()
            val freeMb = repository.getAvailableStorageBytes() / (1024L * 1024L)
            withContext(Dispatchers.Main) {
                _sessions.value = updatedSessions
                _availableStorageMb.value = freeMb
                _isFinalizing.value = false
                _statusMessage.value = "Saved ${baseMetadata.sessionId} (${finalCounts.videoFrames} frames)"
            }
        }
    }

    fun refreshStorageAndSessions() {
        viewModelScope.launch {
            val list = repository.listSessions()
            val freeMb = withContext(Dispatchers.IO) {
                repository.getAvailableStorageBytes() / (1024L * 1024L)
            }
            _sessions.value = list
            _availableStorageMb.value = freeMb
        }
    }

    fun exportToDocuments(summary: SessionSummary) {
        viewModelScope.launch {
            _statusMessage.value = "Exporting ${summary.sessionId}..."
            val result = repository.exportSessionToDocuments(File(summary.directoryPath))
            result.onSuccess { dest ->
                _statusMessage.value = "Exported to $dest"
            }.onFailure { err ->
                _statusMessage.value = "Export failed: ${err.message}"
            }
        }
    }

    fun prepareShareZip(summary: SessionSummary, onUriReady: (Uri, String) -> Unit) {
        viewModelScope.launch {
            _statusMessage.value = "Creating ZIP for ${summary.sessionId}..."
            val result = repository.createSessionZipUri(File(summary.directoryPath))
            result.onSuccess { uri ->
                _statusMessage.value = null
                onUriReady(uri, "${summary.sessionId}.zip")
            }.onFailure { err ->
                _statusMessage.value = "ZIP failed: ${err.message}"
            }
        }
    }

    fun deleteSession(summary: SessionSummary) {
        viewModelScope.launch {
            repository.deleteSession(File(summary.directoryPath))
            refreshStorageAndSessions()
            _statusMessage.value = "Deleted ${summary.sessionId}"
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun onPause() {
        if (!_telemetry.value.isRecording) {
            sensorLogger.stopAll()
            gnssLogger.stopAll()
            cameraController.close()
        }
    }

    fun onResume(hasCamera: Boolean, hasLocation: Boolean) {
        if (!_telemetry.value.isRecording) {
            sensorLogger.startPreview(_settings.value)
            if (hasLocation) {
                gnssLogger.startPreview()
            }
            if (hasCamera) {
                cameraController.openCamera(_settings.value)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cameraController.close()
        sensorLogger.stopAll()
        gnssLogger.stopAll()
        activeCsvManager?.closeAndFlush()
    }

    private fun startTelemetryLoop() {
        viewModelScope.launch {
            while (isActive) {
                val imu = sensorLogger.getLiveSnapshot()
                val gnss = gnssLogger.getLiveSnapshot()
                val isRec = cameraController.isRecording || activeCsvManager != null
                val elapsed = if (isRec) SystemClock.elapsedRealtime() - recordingStartElapsedMs else 0L

                _telemetry.value = LiveTelemetryState(
                    isRecording = isRec,
                    currentSessionId = activeMetadata?.sessionId,
                    elapsedMs = elapsed,
                    accel = imu.accel,
                    gyro = imu.gyro,
                    mag = imu.mag,
                    rotation = imu.rotation,
                    pressureHpa = imu.pressureHpa,
                    latitude = gnss.latitude,
                    longitude = gnss.longitude,
                    altitudeM = gnss.altitudeM,
                    gpsAccuracyM = gnss.accuracyM,
                    speedMps = gnss.speedMps,
                    satellitesTotal = gnss.satellitesTotal,
                    satellitesUsed = gnss.satellitesUsed,
                    avgCn0DbHz = gnss.avgCn0DbHz,
                    videoFrameCount = cameraController.getCapturedFrameCount(),
                    imuSampleCount = imu.sampleCount,
                    gpsFixCount = gnss.fixCount,
                    estimatedImuHz = imu.estimatedHz
                )
                delay(100L)
            }
        }
    }

    private fun buildEnabledStreams(settings: CaptureSettings): Set<StreamType> = buildSet {
        add(StreamType.VIDEO_FRAMES)
        if (settings.recordAccel) add(StreamType.ACCEL)
        if (settings.recordGyro) add(StreamType.GYRO)
        if (settings.recordMag) add(StreamType.MAG)
        if (settings.recordRotationVector) add(StreamType.ROTATION_VECTOR)
        if (settings.recordBarometer) add(StreamType.BAROMETER)
        if (settings.recordGps) {
            add(StreamType.GPS)
            add(StreamType.GNSS_STATUS)
            if (settings.recordNmea) add(StreamType.GNSS_NMEA)
        }
    }

    private fun CaptureSettings.toSnapshot() = CaptureSettingsSnapshot(
        resolution = resolution.label,
        targetFps = targetFps,
        sensorRate = sensorRate.label,
        recordAccel = recordAccel,
        recordGyro = recordGyro,
        recordMag = recordMag,
        recordRotationVector = recordRotationVector,
        recordBarometer = recordBarometer,
        recordGps = recordGps,
        recordNmea = recordNmea,
        recordAudio = recordAudio,
        lockExposureDuringCapture = lockExposureDuringCapture,
        lockFocusDuringCapture = lockFocusDuringCapture,
        enableOpticalStabilization = enableOpticalStabilization,
        enableVideoStabilization = enableVideoStabilization
    )
}
