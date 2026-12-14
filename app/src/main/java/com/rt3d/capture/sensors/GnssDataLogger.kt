package com.rt3d.capture.sensors

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.OnNmeaMessageListener
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.rt3d.capture.data.CsvFormatter
import com.rt3d.capture.data.SessionCsvManager
import com.rt3d.capture.data.StreamType
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class GnssLiveSnapshot(
    val latitude: Double?,
    val longitude: Double?,
    val altitudeM: Double?,
    val accuracyM: Float?,
    val speedMps: Float?,
    val satellitesTotal: Int,
    val satellitesUsed: Int,
    val avgCn0DbHz: Float,
    val fixCount: Long
)

class GnssDataLogger(private val context: Context) {

    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private var gnssThread: HandlerThread? = null
    private var gnssHandler: Handler? = null

    @Volatile
    private var csvManager: SessionCsvManager? = null

    @Volatile
    private var recordNmea: Boolean = false

    @Volatile
    private var latestLocation: Location? = null

    private val satTotal = AtomicInteger(0)
    private val satUsed = AtomicInteger(0)

    @Volatile
    private var avgCn0: Float = 0f

    private val recordedFixCount = AtomicLong(0L)
    private var isStarted = false

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            latestLocation = location
            val activeCsv = csvManager ?: return
            val sysElapsedNs = SystemClock.elapsedRealtimeNanos()
            val utcMs = System.currentTimeMillis()
            val row = CsvFormatter.formatGps(
                elapsedRealtimeNs = location.elapsedRealtimeNanos,
                systemElapsedNs = sysElapsedNs,
                utcMs = location.time.takeIf { it > 0L } ?: utcMs,
                provider = location.provider ?: "unknown",
                latitude = location.latitude,
                longitude = location.longitude,
                altitudeM = if (location.hasAltitude()) location.altitude else null,
                accuracyM = if (location.hasAccuracy()) location.accuracy else null,
                verticalAccuracyM = if (location.hasVerticalAccuracy()) location.verticalAccuracyMeters else null,
                speedMps = if (location.hasSpeed()) location.speed else null,
                speedAccuracyMps = if (location.hasSpeedAccuracy()) location.speedAccuracyMetersPerSecond else null,
                bearingDeg = if (location.hasBearing()) location.bearing else null,
                bearingAccuracyDeg = if (location.hasBearingAccuracy()) location.bearingAccuracyDegrees else null,
                satellitesUsed = satUsed.get()
            )
            activeCsv.log(StreamType.GPS, row)
            recordedFixCount.incrementAndGet()
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private val gnssStatusCallback = object : GnssStatus.Callback() {
        override fun onSatelliteStatusChanged(status: GnssStatus) {
            val total = status.satelliteCount
            var used = 0
            var cn0Sum = 0f
            var cn0Count = 0
            for (i in 0 until total) {
                if (status.usedInFix(i)) {
                    used++
                }
                val cn0 = status.getCn0DbHz(i)
                if (cn0 > 0f) {
                    cn0Sum += cn0
                    cn0Count++
                }
            }
            val meanCn0 = if (cn0Count > 0) cn0Sum / cn0Count else 0f
            satTotal.set(total)
            satUsed.set(used)
            avgCn0 = meanCn0

            val activeCsv = csvManager ?: return
            val sysElapsedNs = SystemClock.elapsedRealtimeNanos()
            val utcMs = System.currentTimeMillis()
            activeCsv.log(
                StreamType.GNSS_STATUS,
                CsvFormatter.formatGnssStatus(sysElapsedNs, utcMs, total, used, meanCn0)
            )
        }
    }

    private val nmeaListener = OnNmeaMessageListener { message, timestamp ->
        val activeCsv = csvManager ?: return@OnNmeaMessageListener
        if (!recordNmea || message.isNullOrBlank()) return@OnNmeaMessageListener
        val sysElapsedNs = SystemClock.elapsedRealtimeNanos()
        activeCsv.log(StreamType.GNSS_NMEA, CsvFormatter.formatNmea(sysElapsedNs, timestamp, message))
    }

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun startPreview() {
        if (!hasLocationPermission() || isStarted) return
        val thread = HandlerThread("RT3D-GnssThread").apply { start() }
        val handler = Handler(thread.looper)
        gnssThread = thread
        gnssHandler = handler

        val providers = locationManager.allProviders
        if (providers.contains(LocationManager.GPS_PROVIDER)) {
            runCatching {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    0L,
                    0f,
                    locationListener,
                    thread.looper
                )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && providers.contains(LocationManager.FUSED_PROVIDER)) {
            runCatching {
                locationManager.requestLocationUpdates(
                    LocationManager.FUSED_PROVIDER,
                    500L,
                    0f,
                    locationListener,
                    thread.looper
                )
            }
        }
        runCatching {
            locationManager.registerGnssStatusCallback(gnssStatusCallback, handler)
        }
        runCatching {
            locationManager.addNmeaListener(nmeaListener, handler)
        }
        isStarted = true
    }

    fun startRecording(csv: SessionCsvManager, enableNmea: Boolean) {
        recordedFixCount.set(0L)
        recordNmea = enableNmea
        csvManager = csv
        if (!isStarted) {
            startPreview()
        }
    }

    fun stopRecording() {
        csvManager = null
        recordNmea = false
    }

    @SuppressLint("MissingPermission")
    fun stopAll() {
        csvManager = null
        if (!isStarted) return
        runCatching { locationManager.removeUpdates(locationListener) }
        runCatching { locationManager.unregisterGnssStatusCallback(gnssStatusCallback) }
        runCatching { locationManager.removeNmeaListener(nmeaListener) }
        gnssThread?.quitSafely()
        gnssThread = null
        gnssHandler = null
        isStarted = false
    }

    fun getLiveSnapshot(): GnssLiveSnapshot {
        val loc = latestLocation
        return GnssLiveSnapshot(
            latitude = loc?.latitude,
            longitude = loc?.longitude,
            altitudeM = loc?.takeIf { it.hasAltitude() }?.altitude,
            accuracyM = loc?.takeIf { it.hasAccuracy() }?.accuracy,
            speedMps = loc?.takeIf { it.hasSpeed() }?.speed,
            satellitesTotal = satTotal.get(),
            satellitesUsed = satUsed.get(),
            avgCn0DbHz = avgCn0,
            fixCount = recordedFixCount.get()
        )
    }
}
