package com.rt3d.capture.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionCsvManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun writesHeadersAndFlushesAllQueuedRowsOnClose() {
        val sessionDir = tempFolder.newFolder("session_test")
        val manager = SessionCsvManager(
            sessionDir = sessionDir,
            enabledStreams = setOf(StreamType.ACCEL, StreamType.GPS)
        )

        repeat(50) { idx ->
            manager.log(
                StreamType.ACCEL,
                CsvFormatter.formatVector3Sensor(idx * 1000L, idx * 1000L, 1700000000000L + idx, 0f, 0f, 9.81f, 3)
            )
        }
        manager.log(
            StreamType.GPS,
            CsvFormatter.formatGps(1000L, 1000L, 1700000000000L, "gps", 37.5, 127.0, null, null, null, null, null, null, null, 10)
        )

        val counts = manager.closeAndFlush()

        assertEquals(50L, counts.accel)
        assertEquals(1L, counts.gps)

        val accelLines = File(sessionDir, StreamType.ACCEL.fileName).readLines()
        assertEquals(51, accelLines.size)
        assertEquals(StreamType.ACCEL.csvHeader, accelLines.first())

        val gpsLines = File(sessionDir, StreamType.GPS.fileName).readLines()
        assertEquals(2, gpsLines.size)
        assertTrue(gpsLines[1].contains("37.50000000"))
    }
}
