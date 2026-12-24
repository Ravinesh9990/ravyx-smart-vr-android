package com.ravyx.smartvr

import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun CameraPanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var cameraReady by remember { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xFF111C19))) {
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
            PreviewView(ctx).also { view ->
                view.scaleType = PreviewView.ScaleType.FILL_CENTER
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    runCatching {
                        val provider = future.get()
                        provider.unbindAll()
                        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) })
                        cameraReady = true
                    }
                }, ContextCompat.getMainExecutor(ctx))
            }
        })
        Column(Modifier.align(Alignment.TopStart).padding(14.dp)) {
            AssistChip(onClick = {}, label = { Text(if (cameraReady) "CAMERA READY" else "STARTING CAMERA") })
        }
        Text("Detection model not installed", Modifier.align(Alignment.BottomCenter).padding(14.dp).background(Color(0xDD0A1110), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp), color = Color.White, style = MaterialTheme.typography.bodySmall)
    }
}
