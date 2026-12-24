package com.ravyx.smartvr

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : ComponentActivity() {
    private var hasCamera by mutableStateOf(false)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hasCamera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (!hasCamera) permission.launch(Manifest.permission.CAMERA)
        setContent {
            var vrMode by rememberSaveable { mutableStateOf(false) }
            val changeVrMode: (Boolean) -> Unit = { enabled ->
                vrMode = enabled
                requestedOrientation = if (enabled) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
            BackHandler(enabled = vrMode) { changeVrMode(false) }
            LaunchedEffect(vrMode) { setSystemBarsHidden(vrMode) }

            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF72E5BD), background = Color(0xFF0A1110), surface = Color(0xFF111C19))) {
                Surface(Modifier.fillMaxSize(), color = Color.Black) {
                    if (vrMode) {
                        Box(Modifier.fillMaxSize()) {
                            if (hasCamera) CameraPanel(Modifier.fillMaxSize(), vrMode = true)
                            else StatusCard("Allow camera access to start the live view.")
                            TextButton(
                                onClick = { changeVrMode(false) },
                                modifier = Modifier.align(Alignment.TopStart).padding(horizontal = 12.dp, vertical = 8.dp),
                            ) { Text("EXIT VR") }
                        }
                    } else {
                        Column(
                            Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("RAVYX", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    Text("Smart VR", style = MaterialTheme.typography.headlineMedium)
                                }
                                AssistChip(onClick = {}, label = { Text("OFFLINE") })
                            }
                            Spacer(Modifier.height(18.dp))
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                if (hasCamera) CameraPanel(Modifier.fillMaxSize(), vrMode = false)
                                else StatusCard(
                                    if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
                                        "Camera permission is needed to detect objects."
                                    } else {
                                        "Allow camera access to start the live view."
                                    },
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Live detection", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Camera frames stay on this device",
                                        color = Color(0xFF9AA9A3),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                FilledTonalButton(onClick = { changeVrMode(true) }) {
                                    Text("Enter VR")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun setSystemBarsHidden(hidden: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
private fun StatusCard(message: String) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111C19))) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Camera access required", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(message, color = Color(0xFF9AA9A3))
        }
    }
}
