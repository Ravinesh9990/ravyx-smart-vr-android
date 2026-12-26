package com.ravyx.smartvr

import android.content.Context
import android.graphics.Canvas
import android.hardware.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.*

private data class HauntHud(
    val phase: HauntPhase=HauntPhase.READY, val title: String="The Hollow House",
    val instruction: String="", val remaining: Long=0, val progress: Float=0f,
    val tracking: String="Raise a hand in front of the rear camera",
    val age: Long=0,
)

@Composable
internal fun HauntedHouseScreen(onBack: () -> Unit) {
    val context=LocalContext.current
    val journey=rememberSaveable(saver=listSaver<HauntSimulation,Any>(save={it.saveState()},restore={HauntSimulation().apply {restoreState(it)}})) {HauntSimulation()}
    val scene=remember(context,journey) { HauntedHouseView(context,journey) }
    val owner=LocalLifecycleOwner.current
    var hud by remember { mutableStateOf(HauntHud()) }
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var muted by rememberSaveable { mutableStateOf(false) }
    var stereo by rememberSaveable { mutableStateOf(false) }
    var touchAssist by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(scene) {
        scene.onHud={ hud=it }
        onDispose { scene.onHud=null; scene.release() }
    }
    DisposableEffect(owner,scene,guideOpen,paused) {
        fun refresh() { scene.setActive(!guideOpen && !paused && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
        val observer=LifecycleEventObserver { _,_->refresh() }
        owner.lifecycle.addObserver(observer)
        refresh()
        onDispose { owner.lifecycle.removeObserver(observer); scene.setActive(false) }
    }
    SideEffect { scene.setOptions(muted,stereo,touchAssist) }
    TrackWorldHand(onFrame={ scene.updateHand(it) },onStatus={ scene.trackingStatus=it })
    Box(Modifier.fillMaxSize()) {
        AndroidView(factory={scene},modifier=Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().safeDrawingPadding().padding(10.dp)) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                FilledTonalButton(onClick=onBack) { Text("Spaces") }
                TextButton(onClick={ paused=!paused }) { Text(if(paused) "Resume" else "Pause") }
                TextButton(onClick={ muted=!muted }) { Text(if(muted) "Sound off" else "Sound on") }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton(onClick={ guideOpen=true }) { Text("Guide") }
                TextButton(onClick={scene.recenter()}) { Text("Center view") }
                TextButton(onClick={stereo=!stereo}) { Text(if(stereo) "Single view" else "VR view") }
            }
        }
        if(hud.phase==HauntPhase.READY || hud.phase==HauntPhase.SAFE || (hud.phase==HauntPhase.DEAD && hud.age>=1200L)) {
            Surface(Modifier.align(Alignment.Center).padding(24.dp).widthIn(max=480.dp),
                color=Color(0xF018202B),shape=MaterialTheme.shapes.extraLarge) {
                Column(Modifier.heightIn(max=560.dp).verticalScroll(rememberScrollState()).padding(24.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    Text(hud.title,style=MaterialTheme.typography.headlineMedium)
                    Text(hud.instruction.ifEmpty { "Find the key. Avoid its gaze. Hide, run and seal the door." })
                    if(hud.phase==HauntPhase.READY) {
                        Text("Includes sudden ghost scares and ominous sound. Movement follows the journey; turn your phone or head to look around. You can pause or leave at any time.",style=MaterialTheme.typography.bodySmall,color=Color(0xFFBEC7D2))
                        Text("Timed tasks: pinch → look away → fist → alternate palm / fist → open palm.",style=MaterialTheme.typography.bodySmall)
                        Row(Modifier.toggleable(value=touchAssist,role=Role.Checkbox,onValueChange={touchAssist=it}),verticalAlignment=Alignment.CenterVertically) {
                            Checkbox(checked=touchAssist,onCheckedChange=null)
                            Text("Touch assist",style=MaterialTheme.typography.bodyMedium)
                        }
                        if(touchAssist) Text("Use the pose buttons instead of camera gestures. Look around by dragging.",style=MaterialTheme.typography.bodySmall)
                        Button(onClick={paused=false;scene.begin()}) { Text("Enter the house") }
                        TextButton(onClick={guideOpen=true}) { Text("Learn the gestures first") }
                    } else {
                        Button(onClick={scene.restart();paused=false}) { Text("Try again") }
                        TextButton(onClick=onBack) { Text("Return to spaces") }
                    }
                }
            }
        } else {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Surface(color=Color(0xE618202B),shape=MaterialTheme.shapes.large) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(if(paused) "Journey paused" else hud.title,style=MaterialTheme.typography.titleLarge,color=Color(0xFFFFD6A4))
                        Text(hud.instruction,style=MaterialTheme.typography.bodyMedium)
                        if(hud.remaining>0L) {
                            Text("${(hud.remaining+999)/1000} seconds left",style=MaterialTheme.typography.labelLarge)
                            LinearProgressIndicator(progress={hud.progress},modifier=Modifier.fillMaxWidth())
                        }
                        Text(if(touchAssist) "Touch assist active" else hud.tracking,style=MaterialTheme.typography.bodySmall,color=Color(0xFFB8CBD3))
                    }
                }
                if(touchAssist) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                    OutlinedButton(onClick={scene.assist(HandPose.PINCH)},enabled=!paused) { Text("Pinch") }
                    OutlinedButton(onClick={scene.assist(HandPose.PALM)},enabled=!paused) { Text("Palm") }
                    OutlinedButton(onClick={scene.assist(HandPose.FIST)},enabled=!paused) { Text("Fist") }
                }
            }
        }
        if(guideOpen) HauntGuideDialog { guideOpen=false }
    }
}

