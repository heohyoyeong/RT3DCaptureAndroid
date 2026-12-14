package com.rt3d.capture.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class CsvFormatterTest {

    @Test
    fun formatVector3Sensor_usesDotDecimalEvenUnderNonUsLocale() {
        val prev = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            val row = CsvFormatter.formatVector3Sensor(
                timestampNs = 123456789L,
                systemElapsedNs = 123457000L,
                utcMs = 1700000000000L,
                x = 0.123456f,
                y = -1.5f,
                z = 9.80665f,
                accuracy = 3
            )
            assertEquals("123456789,123457000,1700000000000,0.123456,-1.500000,9.806650,3", row)
        } finally {
            Locale.setDefault(prev)
        }
    }

    @Test
    fun formatVideoFrame_handlesOptionalNullFields() {
        val row = CsvFormatter.formatVideoFrame(
            frameIndex = 0L,
            frameNumber = 42L,
            sensorTimestampNs = 999999L,
            systemElapsedNs = 1000100L,
            utcMs = 1700000000123L,
            exposureTimeNs = 10_000_000L,
            rollingShutterSkewNs = null,
            iso = 200,
            focalLengthMm = 4.75f,
            focusDistanceDiopters = null
        )
        assertEquals("0,42,999999,1000100,1700000000123,10000000,,200,4.7500,", row)
    }

    @Test
    fun formatGps_escapesProviderAndFormatsCoordinates() {
        val row = CsvFormatter.formatGps(
            elapsedRealtimeNs = 5000000000L,
            systemElapsedNs = 5000001000L,
            utcMs = 1700000000000L,
            provider = "gps",
            latitude = 37.56651234,
            longitude = 126.97801234,
            altitudeM = 48.5,
            accuracyM = 3.2f,
            verticalAccuracyM = 4.5f,
            speedMps = 1.25f,
            speedAccuracyMps = 0.3f,
            bearingDeg = 90.0f,
            bearingAccuracyDeg = 5.0f,
            satellitesUsed = 14
        )
        assertTrue(row.startsWith("5000000000,5000001000,1700000000000,gps,37.56651234,126.97801234,48.500,3.200,"))
        assertTrue(row.endsWith(",14"))
    }

    @Test
    fun escapeCsv_quotesCommasAndQuotes() {
        assertEquals("plain", CsvFormatter.escapeCsv("plain"))
        assertEquals("\"a,b\"", CsvFormatter.escapeCsv("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvFormatter.escapeCsv("say \"hi\""))
    }
}
