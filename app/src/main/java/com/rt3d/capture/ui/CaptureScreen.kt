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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.rt3d.capture.data.CameraLensOption
import com.rt3d.capture.data.CaptureSettings
import com.rt3d.capture.data.LiveTelemetryState
import com.rt3d.capture.data.VideoResolution
import com.rt3d.capture.ui.components.CameraReticleAndHorizonOverlay
import com.rt3d.capture.ui.components.GnssSignalBars
import com.rt3d.capture.ui.components.ImuMotionSparkline
import com.rt3d.capture.ui.components.ProGlassCard
import com.rt3d.capture.ui.components.ProShutterButton
import com.rt3d.capture.ui.components.SensorTripletMiniCard
import com.rt3d.capture.ui.components.vectorNorm
import com.rt3d.capture.ui.theme.AccentCyan
import com.rt3d.capture.ui.theme.AccentTeal
import com.rt3d.capture.ui.theme.BgDark
import com.rt3d.capture.ui.theme.GlassBorder
import com.rt3d.capture.ui.theme.GlassDark
import com.rt3d.capture.ui.theme.RecordRed
import com.rt3d.capture.ui.theme.TextPrimary
import com.rt3d.capture.ui.theme.TextSecondary
import com.rt3d.capture.ui.theme.WarningAmber
import java.util.Locale