@Composable
private fun HauntGuideDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest=onDismiss) {
        Surface(shape=MaterialTheme.shapes.extraLarge,color=Color(0xFF182431)) {
            Column(Modifier.fillMaxWidth().heightIn(max=640.dp).padding(20.dp)) {
                Text("Survive the Hollow House",style=MaterialTheme.typography.headlineSmall)
                Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text("Keep your palm toward the rear camera and your whole hand visible. Each task has its own countdown. The guide and Pause stop the journey.")
                    GestureCard("pinch","Take the key","Touch thumb to index and hold for 0.6 seconds.")
                    GestureCard("touch","Look away","Turn your head / phone at least about 40° left or right and hold for 0.9 seconds. Dragging the view also works. Center view resets the facing direction.")
                    GestureCard("fist","Hide","Close all four fingers into a fist and hold for 1.2 seconds.")
                    GestureCard("palm","Escape the chase","Alternate open palm → closed fist three times. Hold each pose briefly until it registers. The counter shows your next pose.")
                    GestureCard("palm","Seal the exit","Hold an open palm for one second to push the door shut.")
                    Text("Failure: the ghost attacks and the tour ends. Success: you reach the garden. Try again starts a new tour. In VR view, the scene is drawn for both eyes; use a phone headset to look around. Stay in place: physical walking is not tracked.",style=MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick=onDismiss,modifier=Modifier.align(Alignment.End)) { Text("Got it") }
            }
        }
    }
}

private class HauntedHouseView(context: Context,private val game: HauntSimulation) : View(context),SensorEventListener {
    private val renderer=HauntRenderer()
    private val outline=HandOutlinePainter()
    private val sound=HauntAudio(context)
    private val sensors=context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor=sensors.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        ?: sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val raw=FloatArray(9)
    private val matrix=FloatArray(9)
    private val orientation=FloatArray(3)
    private var active=false
    private var released=false
    private var muted=false
    private var stereo=false
    private var touchAssist=false
    private var previous=0L
    private var lastHud=0L
    private var headingOrigin=Float.NaN
    private var pitchOrigin=Float.NaN
    private var sensorYaw=0f
    private var sensorPitch=0f
    private var dragYaw=0f
    private var dragPitch=0f
    private var lastX=0f
    private var lastY=0f
    private var hand: TrackedHand?=null
    private var handAt=0L
    private var assistedPose=HandPose.NONE
    private var assistUntil=0L
    private var audioUnavailable=false
    var trackingStatus="Raise your hand in front of the rear camera"
    var onHud: ((HauntHud)->Unit)?=null

    init { sound.onUnavailable={audioUnavailable=true} }

