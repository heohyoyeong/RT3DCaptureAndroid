package com.rt3d.capture.ui

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rt3d.capture.data.SessionSummary
import com.rt3d.capture.ui.theme.AccentCyan
import com.rt3d.capture.ui.theme.AccentTeal
import com.rt3d.capture.ui.theme.BgDark
import com.rt3d.capture.ui.theme.RecordRed
import com.rt3d.capture.ui.theme.SurfaceDark
import com.rt3d.capture.ui.theme.SurfaceElevated
import com.rt3d.capture.ui.theme.TextPrimary
import com.rt3d.capture.ui.theme.TextSecondary
import com.rt3d.capture.ui.theme.WarningAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(
    sessions: List<SessionSummary>,
    onBack: () -> Unit,
    onExportDocuments: (SessionSummary) -> Unit,
    onShareZip: (SessionSummary) -> Unit,
    onDelete: (SessionSummary) -> Unit
) {
    var detailSession by remember { mutableStateOf<SessionSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<SessionSummary?>(null) }

    val totalBytes = remember(sessions) { sessions.sumOf { it.totalSizeBytes } }
    val totalFrames = remember(sessions) { sessions.sumOf { it.metadata?.sampleCounts?.videoFrames ?: 0L } }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "취득 세션 아카이브",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "RT3DCapture Datasets",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SurfaceDark,
                    titleContentColor = TextPrimary,
                    navigationIconContentColor = TextPrimary
                )
            )
        }
    ) { padding ->
        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(SurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            tint = AccentTeal,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = "저장된 세션이 없습니다",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "카메라 화면에서 빨간 녹화 버튼을 눌러\n영상 + IMU + GPS 동시 취득을 시작해 보세요.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    SessionsOverviewBanner(
                        sessionCount = sessions.size,
                        totalSizeMb = totalBytes / (1024.0 * 1024.0),
                        totalFrames = totalFrames
                    )
                }

                items(sessions, key = { it.sessionId }) { session ->
                    SessionCard(
                        session = session,
                        onShowDetail = { detailSession = session },
                        onExportDocuments = { onExportDocuments(session) },
                        onShareZip = { onShareZip(session) },
                        onDelete = { deleteTarget = session }
                    )
                }
            }
        }
    }

    detailSession?.let { summary ->
        SessionDetailDialog(
            summary = summary,
            onDismiss = { detailSession = null }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            containerColor = SurfaceElevated,
            onDismissRequest = { deleteTarget = null },
            title = { Text("세션 삭제", fontWeight = FontWeight.Bold) },
            text = { Text("${target.sessionId}의 영상 및 모든 센서 로그를 영구 삭제할까요?") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(target)
                    deleteTarget = null
                }) {
                    Text("삭제", color = RecordRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("취소", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SessionsOverviewBanner(
    sessionCount: Int,
    totalSizeMb: Double,
    totalFrames: Long
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color(0xFF0E2433), Color(0xFF102A28))
                )
            )
            .border(1.dp, AccentTeal.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BannerStat("세션 수", "$sessionCount", AccentTeal)
            BannerStat("누적 용량", String.format(Locale.US, "%.1f MB", totalSizeMb), AccentCyan)
            BannerStat("총 프레임", "$totalFrames", TextPrimary)
        }
    }
}

