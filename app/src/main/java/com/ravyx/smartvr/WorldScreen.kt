package com.ravyx.smartvr

import android.content.Context
import android.graphics.*
import android.hardware.*
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.*
import kotlin.random.Random

@Composable
fun WorldScreen(page: String, onEnter: (String) -> Unit, onBack: () -> Unit) {
    if (page == "gallery") {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TextButton(onClick = onBack) { Text("Back to camera") }
            Text("Choose your space", style = MaterialTheme.typography.headlineLarge)
            Text("Explore the planets, train your gestures, or survive a haunted house.", color = Color(0xFFABBDCD))
            SpaceCard("Orbital Observatory", "EXPLORATION", "Planets, stars and a luminous observation deck. Turn your phone or drag to look around; point and pinch to select a planet.",
                listOf(Color(0xFF163857), Color(0xFF30234B))) { onEnter("observatory") }
            SpaceCard("Sentinel Range", "GESTURE TRAINING", "An illuminated indoor arena with approaching training bots. Aim, fire light pulses and reload with your hand.",
                listOf(Color(0xFF1D4544), Color(0xFF182E3B))) { onEnter("range") }
            SpaceCard("The Hollow House", "HORROR JOURNEY", "A haunted house, a pursuing ghost and timed hand-gesture challenges. Includes sudden scares and sound. Complete the tasks to escape.",
                listOf(Color(0xFF3A202E), Color(0xFF141D29))) { onEnter("haunted") }
        }
        return
    }
    if (page == "haunted") {
        HauntedHouseScreen(onBack)
        return
    }
    if (page == "range") {
        TrainingRangeScreen(onBack)
        return
    }
    val context = LocalContext.current
    val scene = remember(context) { Observatory(context) }
    val owner = LocalLifecycleOwner.current
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(owner, scene, guideOpen) {
        fun refresh() {
            if (!guideOpen && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) scene.start()
            else { scene.stop(); scene.updateHand(null) }
        }
        val observer = LifecycleEventObserver { _, _ -> refresh() }
        owner.lifecycle.addObserver(observer)
        refresh()
        onDispose { owner.lifecycle.removeObserver(observer); scene.stop() }
    }
    var status by remember { mutableStateOf("Raise one hand in front of the rear camera") }
    TrackWorldHand(onFrame = { hand ->
        scene.updateHand(if (guideOpen) null else hand)
        status = when {
            hand == null -> "No hand detected • show wrist and fingertips to rear camera"
            hand.pinchRatio < .30f -> "Pinch detected • release before selecting again"
            else -> "Hand tracked • outline follows 21 joints • pinch to select"
        }
    }, onStatus = { status = it })
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { scene }, modifier = Modifier.fillMaxSize())
        FilledTonalButton(onClick = onBack, modifier = Modifier.safeDrawingPadding().align(Alignment.TopStart).padding(12.dp)) { Text("Spaces") }
        TextButton(onClick = { guideOpen = true }, modifier = Modifier.safeDrawingPadding().align(Alignment.TopEnd).padding(12.dp)) { Text("Gesture guide") }
        Text(status, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(16.dp), color = Color.White)
        if (guideOpen) GestureGuideDialog(training = false, onDismiss = { guideOpen = false })
    }
}

@Composable
private fun SpaceCard(title: String, label: String, description: String, colors: List<Color>, onClick: () -> Unit) {
    Card(onClick = onClick) {
        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(colors)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(description)
            Text("Enter space →", color = MaterialTheme.colorScheme.primary)
        }
    }
}

private data class Orb(val x: Float, val y: Float, val z: Float, val radius: Float, val tint: Int)

