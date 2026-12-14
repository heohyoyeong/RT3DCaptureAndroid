package com.rt3d.capture.camera

import android.media.MediaExtractor
import android.media.MediaFormat
import com.rt3d.capture.data.CsvFormatter
import com.rt3d.capture.data.StreamType
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter

object Mp4PtsExtractor {

    fun extractPtsCsv(mp4File: File, outputCsvFile: File): Long {
        if (!mp4File.exists() || mp4File.length() == 0L) return 0L
        val extractor = MediaExtractor()
        var frameCount = 0L
        try {
            extractor.setDataSource(mp4File.absolutePath)
            var videoTrackIndex = -1
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("video/")) {
                    videoTrackIndex = i
                    break
                }
            }
            if (videoTrackIndex < 0) return 0L
            extractor.selectTrack(videoTrackIndex)

            BufferedWriter(FileWriter(outputCsvFile, false), 32 * 1024).use { bw ->
                bw.write(StreamType.MP4_PTS.csvHeader)
                bw.newLine()
                while (true) {
                    val sampleTimeUs = extractor.sampleTime
                    if (sampleTimeUs < 0) break
                    val flags = extractor.sampleFlags
                    bw.write(CsvFormatter.formatMp4Pts(frameCount, sampleTimeUs, flags))
                    bw.newLine()
                    frameCount++
                    if (!extractor.advance()) break
                }
            }
        } finally {
            runCatching { extractor.release() }
        }
        return frameCount
    }
}
