package com.rt3d.capture.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rt3d.capture.data.CaptureSettings
import com.rt3d.capture.data.SensorRate
import com.rt3d.capture.data.VideoResolution

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    settings: CaptureSettings,
    onUpdateSettings: (CaptureSettings) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "취득 설정 (Capture Settings)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            SectionTitle("카메라 및 영상 (Camera & Video)")

            Text("해상도 (Resolution)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VideoResolution.entries.forEach { res ->
                    FilterChip(
                        selected = settings.resolution == res,
                        onClick = { onUpdateSettings(settings.copy(resolution = res)) },
                        label = { Text(res.label) }
                    )
                }
            }

            Text("목표 프레임레이트 (Target FPS)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60).forEach { fps ->
                    FilterChip(
                        selected = settings.targetFps == fps,
                        onClick = { onUpdateSettings(settings.copy(targetFps = fps)) },
                        label = { Text("$fps fps") }
                    )
                }
            }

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
                subtitle = "기본 OFF (정밀 SLAM/VIO 권장). 모션 블러 방지가 우선이면 ON",
                checked = settings.enableOpticalStabilization,
                onCheckedChange = { onUpdateSettings(settings.copy(enableOpticalStabilization = it)) }
            )
            SettingSwitchRow(
                title = "전자식 흔들림 보정 (EIS)",
                subtitle = "기본 OFF (3D/IMU 융합 시 반드시 OFF 권장 — 영상 크롭/왜곡 발생)",
                checked = settings.enableVideoStabilization,
                onCheckedChange = { onUpdateSettings(settings.copy(enableVideoStabilization = it)) }
            )
            SettingSwitchRow(
                title = "오디오 녹음 (Audio)",
                subtitle = "MP4에 마이크 오디오 트랙 포함",
                checked = settings.recordAudio,
                onCheckedChange = { onUpdateSettings(settings.copy(recordAudio = it)) }
            )

            HorizontalDivider()
            SectionTitle("IMU 및 환경 센서 (Sensors)")

            Text("센서 샘플링 레이트 (Sampling Rate)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SensorRate.entries.forEach { rate ->
                    FilterChip(
                        selected = settings.sensorRate == rate,
                        onClick = { onUpdateSettings(settings.copy(sensorRate = rate)) },
                        label = { Text(rate.label) }
                    )
                }
            }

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
                subtitle = "3축 자기장 (uT)",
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
                subtitle = "대기압 (hPa) 및 기압 고도 (m)",
                checked = settings.recordBarometer,
                onCheckedChange = { onUpdateSettings(settings.copy(recordBarometer = it)) }
            )

            HorizontalDivider()
            SectionTitle("위치 및 위성 (GPS / GNSS)")

            SettingSwitchRow(
                title = "GPS / GNSS 위치 기록",
                subtitle = "위도/경도/고도/속도 및 위성 상태(CN0)",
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

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold
    )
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
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}
