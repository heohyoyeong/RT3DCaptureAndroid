package com.rt3d.capture.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsNotFixed
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.rt3d.capture.data.CameraLensOption
import com.rt3d.capture.data.CaptureSettings
import com.rt3d.capture.data.LiveTelemetryState
import com.rt3d.capture.ui.theme.AccentTeal
import com.rt3d.capture.ui.theme.RecordRed
import com.rt3d.capture.ui.theme.WarningAmber
import java.util.Locale

@Composable
fun CaptureScreen(
    settings: CaptureSettings,
    cameraOptions: List<CameraLensOption>,
    telemetry: LiveTelemetryState,
    sessionCount: Int,
    availableStorageMb: Long,
    isFinalizing: Boolean,
    onPermissionsReady: (hasLocation: Boolean) -> Unit,
    onAttachPreview: (TextureView, Int) -> Unit,
    onUpdateSettings: (CaptureSettings) -> Unit,
    onToggleRecord: () -> Unit,
    onOpenSessions: () -> Unit
) {
    val context = LocalContext.current
    var showHud by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val requiredPermissions = remember {
        arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.RECORD_AUDIO
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasCameraPerm = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasLocationPerm = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasCameraPerm) {
            onPermissionsReady(hasLocationPerm)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm || !hasLocationPerm) {
            permissionLauncher.launch(requiredPermissions)
        } else {
            onPermissionsReady(hasLocationPerm)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (hasCameraPerm) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    TextureView(ctx).also { tv ->
                        onAttachPreview(tv, getSafeDisplayRotation(ctx))
                    }
                }
            )
        } else {
            PermissionPlaceholder(
                onRequestPermissions = { permissionLauncher.launch(requiredPermissions) }
            )
        }

        // Top Telemetry Bar
        TopTelemetryBar(
            telemetry = telemetry,
            availableStorageMb = availableStorageMb,
            hasLocationPerm = hasLocationPerm,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )

        // Live Sensor HUD Overlay
        AnimatedVisibility(
            visible = showHud,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 12.dp, end = 12.dp, top = 66.dp)
        ) {
            LiveSensorHudCard(telemetry = telemetry)
        }

        // Bottom Controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.58f))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Camera Lens & Quick Config Row
            if (cameraOptions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    cameraOptions.forEach { cam ->
                        FilterChip(
                            selected = settings.cameraId == cam.cameraId,
                            enabled = !telemetry.isRecording,
                            onClick = { onUpdateSettings(settings.copy(cameraId = cam.cameraId)) },
                            label = { Text(cam.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentTeal.copy(alpha = 0.25f),
                                selectedLabelColor = AccentTeal
                            )
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "${settings.resolution.label}·${settings.targetFps}fps" +
                                (if (settings.lockExposureDuringCapture) "·AE" else "") +
                                (if (settings.lockFocusDuringCapture) "·AF" else "") +
                                (if (settings.enableOpticalStabilization) "·OIS" else "·OIS:OFF") +
                                (if (settings.enableVideoStabilization) "·EIS" else ""),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color.White
                        )
                    }
                }
            }

            // Main Record / Sessions / Settings Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Sessions Gallery Button
                IconButton(
                    onClick = onOpenSessions,
                    enabled = !telemetry.isRecording
                ) {
                    BadgedBox(
                        badge = {
                            if (sessionCount > 0) {
                                Badge { Text(sessionCount.toString()) }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = "세션 목록",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                // Record / Stop Button
                RecordShutterButton(
                    isRecording = telemetry.isRecording,
                    enabled = hasCameraPerm && !isFinalizing,
                    onClick = onToggleRecord
                )

                // Right Actions: HUD toggle + Settings
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showHud = !showHud }) {
                        Icon(
                            imageVector = if (showHud) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "센서 HUD 토글",
                            tint = AccentTeal
                        )
                    }
                    IconButton(
                        onClick = { showSettings = true },
                        enabled = !telemetry.isRecording
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "설정",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        if (isFinalizing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = AccentTeal)
                    Text(
                        text = "세션 데이터 및 MP4 타임스탬프 정리 중...",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }

    if (showSettings) {
        SettingsSheet(
            settings = settings,
            onUpdateSettings = onUpdateSettings,
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun TopTelemetryBar(
    telemetry: LiveTelemetryState,
    availableStorageMb: Long,
    hasLocationPerm: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Recording Status + Timer
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (telemetry.isRecording) RecordRed else AccentTeal)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (telemetry.isRecording) {
                        "REC ${formatDuration(telemetry.elapsedMs)}"
                    } else {
                        "READY"
                    },
                    color = if (telemetry.isRecording) RecordRed else Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }

            // GPS Status
            val hasFix = telemetry.latitude != null
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (hasFix) Icons.Default.GpsFixed else Icons.Default.GpsNotFixed,
                    contentDescription = null,
                    tint = when {
                        !hasLocationPerm -> RecordRed
                        hasFix -> AccentTeal
                        else -> WarningAmber
                    },
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                val gpsText = when {
                    !hasLocationPerm -> "GPS OFF"
                    hasFix -> String.format(
                        Locale.US,
                        "%.1fm (%d/%d)",
                        telemetry.gpsAccuracyM ?: 0f,
                        telemetry.satellitesUsed,
                        telemetry.satellitesTotal
                    )
                    else -> "NO FIX (${telemetry.satellitesTotal})"
                }
                Text(
                    text = gpsText,
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }

            // IMU Hz & Free Space
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Sensors,
                    contentDescription = null,
                    tint = AccentTeal,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = "${telemetry.estimatedImuHz}Hz · ${String.format(Locale.US, "%.1fG", availableStorageMb / 1024.0)}",
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun LiveSensorHudCard(telemetry: LiveTelemetryState) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.Black.copy(alpha = 0.58f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            HudLine(
                "ACC",
                telemetry.accel?.let { String.format(Locale.US, "%+6.2f %+6.2f %+6.2f m/s²", it[0], it[1], it[2]) }
                    ?: "---"
            )
            HudLine(
                "GYR",
                telemetry.gyro?.let { String.format(Locale.US, "%+6.3f %+6.3f %+6.3f rad/s", it[0], it[1], it[2]) }
                    ?: "---"
            )
            HudLine(
                "MAG",
                telemetry.mag?.let { String.format(Locale.US, "%+6.1f %+6.1f %+6.1f uT", it[0], it[1], it[2]) }
                    ?: "---"
            )
            HudLine(
                "BAR",
                telemetry.pressureHpa?.let { String.format(Locale.US, "%.2f hPa", it) } ?: "---"
            )
            HudLine(
                "GPS",
                if (telemetry.latitude != null && telemetry.longitude != null) {
                    String.format(
                        Locale.US,
                        "%.6f, %.6f | Alt %.1fm",
                        telemetry.latitude,
                        telemetry.longitude,
                        telemetry.altitudeM ?: 0.0
                    )
                } else {
                    "수신 대기 중 (위성 ${telemetry.satellitesUsed}/${telemetry.satellitesTotal})"
                }
            )
            if (telemetry.isRecording) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "FRAMES: ${telemetry.videoFrameCount}  |  IMU: ${telemetry.imuSampleCount}  |  GPS: ${telemetry.gpsFixCount}",
                    color = AccentTeal,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun HudLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "$label ",
            color = AccentTeal,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )
        Text(
            text = value,
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun RecordShutterButton(
    isRecording: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(76.dp)
            .clip(CircleShape)
            .border(4.dp, Color.White, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (isRecording) 30.dp else 58.dp)
                .clip(if (isRecording) RoundedCornerShape(6.dp) else CircleShape)
                .background(if (enabled) RecordRed else Color.Gray)
        )
    }
}

@Composable
private fun PermissionPlaceholder(onRequestPermissions: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "카메라 및 GPS 권한 필요",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "영상과 IMU/GPS 센서 데이터를 동기화하여 취득하려면 카메라 및 정밀 위치 권한을 허용해 주세요.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onRequestPermissions) {
                Text("권한 허용하기")
            }
        }
    }
}

private fun formatDuration(elapsedMs: Long): String {
    val totalTenths = elapsedMs / 100L
    val tenths = (totalTenths % 10).toInt()
    val totalSec = (totalTenths / 10).toInt()
    val sec = totalSec % 60
    val min = totalSec / 60
    return String.format(Locale.US, "%02d:%02d.%d", min, sec, tenths)
}

@Suppress("DEPRECATION")
private fun getSafeDisplayRotation(context: Context): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.display?.rotation ?: Surface.ROTATION_0
    } else {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        wm.defaultDisplay.rotation
    }
}
