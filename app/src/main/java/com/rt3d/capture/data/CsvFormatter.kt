package com.rt3d.capture.data

import java.util.Locale

enum class StreamType(val fileName: String, val csvHeader: String) {
    VIDEO_FRAMES(
        fileName = "video_frames.csv",
        csvHeader = "frame_index,frame_number,sensor_timestamp_ns,system_elapsed_ns,utc_ms,exposure_time_ns,rolling_shutter_skew_ns,iso,focal_length_mm,focus_distance_diopters"
    ),
    MP4_PTS(
        fileName = "mp4_frame_pts.csv",
        csvHeader = "frame_index,pts_us,flags"
    ),
    ACCEL(
        fileName = "imu_accel.csv",
        csvHeader = "timestamp_ns,system_elapsed_ns,utc_ms,ax_mps2,ay_mps2,az_mps2,accuracy"
    ),
    GYRO(
        fileName = "imu_gyro.csv",
        csvHeader = "timestamp_ns,system_elapsed_ns,utc_ms,gx_rads,gy_rads,gz_rads,accuracy"
    ),
    MAG(
        fileName = "imu_mag.csv",
        csvHeader = "timestamp_ns,system_elapsed_ns,utc_ms,mx_ut,my_ut,mz_ut,accuracy"
    ),
    ROTATION_VECTOR(
        fileName = "imu_rotation.csv",
        csvHeader = "timestamp_ns,system_elapsed_ns,utc_ms,qx,qy,qz,qw,heading_accuracy_rad,accuracy"
    ),
    BAROMETER(
        fileName = "barometer.csv",
        csvHeader = "timestamp_ns,system_elapsed_ns,utc_ms,pressure_hpa,baro_altitude_m,accuracy"
    ),
    GPS(
        fileName = "gps.csv",
        csvHeader = "elapsed_realtime_ns,system_elapsed_ns,utc_ms,provider,latitude,longitude,altitude_m,accuracy_m,vertical_accuracy_m,speed_mps,speed_accuracy_mps,bearing_deg,bearing_accuracy_deg,satellites_used"
    ),
    GNSS_STATUS(
        fileName = "gnss_status.csv",
        csvHeader = "system_elapsed_ns,utc_ms,total_satellites,used_in_fix,avg_cn0_dbhz"
    ),
    GNSS_NMEA(
        fileName = "gnss_nmea.csv",
        csvHeader = "system_elapsed_ns,nmea_timestamp_ms,sentence"
    )
}

object CsvFormatter {

    fun formatVideoFrame(
        frameIndex: Long,
        frameNumber: Long,
        sensorTimestampNs: Long,
        systemElapsedNs: Long,
        utcMs: Long,
        exposureTimeNs: Long?,
        rollingShutterSkewNs: Long?,
        iso: Int?,
        focalLengthMm: Float?,
        focusDistanceDiopters: Float?
    ): String {
        return buildString(128) {
            append(frameIndex).append(',')
            append(frameNumber).append(',')
            append(sensorTimestampNs).append(',')
            append(systemElapsedNs).append(',')
            append(utcMs).append(',')
            append(exposureTimeNs?.toString() ?: "").append(',')
            append(rollingShutterSkewNs?.toString() ?: "").append(',')
            append(iso?.toString() ?: "").append(',')
            append(focalLengthMm?.let { formatFloat(it, 4) } ?: "").append(',')
            append(focusDistanceDiopters?.let { formatFloat(it, 6) } ?: "")
        }
    }

    fun formatMp4Pts(frameIndex: Long, ptsUs: Long, flags: Int): String {
        return "$frameIndex,$ptsUs,$flags"
    }

    fun formatVector3Sensor(
        timestampNs: Long,
        systemElapsedNs: Long,
        utcMs: Long,
        x: Float,
        y: Float,
        z: Float,
        accuracy: Int
    ): String {
        return String.format(
            Locale.US,
            "%d,%d,%d,%.6f,%.6f,%.6f,%d",
            timestampNs,
            systemElapsedNs,
            utcMs,
            x,
            y,
            z,
            accuracy
        )
    }

    fun formatRotationVector(
        timestampNs: Long,
        systemElapsedNs: Long,
        utcMs: Long,
        qx: Float,
        qy: Float,
        qz: Float,
        qw: Float,
        headingAccuracyRad: Float,
        accuracy: Int
    ): String {
        return String.format(
            Locale.US,
            "%d,%d,%d,%.6f,%.6f,%.6f,%.6f,%.6f,%d",
            timestampNs,
            systemElapsedNs,
            utcMs,
            qx,
            qy,
            qz,
            qw,
            headingAccuracyRad,
            accuracy
        )
    }

    fun formatBarometer(
        timestampNs: Long,
        systemElapsedNs: Long,
        utcMs: Long,
        pressureHpa: Float,
        baroAltitudeM: Float,
        accuracy: Int
    ): String {
        return String.format(
            Locale.US,
            "%d,%d,%d,%.4f,%.3f,%d",
            timestampNs,
            systemElapsedNs,
            utcMs,
            pressureHpa,
            baroAltitudeM,
            accuracy
        )
    }

    fun formatGps(
        elapsedRealtimeNs: Long,
        systemElapsedNs: Long,
        utcMs: Long,
        provider: String,
        latitude: Double,
        longitude: Double,
        altitudeM: Double?,
        accuracyM: Float?,
        verticalAccuracyM: Float?,
        speedMps: Float?,
        speedAccuracyMps: Float?,
        bearingDeg: Float?,
        bearingAccuracyDeg: Float?,
        satellitesUsed: Int
    ): String {
        return buildString(160) {
            append(elapsedRealtimeNs).append(',')
            append(systemElapsedNs).append(',')
            append(utcMs).append(',')
            append(escapeCsv(provider)).append(',')
            append(String.format(Locale.US, "%.8f", latitude)).append(',')
            append(String.format(Locale.US, "%.8f", longitude)).append(',')
            append(altitudeM?.let { String.format(Locale.US, "%.3f", it) } ?: "").append(',')
            append(accuracyM?.let { formatFloat(it, 3) } ?: "").append(',')
            append(verticalAccuracyM?.let { formatFloat(it, 3) } ?: "").append(',')
            append(speedMps?.let { formatFloat(it, 3) } ?: "").append(',')
            append(speedAccuracyMps?.let { formatFloat(it, 3) } ?: "").append(',')
            append(bearingDeg?.let { formatFloat(it, 2) } ?: "").append(',')
            append(bearingAccuracyDeg?.let { formatFloat(it, 2) } ?: "").append(',')
            append(satellitesUsed)
        }
    }

    fun formatGnssStatus(
        systemElapsedNs: Long,
        utcMs: Long,
        totalSatellites: Int,
        usedInFix: Int,
        avgCn0DbHz: Float
    ): String {
        return String.format(
            Locale.US,
            "%d,%d,%d,%d,%.2f",
            systemElapsedNs,
            utcMs,
            totalSatellites,
            usedInFix,
            avgCn0DbHz
        )
    }

    fun formatNmea(systemElapsedNs: Long, nmeaTimestampMs: Long, sentence: String): String {
        return "$systemElapsedNs,$nmeaTimestampMs,${escapeCsv(sentence.trim())}"
    }

    fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        if (!needsQuotes) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    private fun formatFloat(value: Float, decimals: Int): String {
        return String.format(Locale.US, "%.${decimals}f", value)
    }
}
