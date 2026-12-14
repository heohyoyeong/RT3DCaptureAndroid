package com.rt3d.capture.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import com.rt3d.capture.data.CaptureSettings
import com.rt3d.capture.data.CsvFormatter
import com.rt3d.capture.data.SensorSpecInfo
import com.rt3d.capture.data.SessionCsvManager
import com.rt3d.capture.data.StreamType
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class ImuLiveSnapshot(
    val accel: FloatArray?,
    val gyro: FloatArray?,
    val mag: FloatArray?,
    val rotation: FloatArray?,
    val pressureHpa: Float?,
    val sampleCount: Long,
    val estimatedHz: Int
)

class SensorDataLogger(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var sensorThread: HandlerThread? = null
    private var sensorHandler: Handler? = null

    @Volatile
    private var csvManager: SessionCsvManager? = null

    @Volatile
    private var currentSettings: CaptureSettings = CaptureSettings()

    @Volatile
    private var latestAccel: FloatArray? = null

    @Volatile
    private var latestGyro: FloatArray? = null

    @Volatile
    private var latestMag: FloatArray? = null

    @Volatile
    private var latestRotation: FloatArray? = null

    @Volatile
    private var latestPressure: Float? = null

    private val recordedImuCount = AtomicLong(0L)
    private val rateSampleCounter = AtomicInteger(0)

    @Volatile
    private var rateWindowStartNs: Long = 0L

    @Volatile
    private var estimatedHz: Int = 0

    private val activeSpecs = mutableListOf<SensorSpecInfo>()

    fun startPreview(settings: CaptureSettings) {
        currentSettings = settings
        csvManager = null
        registerSensors(settings, previewOnly = true)
    }

    fun startRecording(csv: SessionCsvManager, settings: CaptureSettings): List<SensorSpecInfo> {
        currentSettings = settings
        recordedImuCount.set(0L)
        rateSampleCounter.set(0)
        rateWindowStartNs = SystemClock.elapsedRealtimeNanos()
        estimatedHz = 0
        csvManager = csv
        registerSensors(settings, previewOnly = false)
        return synchronized(activeSpecs) { activeSpecs.toList() }
    }

    fun stopRecording(resumePreview: Boolean) {
        csvManager = null
        if (resumePreview) {
            registerSensors(currentSettings, previewOnly = true)
        } else {
            stopAll()
        }
    }

    fun stopAll() {
        csvManager = null
        sensorManager.unregisterListener(this)
        sensorThread?.quitSafely()
        sensorThread = null
        sensorHandler = null
    }

    fun getLiveSnapshot(): ImuLiveSnapshot {
        val now = SystemClock.elapsedRealtimeNanos()
        val windowNs = now - rateWindowStartNs
        if (windowNs >= 1_000_000_000L) {
            val count = rateSampleCounter.getAndSet(0)
            estimatedHz = ((count * 1_000_000_000.0) / windowNs).toInt()
            rateWindowStartNs = now
        }
        return ImuLiveSnapshot(
            accel = latestAccel,
            gyro = latestGyro,
            mag = latestMag,
            rotation = latestRotation,
            pressureHpa = latestPressure,
            sampleCount = recordedImuCount.get(),
            estimatedHz = estimatedHz
        )
    }

    private fun ensureHandler(): Handler {
        val existing = sensorHandler
        if (existing != null && sensorThread?.isAlive == true) return existing
        val thread = HandlerThread("RT3D-SensorThread").apply { start() }
        sensorThread = thread
        return Handler(thread.looper).also { sensorHandler = it }
    }

    private fun registerSensors(settings: CaptureSettings, previewOnly: Boolean) {
        sensorManager.unregisterListener(this)
        val handler = ensureHandler()
        val samplingPeriodUs = if (previewOnly) SensorManager.SENSOR_DELAY_UI else settings.sensorRate.delayUs

        val specs = mutableListOf<SensorSpecInfo>()

        fun register(type: Int, streamName: String, enabled: Boolean) {
            if (!enabled) return
            val sensor = sensorManager.getDefaultSensor(type) ?: return
            sensorManager.registerListener(this, sensor, samplingPeriodUs, handler)
            specs += SensorSpecInfo(
                stream = streamName,
                name = sensor.name,
                vendor = sensor.vendor,
                type = sensor.type,
                resolution = sensor.resolution,
                maxRange = sensor.maximumRange,
                minDelayUs = sensor.minDelay,
                maxDelayUs = sensor.maxDelay
            )
        }

        register(Sensor.TYPE_ACCELEROMETER, StreamType.ACCEL.fileName, settings.recordAccel)
        register(Sensor.TYPE_GYROSCOPE, StreamType.GYRO.fileName, settings.recordGyro)
        register(Sensor.TYPE_MAGNETIC_FIELD, StreamType.MAG.fileName, settings.recordMag)
        register(Sensor.TYPE_ROTATION_VECTOR, StreamType.ROTATION_VECTOR.fileName, settings.recordRotationVector)
        register(Sensor.TYPE_PRESSURE, StreamType.BAROMETER.fileName, settings.recordBarometer)

        synchronized(activeSpecs) {
            activeSpecs.clear()
            activeSpecs.addAll(specs)
        }
        rateWindowStartNs = SystemClock.elapsedRealtimeNanos()
        rateSampleCounter.set(0)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val sysElapsedNs = SystemClock.elapsedRealtimeNanos()
        val utcMs = System.currentTimeMillis()
        val activeCsv = csvManager

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                latestAccel = floatArrayOf(event.values[0], event.values[1], event.values[2])
                rateSampleCounter.incrementAndGet()
                if (activeCsv != null) {
                    activeCsv.log(
                        StreamType.ACCEL,
                        CsvFormatter.formatVector3Sensor(
                            event.timestamp,
                            sysElapsedNs,
                            utcMs,
                            event.values[0],
                            event.values[1],
                            event.values[2],
                            event.accuracy
                        )
                    )
                    recordedImuCount.incrementAndGet()
                }
            }

            Sensor.TYPE_GYROSCOPE -> {
                latestGyro = floatArrayOf(event.values[0], event.values[1], event.values[2])
                if (!currentSettings.recordAccel) {
                    rateSampleCounter.incrementAndGet()
                }
                if (activeCsv != null) {
                    activeCsv.log(
                        StreamType.GYRO,
                        CsvFormatter.formatVector3Sensor(
                            event.timestamp,
                            sysElapsedNs,
                            utcMs,
                            event.values[0],
                            event.values[1],
                            event.values[2],
                            event.accuracy
                        )
                    )
                    recordedImuCount.incrementAndGet()
                }
            }

            Sensor.TYPE_MAGNETIC_FIELD -> {
                latestMag = floatArrayOf(event.values[0], event.values[1], event.values[2])
                if (activeCsv != null) {
                    activeCsv.log(
                        StreamType.MAG,
                        CsvFormatter.formatVector3Sensor(
                            event.timestamp,
                            sysElapsedNs,
                            utcMs,
                            event.values[0],
                            event.values[1],
                            event.values[2],
                            event.accuracy
                        )
                    )
                    recordedImuCount.incrementAndGet()
                }
            }

            Sensor.TYPE_ROTATION_VECTOR -> {
                val q = FloatArray(4)
                SensorManager.getQuaternionFromVector(q, event.values)
                // getQuaternionFromVector returns [w, x, y, z]; reorder to [qx, qy, qz, qw]
                val qw = q[0]
                val qx = q[1]
                val qy = q[2]
                val qz = q[3]
                val headingAcc = if (event.values.size >= 5) event.values[4] else -1f
                latestRotation = floatArrayOf(qx, qy, qz, qw)
                if (activeCsv != null) {
                    activeCsv.log(
                        StreamType.ROTATION_VECTOR,
                        CsvFormatter.formatRotationVector(
                            event.timestamp,
                            sysElapsedNs,
                            utcMs,
                            qx,
                            qy,
                            qz,
                            qw,
                            headingAcc,
                            event.accuracy
                        )
                    )
                    recordedImuCount.incrementAndGet()
                }
            }

            Sensor.TYPE_PRESSURE -> {
                val pressure = event.values[0]
                latestPressure = pressure
                if (activeCsv != null) {
                    val alt = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, pressure)
                    activeCsv.log(
                        StreamType.BAROMETER,
                        CsvFormatter.formatBarometer(
                            event.timestamp,
                            sysElapsedNs,
                            utcMs,
                            pressure,
                            alt,
                            event.accuracy
                        )
                    )
                    recordedImuCount.incrementAndGet()
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Accuracy changes are recorded per-sample in each CSV row.
    }
}
