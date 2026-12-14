package com.rt3d.capture

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rt3d.capture.ui.CaptureScreen
import com.rt3d.capture.ui.CaptureViewModel
import com.rt3d.capture.ui.SessionsScreen
import com.rt3d.capture.ui.theme.RT3DCaptureTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CaptureViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            RT3DCaptureTheme {
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val cameraOptions by viewModel.cameraOptions.collectAsStateWithLifecycle()
                val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
                val sessions by viewModel.sessions.collectAsStateWithLifecycle()
                val availableStorageMb by viewModel.availableStorageMb.collectAsStateWithLifecycle()
                val isFinalizing by viewModel.isFinalizing.collectAsStateWithLifecycle()
                val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

                var showSessions by rememberSaveable { mutableStateOf(false) }
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(telemetry.isRecording) {
                    if (telemetry.isRecording) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                LaunchedEffect(statusMessage) {
                    statusMessage?.let { msg ->
                        snackbarHostState.showSnackbar(msg)
                        viewModel.clearStatusMessage()
                    }
                }

                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (showSessions) {
                            SessionsScreen(
                                sessions = sessions,
                                onBack = { showSessions = false },
                                onExportDocuments = { viewModel.exportToDocuments(it) },
                                onShareZip = { summary ->
                                    viewModel.prepareShareZip(summary) { uri, fileName ->
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/zip"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            putExtra(Intent.EXTRA_SUBJECT, fileName)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        startActivity(Intent.createChooser(shareIntent, "세션 데이터 공유"))
                                    }
                                },
                                onDelete = { viewModel.deleteSession(it) }
                            )
                        } else {
                            CaptureScreen(
                                settings = settings,
                                cameraOptions = cameraOptions,
                                telemetry = telemetry,
                                sessionCount = sessions.size,
                                availableStorageMb = availableStorageMb,
                                isFinalizing = isFinalizing,
                                onPermissionsReady = { hasLoc -> viewModel.onPermissionsGranted(hasLoc) },
                                onAttachPreview = { tv, rot -> viewModel.attachPreview(tv, rot) },
                                onUpdateSettings = { viewModel.updateSettings(it) },
                                onToggleRecord = { viewModel.toggleRecording() },
                                onOpenSessions = {
                                    viewModel.refreshStorageAndSessions()
                                    showSessions = true
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val hasLoc = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        viewModel.onResume(hasCam, hasLoc)
    }

    override fun onPause() {
        super.onPause()
        viewModel.onPause()
    }
}