    fun setActive(enabled: Boolean) {
        if(released) return
        active=enabled
        keepScreenOn=enabled && game.playing
        previous=0L
        hand=null
        game.clearHold()
        assistedPose=HandPose.NONE
        sensors.unregisterListener(this)
        if(enabled) sensor?.let { sensors.registerListener(this,it,SensorManager.SENSOR_DELAY_GAME) }
        updateAudio()
        postInvalidateOnAnimation()
    }
    fun setOptions(isMuted: Boolean,split: Boolean,assist: Boolean) {
        val changed=muted!=isMuted || stereo!=split || touchAssist!=assist
        muted=isMuted;stereo=split;touchAssist=assist
        if(changed) { updateAudio();postInvalidateOnAnimation() }
    }
    fun begin() { game.start(); previous=0; postInvalidateOnAnimation() }
    fun restart() { game.reset();hand=null;previous=0;recenter();updateAudio();postInvalidateOnAnimation() }
    fun recenter() { headingOrigin=Float.NaN; pitchOrigin=Float.NaN; sensorYaw=0f;sensorPitch=0f;dragYaw=0f;dragPitch=0f;postInvalidateOnAnimation() }
    fun assist(pose: HandPose) { if(active && touchAssist) {assistedPose=pose;assistUntil=SystemClock.elapsedRealtime()+1600L} }
    fun updateHand(frame: TrackedHand?) { hand=if(active) frame else null;handAt=SystemClock.elapsedRealtime();postInvalidateOnAnimation() }
    private fun updateAudio() {
        val audible=active && (game.playing || (game.phase==HauntPhase.DEAD && game.age<3000L))
        sound.setState(audible,muted,game.phase)
    }
    fun release() {
        if(released) return
        setActive(false)
        released=true
        sound.release()
    }
    override fun onDetachedFromWindow() { sensors.unregisterListener(this);super.onDetachedFromWindow() }
    override fun onAccuracyChanged(sensor: Sensor?,accuracy: Int)=Unit
    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(raw,event.values)
        val rotation=display?.rotation ?: Surface.ROTATION_0
        val x=when(rotation) {1->SensorManager.AXIS_Y;2->SensorManager.AXIS_MINUS_X;3->SensorManager.AXIS_MINUS_Y;else->SensorManager.AXIS_X}
        val y=when(rotation) {1->SensorManager.AXIS_MINUS_X;2->SensorManager.AXIS_MINUS_Y;3->SensorManager.AXIS_X;else->SensorManager.AXIS_Y}
        if(SensorManager.remapCoordinateSystem(raw,x,y,matrix)) {
            SensorManager.getOrientation(matrix,orientation)
            if(headingOrigin.isNaN()) {headingOrigin=orientation[0];pitchOrigin=orientation[1]}
            sensorYaw=wrap(orientation[0]-headingOrigin)
            sensorPitch=(orientation[1]-pitchOrigin).coerceIn(-.8f,.8f)
            postInvalidateOnAnimation()
        }
    }
    private fun wrap(angle: Float)=atan2(sin(angle),cos(angle))
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if(event.actionMasked==MotionEvent.ACTION_MOVE) {
            dragYaw-=(event.x-lastX)/width.coerceAtLeast(1)*2.8f
            dragPitch=((dragPitch+(event.y-lastY)/height.coerceAtLeast(1)*1.8f)).coerceIn(-.8f,.8f)
            postInvalidateOnAnimation()
        }
        if(event.actionMasked==MotionEvent.ACTION_UP) performClick()
        lastX=event.x;lastY=event.y
        return true
    }
    override fun performClick(): Boolean {super.performClick();return true}
    override fun onDraw(canvas: Canvas) {
        val now=SystemClock.elapsedRealtime()
        val visibleHand=hand?.takeIf {now-handAt<350L}
        val pose=if(touchAssist && now<assistUntil) assistedPose else visibleHand?.pose() ?: HandPose.NONE
        val yaw=wrap(sensorYaw+dragYaw)
        if(active) {
            if(previous!=0L) game.advance(now-previous,pose,abs(yaw)>.68f)
            previous=now
        }
        keepScreenOn=active && game.playing
        renderer.draw(canvas,game,width,height,yaw,sensorPitch+dragPitch,stereo)
        if(visibleHand!=null && game.budget>0) {
            if(stereo) {
                for(eye in 0..1) {
                    canvas.save();canvas.translate(eye*width/2f,0f);canvas.clipRect(0,0,width/2,height)
                    outline.draw(canvas,visibleHand,width/2,height,resources.displayMetrics.density,false)
                    canvas.restore()
                }
            } else outline.draw(canvas,visibleHand,width,height,resources.displayMetrics.density,false)
        }
        updateAudio()
        if(now-lastHud>80L) {
            lastHud=now
            val tracking=when {
                audioUnavailable -> "Sound unavailable • journey can continue muted"
                visibleHand==null -> trackingStatus
                else -> "Hand detected • ${pose.name.lowercase()}"
            }
            onHud?.invoke(HauntHud(game.phase,game.title,game.instruction,if(game.budget>0) game.remaining else 0,game.progress,tracking,game.age))
        }
        if(active && (game.playing || (game.phase==HauntPhase.DEAD && game.age<3200L))) postInvalidateOnAnimation()
    }
}
