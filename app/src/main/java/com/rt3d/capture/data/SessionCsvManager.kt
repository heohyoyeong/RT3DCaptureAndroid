package com.rt3d.capture.data

import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.util.EnumMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class SessionCsvManager(
    private val sessionDir: File,
    enabledStreams: Set<StreamType>
) {
    private sealed interface QueueItem {
        data class Row(val stream: StreamType, val line: String) : QueueItem
        data object Stop : QueueItem
    }

    private val queue = LinkedBlockingQueue<QueueItem>()
    private val writers = EnumMap<StreamType, BufferedWriter>(StreamType::class.java)
    private val counts = EnumMap<StreamType, AtomicLong>(StreamType::class.java)
    private val accepting = AtomicBoolean(true)
    private val writerThread: Thread

    init {
        if (!sessionDir.exists()) {
            sessionDir.mkdirs()
        }
        for (stream in enabledStreams) {
            val file = File(sessionDir, stream.fileName)
            val bw = BufferedWriter(FileWriter(file, false), 64 * 1024)
            bw.write(stream.csvHeader)
            bw.newLine()
            writers[stream] = bw
            counts[stream] = AtomicLong(0L)
        }

        writerThread = Thread({
            drainLoop()
        }, "RT3D-CsvWriter")
        writerThread.start()
    }

    fun log(stream: StreamType, line: String) {
        if (!accepting.get() || !writers.containsKey(stream)) return
        queue.offer(QueueItem.Row(stream, line))
    }

    fun getCount(stream: StreamType): Long = counts[stream]?.get() ?: 0L

    fun closeAndFlush(): SampleCounts {
        if (accepting.compareAndSet(true, false)) {
            queue.offer(QueueItem.Stop)
            writerThread.join(10_000)
        }
        return SampleCounts(
            videoFrames = getCount(StreamType.VIDEO_FRAMES),
            mp4ExtractedFrames = getCount(StreamType.MP4_PTS),
            accel = getCount(StreamType.ACCEL),
            gyro = getCount(StreamType.GYRO),
            mag = getCount(StreamType.MAG),
            rotationVector = getCount(StreamType.ROTATION_VECTOR),
            barometer = getCount(StreamType.BAROMETER),
            gps = getCount(StreamType.GPS),
            gnssStatus = getCount(StreamType.GNSS_STATUS),
            nmea = getCount(StreamType.GNSS_NMEA)
        )
    }

    private fun drainLoop() {
        try {
            while (true) {
                when (val item = queue.take()) {
                    is QueueItem.Row -> {
                        val writer = writers[item.stream] ?: continue
                        writer.write(item.line)
                        writer.newLine()
                        counts[item.stream]?.incrementAndGet()
                    }
                    QueueItem.Stop -> break
                }
            }
            // Drain any stragglers that were offered right before Stop
            while (true) {
                val item = queue.poll() ?: break
                if (item is QueueItem.Row) {
                    val writer = writers[item.stream] ?: continue
                    writer.write(item.line)
                    writer.newLine()
                    counts[item.stream]?.incrementAndGet()
                }
            }
        } finally {
            writers.values.forEach { writer ->
                runCatching {
                    writer.flush()
                    writer.close()
                }
            }
        }
    }
}
