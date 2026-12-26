package com.ravyx.smartvr

import android.graphics.Paint
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

@Composable
internal fun GestureGuideDialog(training: Boolean, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) { GestureGuideContent(training, onDismiss) }
}

@Composable
internal fun GestureGuideContent(training: Boolean, onDismiss: () -> Unit) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = Color(0xFF132631)) {
            Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).padding(20.dp)) {
                Text(if(training) "Range gestures" else "Explore with your hand", style = MaterialTheme.typography.headlineSmall)
                Text("Face your palm toward the rear camera. Keep your wrist and all fingertips visible.",
                    Modifier.padding(top = 8.dp, bottom = 12.dp), style = MaterialTheme.typography.bodySmall, color = Color(0xFFB8CBD3))
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GestureCard("aim", "Point to aim", "Extend your index finger. Move the fingertip to steer the reticle. Gold means a training bot is in your sights.",
                        if(training) null else "Point at a planet to highlight it.")
                    GestureCard("pinch", if(training) "Pinch to fire" else "Pinch to select",
                        if(training) "Touch thumb to index once to send a light pulse. Open the pinch fully before each shot. Hits register when the pulse arrives."
                        else "Touch thumb to index to select a highlighted planet. Open the pinch before selecting again.")
                    if(training) {
                        GestureCard("palm", "Open palm → reload", "Spread all four fingers and hold for 0.65 seconds. The small circle fills before reload begins. Closing your hand early cancels the countdown. Ammo returns after the magazine animation.")
                        GestureCard("fist", "Fist → pause / resume", "Curl your fingers into a fist and hold for 0.9 seconds. Release the pose before repeating. The world and projectiles freeze while paused.")
                        GestureCard("touch", "Touch controls also work", "Tap a bot to aim and fire, or drag to aim and use Fire. Reload, Pause and Reset buttons are always available. Bots fall on impact and new ones enter the range.")
                    } else {
                        GestureCard("touch", "Look around", "Turn your phone or drag to explore. Cyan lines follow 21 detected hand joints; gold thumb/index dots and their connecting line show the pinch. The outline turns gold when a pinch is detected. No outline means no hand is currently tracked.")
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End).padding(top = 8.dp)) { Text("Got it") }
            }
        }
}

@Composable
internal fun GestureCard(pose: String, title: String, description: String, alternate: String? = null) {
    Surface(color = Color(0xFF1C3541), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HandIllustration(pose, Modifier.size(92.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            }
            Text(alternate ?: description, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = Color(0xFFCCDCE2))
        }
    }
}

/** Scalable, labelled hand diagrams: bundled vector illustrations, no network assets. */
@Composable
private fun HandIllustration(pose: String, modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "Gesture illustration")
    val progress by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "Hold cue")
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val description = when(pose) {
        "aim" -> "Hand with index finger extended and remaining fingers curled"
        "pinch" -> "Thumb and index fingertip touching, remaining fingers extended"
        "palm" -> "Open hand facing the camera, all fingers spread"
        "fist" -> "Closed hand with four curled fingers and thumb across them"
        else -> "Finger dragging on a phone screen"
    }
    Canvas(modifier.semantics { contentDescription = description }) {
        val c = drawContext.canvas.nativeCanvas
        c.save()
        c.scale(size.width / 100f, size.height / 100f)
        paint.color = 0xff102831.toInt()
        c.drawRoundRect(0f,0f,100f,100f,14f,14f,paint)
        fun segment(x: Float,y: Float,x2: Float,y2: Float,stroke: Float=9f) {
            paint.color=0xffd5ac8b.toInt(); paint.strokeCap=Paint.Cap.ROUND; paint.strokeWidth=stroke
            c.drawLine(x,y,x2,y2,paint)
            paint.color=0xfff2d3b5.toInt(); paint.strokeWidth=2f
            c.drawLine(x-2,y,x2-2,y2,paint)
        }
        fun dot(x: Float,y: Float) {
            paint.color=0xff75f5d8.toInt()
            c.drawCircle(x,y,3f,paint)
            paint.style=Paint.Style.STROKE; paint.strokeWidth=1.2f
            c.drawCircle(x,y,5+progress*5,paint)
            paint.style=Paint.Style.FILL
        }
        if(pose=="touch") {
            paint.color=0xff62828e.toInt()
            c.drawRoundRect(20f,10f,78f,90f,8f,8f,paint)
            paint.color=0xff1a424c.toInt()
            c.drawRoundRect(25f,17f,73f,80f,4f,4f,paint)
            segment(63f,92f,50f,56f,13f)
            dot(50f,55f)
            paint.strokeWidth=2f; paint.color=0xff75f5d8.toInt()
            c.drawLine(36f,38f,63f,38f,paint)
            c.drawLine(36f,38f,42f,33f,paint)
            c.drawLine(63f,38f,57f,43f,paint)
        } else {
            segment(48f,94f,48f,75f,22f)
            paint.color=0xffd5ac8b.toInt()
            c.drawRoundRect(29f,45f,72f,83f,13f,13f,paint)
            when(pose) {
                "palm" -> {
                    segment(34f,54f,27f,23f)
                    segment(45f,50f,43f,12f)
                    segment(57f,50f,59f,15f)
                    segment(68f,55f,76f,28f)
                    segment(33f,72f,14f,53f,11f)
                    dot(50f,64f)
                    paint.style=Paint.Style.STROKE; paint.strokeWidth=2f; paint.color=0xff75f5d8.toInt()
                    c.drawArc(33f,48f,67f,82f,-90f,progress*360f,false,paint)
                    paint.style=Paint.Style.FILL
                }
                "aim" -> {
                    segment(36f,54f,34f,13f)
                    segment(48f,53f,49f,66f)
                    segment(59f,54f,59f,68f)
                    segment(69f,57f,68f,70f)
                    segment(30f,73f,25f,54f,11f)
                    dot(34f,13f)
                }
                "pinch" -> {
                    segment(47f,48f,44f,13f)
                    segment(58f,48f,60f,16f)
                    segment(68f,52f,77f,27f)
                    val gap=progress*4
                    segment(34f,52f,22f,40f)
                    segment(22f,40f,15f,51f)
                    segment(32f,72f,14f,55f+gap,11f)
                    dot(15f,53f)
                }
                "fist" -> {
                    for(i in 0..3) {
                        val x=34f+i*10f
                        segment(x,48f,x,64f,10f)
                    }
                    segment(29f,71f,58f,69f,12f)
                    paint.style=Paint.Style.STROKE; paint.strokeWidth=2f; paint.color=0xff75f5d8.toInt()
                    c.drawArc(19f,29f,82f,91f,-90f,progress*360,false,paint)
                    paint.style=Paint.Style.FILL
                }
            }
        }
        paint.strokeCap=Paint.Cap.BUTT
        c.restore()
    }
}
