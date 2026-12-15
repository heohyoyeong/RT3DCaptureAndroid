package com.rt3d.capture.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rt3d.capture.data.SessionSummary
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("취득 세션 목록 (${sessions.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                }
            )
        }
    ) { padding ->
        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "아직 저장된 세션이 없습니다.\n카메라 화면에서 녹화를 시작해보세요.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
            onDismissRequest = { deleteTarget = null },
            title = { Text("세션 삭제") },
            text = { Text("${target.sessionId} 데이터를 영구 삭제할까요?") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(target)
                    deleteTarget = null
                }) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("취소")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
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

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.sessionId,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.1fs · %.1f MB · %d files",
                            durationSec,
                            sizeMb,
                            session.fileCount
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onShowDetail) {
                    Icon(Icons.Default.Info, contentDescription = "메타데이터 보기")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "삭제",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (meta != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    meta.camera?.let { cam ->
                        AssistChip(
                            onClick = onShowDetail,
                            label = { Text("${cam.videoWidth}x${cam.videoHeight}@${cam.targetFps}") }
                        )
                    }
                    AssistChip(
                        onClick = onShowDetail,
                        label = { Text("Frames: ${meta.sampleCounts.videoFrames}") }
                    )
                    AssistChip(
                        onClick = onShowDetail,
                        label = {
                            val imuTotal = meta.sampleCounts.accel + meta.sampleCounts.gyro
                            Text("IMU: $imuTotal")
                        }
                    )
                    AssistChip(
                        onClick = onShowDetail,
                        label = { Text("GPS: ${meta.sampleCounts.gps}") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onExportDocuments,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Documents 저장")
                }
                OutlinedButton(
                    onClick = onShareZip,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ZIP 공유")
                }
            }
        }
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
        onDismissRequest = onDismiss,
        title = { Text(summary.sessionId, fontFamily = FontFamily.Monospace) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("경로: ${summary.directoryPath}", style = MaterialTheme.typography.bodySmall)
                if (meta != null) {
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
                            fontFamily = FontFamily.Monospace
                        )
                        cam.orientedVideoIntrinsics?.let { vIntr ->
                            Text(
                                String.format(
                                    Locale.US,
                                    "영상 내부파라미터 (%dx%d): fx=%.2f, fy=%.2f, cx=%.2f, cy=%.2f",
                                    vIntr.width,
                                    vIntr.height,
                                    vIntr.fx,
                                    vIntr.fy,
                                    vIntr.cx,
                                    vIntr.cy
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        } ?: cam.intrinsicCalibration?.let { intr ->
                            Text(
                                "센서 내부파라미터: ${intr.joinToString(", ") { String.format(Locale.US, "%.2f", it) }}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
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
                Spacer(modifier = Modifier.height(4.dp))
                Text("포함 파일 (${files.size}):", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                files.forEach { f ->
                    val kb = f.length() / 1024.0
                    Text(
                        String.format(Locale.US, "• %s (%.1f KB)", f.name, kb),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기")
            }
        }
    )
}
