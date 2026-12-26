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
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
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
        val preferences = getSharedPreferences(SETTINGS_PREFERENCES, MODE_PRIVATE)
        setContent {
            var vrMode by rememberSaveable { mutableStateOf(false) }
            var world by rememberSaveable { mutableStateOf("") }
            BackHandler(enabled = world.isNotEmpty()) { world = if (world == "gallery") "" else "gallery" }
            var settingsOpen by rememberSaveable { mutableStateOf(false) }
            var modelName by rememberSaveable {
                mutableStateOf(preferences.getString(PREF_MODEL, DetectorModel.STANDARD.name) ?: DetectorModel.STANDARD.name)
            }
            var threshold by rememberSaveable {
                mutableFloatStateOf(preferences.getFloat(PREF_THRESHOLD, DetectionSettings.DEFAULT_THRESHOLD).coerceIn(
                    DetectionSettings.MIN_THRESHOLD,
                    DetectionSettings.MAX_THRESHOLD,
                ))
            }
            val detectorModel = DetectorModel.values().firstOrNull { it.name == modelName } ?: DetectorModel.STANDARD
            val detectorSettings = remember(detectorModel, threshold) { DetectionSettings(detectorModel, threshold) }

            val changeVrMode: (Boolean) -> Unit = { enabled ->
                vrMode = enabled
                requestedOrientation = if (enabled) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
            BackHandler(enabled = vrMode) { changeVrMode(false) }
            LaunchedEffect(vrMode, world) { setSystemBarsHidden(vrMode || world == "observatory" || world == "range" || world == "haunted") }

            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF67EDFA), secondary = Color(0xFFC29AFF), secondaryContainer = Color(0xFF40325C), surfaceContainerHigh = Color(0xFF172639), background = Color(0xFF091524), surface = Color(0xFF122034))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (world.isNotEmpty()) {
                        WorldScreen(world, onEnter = { world = it }, onBack = { world = if (world == "gallery") "" else "gallery" })
                    } else if (vrMode) {
                        Box(Modifier.fillMaxSize()) {
                            if (hasCamera) CameraPanel(Modifier.fillMaxSize(), vrMode = true, settings = detectorSettings)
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
                                Column(horizontalAlignment = Alignment.End) {
                                    TextButton(onClick = { world = "gallery" }) { Text("3D World") }
                                    TextButton(onClick = { settingsOpen = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                        Text("Settings")
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                if (hasCamera) CameraPanel(Modifier.fillMaxSize(), vrMode = false, settings = detectorSettings)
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
                                    Text("Live detection · ${detectorModel.displayName}", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Minimum confidence ${(threshold * 100).toInt()}% · frames stay on this device",
                                        color = Color(0xFFABBDCD),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                FilledTonalButton(onClick = { changeVrMode(true) }) {
                                    Text("Enter VR")
                                }
                            }
                        }
                    }
                    if (settingsOpen) {
                        DetectionSettingsDialog(
                            selectedModel = detectorModel,
                            threshold = threshold,
                            onDismiss = { settingsOpen = false },
                            onSave = { model, newThreshold ->
                                modelName = model.name
                                threshold = newThreshold
                                preferences.edit()
                                    .putString(PREF_MODEL, model.name)
                                    .putFloat(PREF_THRESHOLD, newThreshold)
                                    .apply()
                                settingsOpen = false
                            },
                        )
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

    private companion object {
        const val SETTINGS_PREFERENCES = "ravyx_detector_settings"
        const val PREF_MODEL = "model"
        const val PREF_THRESHOLD = "threshold"
    }
}

@Composable
private fun DetectionSettingsDialog(
    selectedModel: DetectorModel,
    threshold: Float,
    onDismiss: () -> Unit,
    onSave: (DetectorModel, Float) -> Unit,
) {
    var editedModel by remember(selectedModel) { mutableStateOf(selectedModel) }
    var editedThreshold by remember(threshold) { mutableFloatStateOf(threshold) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Detection settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Model", style = MaterialTheme.typography.titleSmall)
                DetectorModel.values().forEach { model ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { editedModel = model }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = editedModel == model, onClick = { editedModel = model })
                        Column(Modifier.padding(start = 6.dp)) {
                            Text(model.displayName, style = MaterialTheme.typography.bodyLarge)
                            Text(model.description, color = Color(0xFFABBDCD), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("Minimum confidence: ${(editedThreshold * 100).toInt()}%", style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = editedThreshold,
                    onValueChange = { editedThreshold = it },
                    valueRange = DetectionSettings.MIN_THRESHOLD..DetectionSettings.MAX_THRESHOLD,
                    steps = 11,
                )
                Text(
                    "Lower values show more detections; higher values hide less certain results.",
                    color = Color(0xFFABBDCD),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(editedModel, editedThreshold) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun StatusCard(message: String) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF122034))) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Camera access required", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(message, color = Color(0xFFABBDCD))
        }
    }
}