private class Observatory(context: Context) : View(context), SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val sensor = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        ?: manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val basis = FloatArray(9)
    private val raw = FloatArray(9)
    private var oriented = false
    private var yaw = 0.0
    private var pitch = 0.0
    private var lastX = 0f
    private var lastY = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var hand: TrackedHand? = null
    private val handOutline = HandOutlinePainter()
    private var handUpdatedAt = 0L
    private var armed = false
    private var selectOnDraw = false
    private var selected: Orb? = null

    fun updateHand(frame: TrackedHand?) {
        hand = frame
        handUpdatedAt = android.os.SystemClock.elapsedRealtime()
        if (frame == null) {
            armed = false
            selectOnDraw = false
        } else if (frame.pinchRatio > .55f) {
            armed = true
        } else if (armed && frame.pinchRatio < .30f) {
            selectOnDraw = true
            armed = false
        }
        postInvalidateOnAnimation()
    }

    private val stars = buildList {
        val random = Random(31)
        repeat(420) {
            val angle = random.nextDouble() * 2 * PI
            val h = random.nextDouble(-0.9, 1.0)
            val r = 90 * sqrt(1 - h*h)
            add(Orb((r*cos(angle)).toFloat(), (r*sin(angle)).toFloat(), (90*h).toFloat(), random.nextFloat()*.12f+.04f, 0xffbfdaf2.toInt()))
        }
    }
    private val planets = List(12) { i ->
        val angle = i * PI / 6
        Orb((15*cos(angle)).toFloat(), (15*sin(angle)).toFloat(), (i%4-1)*2f,
            .65f + (i%3)*.45f, listOf(0xff64dbea,0xff9284ee,0xffe1ae82)[i%3].toInt())
    }
    fun start() { keepScreenOn=true; sensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) } }
    fun stop() { keepScreenOn=false; manager.unregisterListener(this) }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(raw, event.values)
        val rotation = display?.rotation ?: Surface.ROTATION_0
        val x = when(rotation) { 1 -> SensorManager.AXIS_Y; 2 -> SensorManager.AXIS_MINUS_X; 3 -> SensorManager.AXIS_MINUS_Y; else -> SensorManager.AXIS_X }
        val y = when(rotation) { 1 -> SensorManager.AXIS_MINUS_X; 2 -> SensorManager.AXIS_MINUS_Y; 3 -> SensorManager.AXIS_X; else -> SensorManager.AXIS_Y }
        oriented = SensorManager.remapCoordinateSystem(raw, x, y, basis)
        postInvalidateOnAnimation()
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_MOVE) {
            yaw += (event.x-lastX)/width.coerceAtLeast(1)*2.5
            pitch = (pitch + (event.y-lastY)/height.coerceAtLeast(1)*2.5).coerceIn(-1.5,1.5)
            postInvalidateOnAnimation()
        }
        lastX = event.x
        lastY = event.y
        return true
    }
    private var px = 0f
    private var py = 0f
    private var zoom = 0f
    private var cy = 1f
    private var sy = 0f
    private var cp = 1f
    private var sp = 0f
    private fun project(x: Float,y: Float,z: Float): Boolean {
        val right = if (oriented) basis[0]*x+basis[3]*y+basis[6]*z else x
        val up = if (oriented) basis[1]*x+basis[4]*y+basis[7]*z else z
        val ahead = if (oriented) -(basis[2]*x+basis[5]*y+basis[8]*z) else y
        val depth = ahead*cy-right*sy
        val forward = depth*cp+up*sp
        if (forward < .15f) return false
        zoom = min(width,height)*.85f/forward
        px = width*.5f+(right*cy+ahead*sy)*zoom
        py = height*.5f-(up*cp-depth*sp)*zoom
        return true
    }
    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xff091323.toInt())
        cy=cos(yaw).toFloat(); sy=sin(yaw).toFloat(); cp=cos(pitch).toFloat(); sp=sin(pitch).toFloat()
        for (star in stars) if (project(star.x,star.y,star.z)) {
            paint.color=star.tint
            canvas.drawCircle(px,py,max(1f,star.radius*zoom),paint)
        }
        paint.color=0xff26536c.toInt()
        paint.strokeWidth=resources.displayMetrics.density
        for (a in -8..8) for (b in -8..8) {
            val x=a*2f; val y=b*2f
            if (!project(x,y,-2f)) continue
            val startX=px; val startY=py
            if (project(x+2,y,-2f)) canvas.drawLine(startX,startY,px,py,paint)
            if (project(x,y+2,-2f)) canvas.drawLine(startX,startY,px,py,paint)
        }
        val visibleHand = hand?.takeIf { android.os.SystemClock.elapsedRealtime()-handUpdatedAt < 350L }
        val finger = visibleHand?.joints?.get(8)
        var target: Orb? = null
        var nearest = Float.MAX_VALUE
        if (finger != null) for (orb in planets) {
            if (!project(orb.x,orb.y,orb.z)) continue
            val distance = hypot(px-finger.x*width, py-finger.y*height)
            if (distance <= orb.radius*zoom+8*resources.displayMetrics.density && distance < nearest) {
                target = orb
                nearest = distance
            }
        }
        if (selectOnDraw && target != null) selected = if (selected == target) null else target
        selectOnDraw = false
        for (orb in planets) if (project(orb.x,orb.y,orb.z)) {
            val r=orb.radius*zoom
            if (orb == target || orb == selected) {
                paint.color = if (orb == selected) 0xffca9cff.toInt() else 0xff67edfa.toInt()
                canvas.drawCircle(px,py,r+4*resources.displayMetrics.density,paint)
            }
            paint.color=orb.tint
            canvas.drawCircle(px,py,r,paint)
            paint.color=0x66332966
            canvas.drawArc(px-r,py-r,px+r,py+r,315f,180f,false,paint)
        }
        visibleHand?.let { handOutline.draw(canvas,it,width,height,resources.displayMetrics.density) }
    }
}