private enum class HudMode { FULL, COMPACT, HIDDEN }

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
    var hudMode by remember { mutableStateOf(HudMode.FULL) }
    var showGrid by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }

    val gyroHistory = remember { mutableStateListOf<Float>() }
    LaunchedEffect(telemetry.gyro, telemetry.elapsedMs) {
        val norm = vectorNorm(telemetry.gyro)
        gyroHistory.add(norm)
        if (gyroHistory.size > 48) {
            gyroHistory.removeAt(0)
        }
    }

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
            .background(BgDark)
    ) {
        // 1. Camera2 Live Preview
        if (hasCameraPerm) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    TextureView(ctx).also { tv ->
                        onAttachPreview(tv, getSafeDisplayRotation(ctx))
                    }
                }
            )
            // 2. Pro Reticle & Live Artificial Horizon
            CameraReticleAndHorizonOverlay(
                showGrid = showGrid,
                accel = telemetry.accel
            )
        } else {
            PermissionPlaceholder(
                onRequestPermissions = { permissionLauncher.launch(requiredPermissions) }
            )
        }

        // Subtle Top & Bottom Cinematic Gradient Scrims
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(150.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                    )
                )
        )

        // 3. Top Instrument Header + Live Telemetry Dashboard
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TopStatusStrip(
                telemetry = telemetry,
                availableStorageMb = availableStorageMb,
                hasLocationPerm = hasLocationPerm
            )

            AnimatedVisibility(
                visible = hudMode != HudMode.HIDDEN,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                ProTelemetryDashboard(
                    telemetry = telemetry,
                    gyroHistory = gyroHistory,
                    compact = hudMode == HudMode.COMPACT
                )
            }
        }

        // 4. Bottom Pro Control Dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Quick-Toggle Instrument Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tap-to-cycle Resolution/FPS preset
                QuickPillButton(
                    text = "${settings.resolution.label}·${settings.targetFps}",
                    active = true,
                    activeColor = AccentCyan,
                    enabled = !telemetry.isRecording,
                    onClick = {
                        val next = cycleVideoPreset(settings.resolution, settings.targetFps)
                        onUpdateSettings(settings.copy(resolution = next.first, targetFps = next.second))
                    }
                )
                QuickPillButton(
                    text = if (settings.enableOpticalStabilization) "OIS ON" else "OIS OFF",
                    active = !settings.enableOpticalStabilization,
                    activeColor = AccentTeal,
                    inactiveColor = WarningAmber,
                    enabled = !telemetry.isRecording,
                    onClick = {
                        onUpdateSettings(
                            settings.copy(enableOpticalStabilization = !settings.enableOpticalStabilization)
                        )
                    }
                )
                QuickPillButton(
                    text = "AE LOCK",
                    icon = if (settings.lockExposureDuringCapture) Icons.Default.Lock else null,
                    active = settings.lockExposureDuringCapture,
                    activeColor = WarningAmber,
                    enabled = !telemetry.isRecording,
                    onClick = {
                        onUpdateSettings(
                            settings.copy(lockExposureDuringCapture = !settings.lockExposureDuringCapture)
                        )
                    }
                )
                QuickPillButton(
                    text = "AF LOCK",
                    icon = if (settings.lockFocusDuringCapture) Icons.Default.Lock else null,
                    active = settings.lockFocusDuringCapture,
                    activeColor = WarningAmber,
                    enabled = !telemetry.isRecording,
                    onClick = {
                        onUpdateSettings(
                            settings.copy(lockFocusDuringCapture = !settings.lockFocusDuringCapture)
                        )
                    }
                )
                QuickPillButton(
                    text = "GRID",
                    icon = Icons.Default.GridOn,
                    active = showGrid,
                    activeColor = AccentTeal,
                    enabled = true,
                    onClick = { showGrid = !showGrid }
                )
            }

            // Camera Lens Segmented Strip
            if (cameraOptions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    cameraOptions.forEach { cam ->
                        val selected = settings.cameraId == cam.cameraId
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (selected) AccentTeal.copy(alpha = 0.22f)
                                    else Color.White.copy(alpha = 0.09f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) AccentTeal else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .clickable(enabled = !telemetry.isRecording) {
                                    onUpdateSettings(settings.copy(cameraId = cam.cameraId))
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = cam.label,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) AccentTeal else TextPrimary.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // Shutter Dock Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Sessions Gallery Pill Button
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BadgedBox(
                        badge = {
                            if (sessionCount > 0) {
                                Badge(
                                    containerColor = AccentTeal,
                                    contentColor = Color(0xFF00211A)
                                ) {
                                    Text(sessionCount.toString(), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    ) {
                        GlassCircleIconButton(
                            icon = Icons.Default.FolderOpen,
                            contentDescription = "세션 목록",
                            enabled = !telemetry.isRecording,
                            onClick = onOpenSessions
                        )
                    }
                    Text(
                        text = "세션",
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Pro Animated Shutter Button
                ProShutterButton(
                    isRecording = telemetry.isRecording,
                    enabled = hasCameraPerm && !isFinalizing,
                    onClick = onToggleRecord
                )

                // Right Controls: HUD Mode + Settings
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GlassCircleIconButton(
                            icon = Icons.Default.Layers,
                            contentDescription = "HUD 모드 전환",
                            tint = if (hudMode == HudMode.HIDDEN) TextSecondary else AccentTeal,
                            enabled = true,
                            onClick = {
                                hudMode = when (hudMode) {
                                    HudMode.FULL -> HudMode.COMPACT
                                    HudMode.COMPACT -> HudMode.HIDDEN
                                    HudMode.HIDDEN -> HudMode.FULL
                                }
                            }
                        )
                        Text(
                            text = when (hudMode) {
                                HudMode.FULL -> "HUD"
                                HudMode.COMPACT -> "MINI"
                                HudMode.HIDDEN -> "OFF"
                            },
                            color = if (hudMode == HudMode.HIDDEN) TextSecondary else AccentTeal,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        GlassCircleIconButton(
                            icon = Icons.Default.Tune,
                            contentDescription = "설정",
                            enabled = !telemetry.isRecording,
                            onClick = { showSettings = true }
                        )
                        Text(
                            text = "설정",
                            color = TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 5. Finalizing Overlay
        if (isFinalizing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.75f)),
                contentAlignment = Alignment.Center
            ) {
                ProGlassCard(
                    cornerRadius = 20.dp,
                    borderColor = AccentTeal.copy(alpha = 0.4f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(color = AccentTeal, strokeWidth = 3.dp)
                        Text(
                            text = "세션 데이터 & MP4 타임스탬프 저장 중",
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "프레임 PTS 추출 및 메타데이터 정리 중...",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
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
private fun TopStatusStrip(
    telemetry: LiveTelemetryState,
    availableStorageMb: Long,
    hasLocationPerm: Boolean
) {
    val borderColor = if (telemetry.isRecording) RecordRed.copy(alpha = 0.65f) else GlassBorder
    ProGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 14.dp,
        borderColor = borderColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: REC Timer / Ready Brand
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (telemetry.isRecording) RecordRed else AccentTeal)
                )
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    text = if (telemetry.isRecording) {
                        "REC ${formatDuration(telemetry.elapsedMs)}"
                    } else {
                        "RT3D READY"
                    },
                    color = if (telemetry.isRecording) RecordRed else TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            // Center: GNSS Signal Bars + Fix
            val hasFix = telemetry.latitude != null
            Row(verticalAlignment = Alignment.CenterVertically) {
                GnssSignalBars(hasFix = hasFix && hasLocationPerm, avgCn0DbHz = telemetry.avgCn0DbHz)
                Spacer(modifier = Modifier.width(6.dp))
                val gpsLabel = when {
                    !hasLocationPerm -> "GPS OFF"
                    hasFix -> String.format(
                        Locale.US,
                        "%.1fm · %dsat",
                        telemetry.gpsAccuracyM ?: 0f,
                        telemetry.satellitesUsed
                    )
                    else -> "WAIT (${telemetry.satellitesTotal})"
                }
                Text(
                    text = gpsLabel,
                    color = if (hasFix) TextPrimary else WarningAmber,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Right: IMU Hz + Storage
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Sensors,
                    contentDescription = null,
                    tint = AccentTeal,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${telemetry.estimatedImuHz}Hz · ${String.format(Locale.US, "%.1fG", availableStorageMb / 1024.0)}",
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun ProTelemetryDashboard(
    telemetry: LiveTelemetryState,
    gyroHistory: List<Float>,
    compact: Boolean
) {
    ProGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 14.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ImuMotionSparkline(
                gyroHistory = gyroHistory,
                modifier = Modifier.fillMaxWidth()
            )

            if (!compact) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SensorTripletMiniCard(
                        title = "ACC",
                        unit = "m/s²",
                        values = telemetry.accel,
                        decimals = 2,
                        modifier = Modifier.weight(1f)
                    )
                    SensorTripletMiniCard(
                        title = "GYR",
                        unit = "r/s",
                        values = telemetry.gyro,
                        decimals = 2,
                        modifier = Modifier.weight(1f)
                    )
                    SensorTripletMiniCard(
                        title = "MAG",
                        unit = "µT",
                        values = telemetry.mag,
                        decimals = 1,
                        modifier = Modifier.weight(1f)
                    )
                }

                // GPS + Baro Telemetry Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (telemetry.latitude != null && telemetry.longitude != null) {
                            String.format(
                                Locale.US,
                                "%.5f, %.5f · %.1fm",
                                telemetry.latitude,
                                telemetry.longitude,
                                telemetry.altitudeM ?: 0.0
                            )
                        } else {
                            "GNSS 위성 탐색 중 (${telemetry.satellitesUsed}/${telemetry.satellitesTotal})"
                        },
                        color = TextPrimary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = telemetry.pressureHpa?.let {
                            String.format(Locale.US, "%.1f hPa", it)
                        } ?: "--- hPa",
                        color = AccentCyan,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (telemetry.isRecording) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(RecordRed.copy(alpha = 0.14f))
                        .border(1.dp, RecordRed.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CounterPill("FRAMES", telemetry.videoFrameCount.toString(), TextPrimary)
                    CounterPill("IMU", telemetry.imuSampleCount.toString(), AccentTeal)
                    CounterPill("GPS", telemetry.gpsFixCount.toString(), AccentCyan)
                }
            }
        }
    }
}

@Composable
private fun CounterPill(label: String, value: String, valueColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "$label ",
            color = TextSecondary,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun QuickPillButton(
    text: String,
    active: Boolean,
    activeColor: Color,
    inactiveColor: Color = TextSecondary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val accent = if (active) activeColor else inactiveColor
    val bg = if (active) accent.copy(alpha = 0.20f) else GlassDark
    val border = if (active) accent.copy(alpha = 0.75f) else GlassBorder

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp)
            )
        }
        Text(
            text = text,
            color = if (active) accent else TextPrimary.copy(alpha = 0.85f),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GlassCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = TextPrimary,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(GlassDark)
            .border(1.dp, GlassBorder, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun PermissionPlaceholder(onRequestPermissions: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0A1422), BgDark))
            )
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        ProGlassCard(
            cornerRadius = 24.dp,
            borderColor = AccentTeal.copy(alpha = 0.35f)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(AccentTeal.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = AccentTeal,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = "RT3DCapture 권한 설정",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "카메라 영상과 고속 IMU·GPS 센서 데이터를 정밀 동기화하여 취득하려면 카메라 및 정밀 위치 권한을 허용해 주세요.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentTeal,
                        contentColor = Color(0xFF00211A)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("권한 허용하고 시작하기", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun cycleVideoPreset(currentRes: VideoResolution, currentFps: Int): Pair<VideoResolution, Int> {
    val presets = listOf(
        VideoResolution.FHD_1080P to 30,
        VideoResolution.FHD_1080P to 60,
        VideoResolution.UHD_4K to 30,
        VideoResolution.HD_720P to 30
    )
    val idx = presets.indexOfFirst { it.first == currentRes && it.second == currentFps }
    return presets[(idx + 1) % presets.size]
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
