package com.rt3d.capture.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rt3d.capture.data.CaptureSettings
import com.rt3d.capture.data.SensorRate
import com.rt3d.capture.data.VideoResolution
import com.rt3d.capture.ui.theme.AccentCyan
import com.rt3d.capture.ui.theme.AccentTeal
import com.rt3d.capture.ui.theme.SurfaceDark
import com.rt3d.capture.ui.theme.SurfaceElevated
import com.rt3d.capture.ui.theme.TextPrimary
import com.rt3d.capture.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: CaptureSettings,
    onUpdateSettings: (CaptureSettings) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = "취득 설정",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "Camera2 · IMU · GNSS Capture Configuration",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Camera Section Card
            SettingsSectionCard(
                title = "카메라 및 영상",
                icon = Icons.Default.Videocam,
                accent = AccentCyan
            ) {
                Text("해상도", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                SegmentedOptionRow(
                    options = VideoResolution.entries.map { it.label },
                    selectedIndex = VideoResolution.entries.indexOf(settings.resolution),
                    onSelect = { idx ->
                        onUpdateSettings(settings.copy(resolution = VideoResolution.entries[idx]))
                    }
                )

                Text("목표 프레임레이트", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                val fpsOptions = listOf(30, 60)
                SegmentedOptionRow(
                    options = fpsOptions.map { "$it fps" },
                    selectedIndex = fpsOptions.indexOf(settings.targetFps).coerceAtLeast(0),
                    onSelect = { idx ->
                        onUpdateSettings(settings.copy(targetFps = fpsOptions[idx]))
                    }
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.07f))

                SettingSwitchRow(
                    title = "녹화 중 노출 잠금 (AE Lock)",
                    subtitle = "조도 변화로 인한 밝기 튐 방지 (3D 복원 권장)",
                    checked = settings.lockExposureDuringCapture,
                    onCheckedChange = { onUpdateSettings(settings.copy(lockExposureDuringCapture = it)) }
                )
                SettingSwitchRow(
                    title = "녹화 중 초점 잠금 (AF Lock)",
                    subtitle = "프리뷰의 현재 초점 거리를 녹화 중 고정",
                    checked = settings.lockFocusDuringCapture,
                    onCheckedChange = { onUpdateSettings(settings.copy(lockFocusDuringCapture = it)) }
                )
                SettingSwitchRow(
                    title = "광학식 흔들림 보정 (OIS)",
                    subtitle = "기본 OFF (정밀 SLAM/VIO 권장). 블러 방지가 우선이면 ON",
                    checked = settings.enableOpticalStabilization,
                    onCheckedChange = { onUpdateSettings(settings.copy(enableOpticalStabilization = it)) }
                )
                SettingSwitchRow(
                    title = "전자식 흔들림 보정 (EIS)",
                    subtitle = "기본 OFF (3D/IMU 융합 시 OFF 필수 — 영상 크롭·왜곡 발생)",
                    checked = settings.enableVideoStabilization,
                    onCheckedChange = { onUpdateSettings(settings.copy(enableVideoStabilization = it)) }
                )
                SettingSwitchRow(
                    title = "오디오 녹음 (Audio)",
                    subtitle = "MP4에 마이크 오디오 트랙 포함",
                    checked = settings.recordAudio,
                    onCheckedChange = { onUpdateSettings(settings.copy(recordAudio = it)) }
                )
            }

            // Sensors Section Card
            SettingsSectionCard(
                title = "IMU 및 환경 센서",
                icon = Icons.Default.Sensors,
                accent = AccentTeal
            ) {
                Text("센서 샘플링 레이트", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                SegmentedOptionRow(
                    options = SensorRate.entries.map { it.label },
                    selectedIndex = SensorRate.entries.indexOf(settings.sensorRate),
                    onSelect = { idx ->
                        onUpdateSettings(settings.copy(sensorRate = SensorRate.entries[idx]))
                    }
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.07f))

                SettingSwitchRow(
                    title = "가속도계 (Accelerometer)",
                    subtitle = "3축 선형+중력 가속도 (m/s²)",
                    checked = settings.recordAccel,
                    onCheckedChange = { onUpdateSettings(settings.copy(recordAccel = it)) }
                )
                SettingSwitchRow(
                    title = "자이로스코프 (Gyroscope)",
                    subtitle = "3축 각속도 (rad/s)",
                    checked = settings.recordGyro,
                    onCheckedChange = { onUpdateSettings(settings.copy(recordGyro = it)) }
                )
                SettingSwitchRow(
                    title = "지자기 센서 (Magnetometer)",
                    subtitle = "3축 자기장 (µT)",
                    checked = settings.recordMag,
                    onCheckedChange = { onUpdateSettings(settings.copy(recordMag = it)) }
                )
                SettingSwitchRow(
                    title = "회전 벡터 (Rotation Vector)",
                    subtitle = "융합 자세 쿼터니언 (qx, qy, qz, qw)",
                    checked = settings.recordRotationVector,
                    onCheckedChange = { onUpdateSettings(settings.copy(recordRotationVector = it)) }
                )
                SettingSwitchRow(
                    title = "기압계 (Barometer)",
                    subtitle = "대기압 (hPa) 및 상대 기압 고도 (m)",
                    checked = settings.recordBarometer,
                    onCheckedChange = { onUpdateSettings(settings.copy(recordBarometer = it)) }
                )
            }

            // GPS Section Card
            SettingsSectionCard(
                title = "위치 및 위성 (GPS / GNSS)",
                icon = Icons.Default.GpsFixed,
                accent = AccentCyan
            ) {
                SettingSwitchRow(
                    title = "GPS / GNSS 위치 기록",
                    subtitle = "위도·경도·고도·속도 및 위성 상태(CN0)",
                    checked = settings.recordGps,
                    onCheckedChange = { onUpdateSettings(settings.copy(recordGps = it)) }
                )
                SettingSwitchRow(
                    title = "원시 NMEA 문장 로그",
                    subtitle = "GNSS NMEA-0183 원문 별도 저장",
                    checked = settings.recordNmea,
                    enabled = settings.recordGps,
                    onCheckedChange = { onUpdateSettings(settings.copy(recordNmea = it)) }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceElevated)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        }
        content()
    }
}

@Composable
private fun SegmentedOptionRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SurfaceDark)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) AccentTeal.copy(alpha = 0.22f) else Color.Transparent)
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) AccentTeal else Color.Transparent,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) AccentTeal else TextSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) TextPrimary else TextSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                fontSize = 11.sp
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF00211A),
                checkedTrackColor = AccentTeal
            )
        )
    }
}
