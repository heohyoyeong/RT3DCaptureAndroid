# RT3DCapture

Android app for synchronized **Camera2 video**, **IMU**, **Barometer**, and **GPS/GNSS** data acquisition (designed for 3D reconstruction, SLAM, VIO, and sensor-fusion pipelines).

## Features
- **Camera2 Video + Per-Frame Metadata**
  - H.264 MP4 recording (`720p` / `1080p` / `4K`, `30` / `60` fps) with selectable camera lenses (Main / Ultra-Wide / Tele / Front).
  - Logs `CaptureResult.SENSOR_TIMESTAMP`, exposure time, rolling shutter skew, ISO, focal length, and focus distance for every frame (`video_frames.csv`).
  - Extracts actual encoded MP4 presentation timestamps (`mp4_frame_pts.csv`) via `MediaExtractor` right after stop.
  - Extracts Camera2 calibration & extrinsics (`LENS_INTRINSIC_CALIBRATION`, `LENS_DISTORTION`, `LENS_POSE_ROTATION`, `LENS_POSE_TRANSLATION`, `SENSOR_INFO_TIMESTAMP_SOURCE`) into `session_metadata.json`.
  - Optional AE Lock and AF Lock toggles for consistent photogrammetry/SLAM captures.
- **High-Frequency IMU & Environmental Sensors**
  - Accelerometer (`imu_accel.csv`), Gyroscope (`imu_gyro.csv`), Magnetometer (`imu_mag.csv`), Rotation Vector quaternion (`imu_rotation.csv`), and Barometer (`barometer.csv`).
  - Configurable sampling rate (`Fastest`, `200 Hz`, `100 Hz`, `50 Hz`) with `HIGH_SAMPLING_RATE_SENSORS` support on Android 12+.
  - Non-blocking lock-free-producer `SessionCsvManager` writing on a dedicated background I/O thread.
- **GPS / GNSS**
  - Logs `GPS_PROVIDER` (and `FUSED_PROVIDER` on API 31+) fixes (`gps.csv`), satellite counts & mean CN0 (`gnss_status.csv`), and optional raw NMEA sentences (`gnss_nmea.csv`).
- **Time Synchronization**
  - All streams record monotonic nanosecond timestamps (`SystemClock.elapsedRealtimeNanos()` / `SensorEvent.timestamp` / `CaptureResult.SENSOR_TIMESTAMP`) alongside `utc_ms` and session start anchors in `session_metadata.json`.
- **Session Browser & Export**
  - Stored in app external storage (`Android/data/com.rt3d.capture/files/sessions/<session_id>/`).
  - One-tap **Export to `Documents/RT3DCapture/<session_id>/`** (via `MediaStore`) or **Share as ZIP** (`FileProvider`).

## Session Output Structure
```text
session_YYYYMMDD_HHmmss/
├── video.mp4
├── video_frames.csv
├── mp4_frame_pts.csv
├── imu_accel.csv
├── imu_gyro.csv
├── imu_mag.csv
├── imu_rotation.csv
├── barometer.csv
├── gps.csv
├── gnss_status.csv
├── gnss_nmea.csv          # optional
└── session_metadata.json
```

## Build & Run
1. Open `d:\hhy_Android\RT3DCapture` in **Android Studio** (Ladybug / Meerkat or newer with JDK 17 & Android SDK API 35).
2. Let Gradle sync download dependencies (`gradle-8.9`, AGP `8.7.2`, Kotlin `2.0.21`).
3. Connect an Android 10+ (API 29+) physical device via USB debugging and run the `app` configuration.
4. Or build from terminal (once Android SDK & JDK 17 are configured):
   ```powershell
   .\gradlew assembleDebug
   .\gradlew testDebugUnitTest
   ```