@Composable
private fun BannerStat(label: String, value: String, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 11.sp
        )
        Text(
            text = value,
            color = color,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun SessionCard(
    session: SessionSummary,
    onShowDetail: () -> Unit,
    onExportDocuments: () -> Unit,
    onShareZip: () -> Unit,
    onDelete: () -> Unit
) {
    val meta = session.metadata
    val sizeMb = session.totalSizeBytes / (1024.0 * 1024.0)
    val durationSec = session.durationMs / 1000.0
    val videoFile = remember(session.directoryPath) { File(session.directoryPath, "video.mp4") }

    val thumbnail by produceState<Bitmap?>(initialValue = null, key1 = videoFile.absolutePath) {
        value = withContext(Dispatchers.IO) {
            extractVideoThumbnail(videoFile)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceDark)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Video Thumbnail Box
            Box(
                modifier = Modifier
                    .size(width = 72.dp, height = 88.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceElevated)
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fs", durationSec),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Title + Metadata Badges
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = session.sessionId.removePrefix("session_"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = TextPrimary
                    )
                    Row {
                        IconButton(onClick = onShowDetail, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = "상세 정보",
                                tint = AccentCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = "삭제",
                                tint = RecordRed,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Text(
                    text = String.format(Locale.US, "%.1f MB · %d files", sizeMb, session.fileCount),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )

                if (meta != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        meta.camera?.let { cam ->
                            MiniTag("${cam.videoWidth}x${cam.videoHeight}@${cam.targetFps}", AccentCyan)
                            val ois = cam.observedOpticalStabilizationMode ?: if (cam.opticalStabilizationRequested) "ON" else "OFF"
                            MiniTag(
                                text = "OIS:$ois",
                                color = if (ois == "OFF") AccentTeal else WarningAmber
                            )
                        }
                    }
                }
            }
        }

        // Sample Metrics Strip
        if (meta != null) {
            val sc = meta.sampleCounts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceElevated)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricCell("FRAMES", "${sc.videoFrames}", TextPrimary)
                MetricCell("IMU", "${sc.accel + sc.gyro}", AccentTeal)
                MetricCell("GPS", "${sc.gps}", AccentCyan)
                MetricCell("BARO", "${sc.barometer}", TextSecondary)
            }
        }

        // Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onExportDocuments,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentTeal.copy(alpha = 0.16f),
                    contentColor = AccentTeal
                )
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Documents 저장", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onShareZip,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ZIP 공유", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun MiniTag(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun MetricCell(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace
        )
        Text(
            text = value,
            color = color,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SessionDetailDialog(
    summary: SessionSummary,
    onDismiss: () -> Unit
) {
    val files = remember(summary.directoryPath) {
        File(summary.directoryPath).listFiles()?.sortedBy { it.name }.orEmpty()
    }
    val meta = summary.metadata

    AlertDialog(
        containerColor = SurfaceElevated,
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = summary.sessionId,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("경로: ${summary.directoryPath}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                if (meta != null) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Text(
                        "단말: ${meta.device.manufacturer} ${meta.device.model} (Android ${meta.device.androidVersion})",
                        style = MaterialTheme.typography.bodySmall
                    )
                    meta.camera?.let { cam ->
                        Text(
                            "카메라: ID=${cam.cameraId}, ${cam.videoWidth}x${cam.videoHeight}, rot=${cam.orientationHintDeg}°, TS=${cam.timestampSource}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "흔들림 보정: OIS=${cam.observedOpticalStabilizationMode ?: if (cam.opticalStabilizationRequested) "REQ_ON" else "REQ_OFF"} | EIS=${cam.observedVideoStabilizationMode ?: if (cam.videoStabilizationRequested) "REQ_ON" else "REQ_OFF"}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = AccentTeal
                        )
                        cam.orientedVideoIntrinsics?.let { vIntr ->
                            Text(
                                String.format(
                                    Locale.US,
                                    "영상 내부파라미터 (%dx%d):\nfx=%.2f, fy=%.2f, cx=%.2f, cy=%.2f",
                                    vIntr.width,
                                    vIntr.height,
                                    vIntr.fx,
                                    vIntr.fy,
                                    vIntr.cx,
                                    vIntr.cy
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = AccentCyan
                            )
                        } ?: cam.intrinsicCalibration?.let { intr ->
                            Text(
                                "센서 내부파라미터: ${intr.joinToString(", ") { String.format(Locale.US, "%.2f", it) }}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    val sc = meta.sampleCounts
                    Text(
                        "샘플 수:\n" +
                            "• Video Frames: ${sc.videoFrames} (MP4 PTS: ${sc.mp4ExtractedFrames}, Dropped: ${sc.droppedVideoBuffers})\n" +
                            "• Accel: ${sc.accel} | Gyro: ${sc.gyro}\n" +
                            "• Mag: ${sc.mag} | RotVec: ${sc.rotationVector}\n" +
                            "• Baro: ${sc.barometer} | GPS: ${sc.gps} | GNSS Status: ${sc.gnssStatus}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text("포함 파일 (${files.size}):", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                files.forEach { f ->
                    val kb = f.length() / 1024.0
                    Text(
                        String.format(Locale.US, "• %s (%.1f KB)", f.name, kb),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = TextSecondary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기", color = AccentTeal, fontWeight = FontWeight.Bold)
            }
        }
    )
}

private fun extractVideoThumbnail(file: File): Bitmap? {
    if (!file.exists() || file.length() == 0L) return null
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}
