package com.ravyx.smartvr

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.*

private data class RangeHud(
    val score: Int = 0, val ammo: Int = 6, val wave: Int = 1, val escaped: Int = 0,
    val paused: Boolean = false, val reloading: Boolean = false,
    val hint: String = "Point to aim • pinch to fire",
)

@Composable
internal fun TrainingRangeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val range = remember(context) { TrainingRangeView(context) }
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    var hud by remember { mutableStateOf(RangeHud()) }
    DisposableEffect(range) {
        range.onHud = { hud = it }
        onDispose { range.onHud = null }
    }
    DisposableEffect(range, owner, guideOpen) {
        fun refresh() { range.setActive(!guideOpen && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
        val observer = LifecycleEventObserver { _, _ -> refresh() }
        owner.lifecycle.addObserver(observer)
        refresh()
        onDispose { owner.lifecycle.removeObserver(observer); range.setActive(false) }
    }
    TrackWorldHand(onFrame = { range.updateHand(if (guideOpen) null else it) }, onStatus = { range.trackingStatus = it })
    Box(Modifier.fillMaxSize().background(Color(0xFF101C24))) {
        AndroidView(factory = { range }, modifier = Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                FilledTonalButton(onClick = onBack) { Text("Spaces") }
                TextButton(onClick = { guideOpen = true }) { Text("Gesture guide") }
            }
            Surface(color = Color(0xDD10232D), shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("SENTINEL RANGE  /  WAVE ${hud.wave}", style = MaterialTheme.typography.labelMedium, color = Color(0xFF74E8DA))
                    Text("Score ${hud.score}    •    ${hud.ammo} / 6    •    Passed ${hud.escaped}", style = MaterialTheme.typography.titleMedium)
                }
            }
            Surface(color = Color(0xDD10232D), shape = MaterialTheme.shapes.medium) {
                Text(if (hud.paused) "PAUSED • hold a fist or tap Resume" else hud.hint, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = { range.fire() }, enabled = !hud.paused && !hud.reloading && hud.ammo > 0) { Text("Fire") }
                TextButton(onClick = { range.reload() }, enabled = !hud.paused && !hud.reloading && hud.ammo < 6) { Text("Reload") }
                TextButton(onClick = { range.togglePause() }) { Text(if (hud.paused) "Resume" else "Pause") }
                TextButton(onClick = { range.reset() }) { Text("Reset") }
            }
        }
        if (guideOpen) GestureGuideDialog(training = true, onDismiss = { guideOpen = false })
    }
}

private class TrainingRangeView(context: Context) : View(context) {
    private val game = RangeSimulation()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val weapon = RangeWeaponPainter()
    private var background: Shader? = null
    private var active = false
    private var previousFrame = 0L
    private var handSeen = 0L
    private var lastHud = 0L
    private var aim = RangePoint(.5f,.5f)
    private var armed = false
    private var pose = ""
    private var poseSince = 0L
    private var poseConsumed = false
    private var downX = 0f
    private var downY = 0f
    private var dragged = false
    var trackingStatus = "Raise a hand in front of the rear camera • or tap a bot"
    var onHud: ((RangeHud) -> Unit)? = null

    fun setActive(enabled: Boolean) {
        active = enabled
        previousFrame = 0L
        clearGesture()
        if (enabled) postInvalidateOnAnimation()
    }
    override fun onDetachedFromWindow() { setActive(false); super.onDetachedFromWindow() }

    private fun clearGesture() {
        armed = false
        pose = ""
        poseConsumed = false
        handSeen = 0L
    }
    fun updateHand(hand: TrackedHand?) {
        if (!active || hand == null) {
            clearGesture()
            return
        }
        handSeen = SystemClock.elapsedRealtime()
        val points = hand.joints
        val finger = points[8]
        aim = RangePoint(aim.x + (finger.x.coerceIn(.05f,.95f) - aim.x) * .45f,
            aim.y + (finger.y.coerceIn(.2f,.8f) - aim.y) * .45f)
        fun extended(tip: Int, joint: Int): Boolean {
            fun radius(i: Int) = hypot(points[i].x-points[0].x, points[i].y-points[0].y)
            return radius(tip) > radius(joint)*1.25f
        }
        val fingers = listOf(extended(8,6),extended(12,10),extended(16,14),extended(20,18))
        val next = when {
            fingers.all { !it } && hand.pinchRatio > .4f -> "fist"
            fingers.all { it } && hand.pinchRatio > .55f -> "palm"
            else -> ""
        }
        if (pose != next) {
            pose = next
            poseSince = handSeen
            poseConsumed = false
        }
        if (!poseConsumed && pose == "fist" && handSeen-poseSince >= 900L) {
            togglePause()
            poseConsumed = true
        }
        if (!poseConsumed && pose == "palm" && handSeen-poseSince >= 650L && !game.paused) {
            reload()
            poseConsumed = true
        }
        if (game.paused || game.reloading || pose.isNotEmpty()) {
            armed = false
        } else if (hand.pinchRatio > .55f) {
            armed = true
        } else if (armed && hand.pinchRatio < .30f) {
            fire()
            armed = false
        }
    }
    fun fire() {
        if (active) game.fire(aim)
        postInvalidateOnAnimation()
    }
    fun reload() {
        if (active) game.reload()
        armed = false
        postInvalidateOnAnimation()
    }
    fun togglePause() {
        game.paused = !game.paused
        armed = false
        previousFrame = 0L
        postInvalidateOnAnimation()
    }
    fun reset() {
        game.reset()
        clearGesture()
        postInvalidateOnAnimation()
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!active) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX=event.x; downY=event.y; dragged=false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                if (hypot(event.x-downX,event.y-downY) > 12*resources.displayMetrics.density) dragged=true
            }
            MotionEvent.ACTION_UP -> {
                aim=RangePoint((event.x/width).coerceIn(0f,1f),(event.y/height).coerceIn(0f,1f))
                if (!dragged) { performClick(); fire() }
                parent?.requestDisallowInterceptTouchEvent(false)
            }
            MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        if (event.actionMasked != MotionEvent.ACTION_CANCEL) {
            aim=RangePoint((event.x/width).coerceIn(0f,1f),(event.y/height).coerceIn(0f,1f))
        }
        return true
    }
    override fun performClick(): Boolean { super.performClick(); return true }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) {
        background=LinearGradient(0f,0f,0f,h.toFloat(),0xff203945.toInt(),0xff091218.toInt(),Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        val now=SystemClock.elapsedRealtime()
        if (active) {
            if (previousFrame != 0L) game.advance(now-previousFrame)
            previousFrame=now
        }
        if (handSeen != 0L && now-handSeen > 300L) clearGesture()
        drawRoom(canvas)
        game.bots.sortedByDescending { it.distance }.forEach { drawBot(canvas,it) }
        drawPulses(canvas)
        val recoil=(1f-(game.time-game.lastShot)/180f).coerceIn(0f,1f)
        weapon.draw(canvas,width,height,aim,game.reloadProgress,recoil)
        drawReticle(canvas,now)
        if (game.paused) {
            paint.color=0x66101c24
            canvas.drawRect(0f,0f,width.toFloat(),height.toFloat(),paint)
        }
        if (now-lastHud >= 100L) {
            lastHud=now
            val hint=when {
                game.reloading -> "Reloading… magazine out → insert → slide"
                pose=="palm" && game.ammo==6 -> "Magazine full • point, then pinch to fire"
                pose=="palm" -> "Hold palm open to reload"
                pose=="fist" -> "Hold fist to ${if (game.paused) "resume" else "pause"}"
                game.ammo==0 -> "Empty • open palm to reload"
                handSeen==0L -> trackingStatus
                else -> "Aim with index • pinch to fire • palm to reload"
            }
            onHud?.invoke(RangeHud(game.score,game.ammo,game.wave,game.escaped,game.paused,game.reloading,hint))
        }
        if (active) postInvalidateOnAnimation()
    }

    private fun drawRoom(canvas: Canvas) {
        val w=width.toFloat(); val h=height.toFloat()
        paint.shader=background
        canvas.drawRect(0f,0f,w,h,paint)
        paint.shader=null
        // Perspective wall panels, overhead lights and floor lanes.
        paint.color=0xff14232c.toInt()
        canvas.drawRect(w*.18f,h*.28f,w*.82f,h*.5f,paint)
        paint.color=0xff3c5963.toInt()
        paint.strokeWidth=2f*resources.displayMetrics.density
        for (i in 0..8) {
            val x=w*(i/8f)
            canvas.drawLine(w*.5f+(x-w*.5f)*.35f,h*.5f,x,h,paint)
        }
        for (i in 0..8) {
            val t=i/8f
            val y=h*(.5f+.5f*t*t)
            canvas.drawLine(0f,y,w,y,paint)
        }
        paint.color=0xff6cdbcf.toInt()
        for (i in 0..3) {
            val t=i/4f
            val y=h*(.1f+.25f*t)
            val half=w*(.42f-.25f*t)
            canvas.drawRoundRect(w*.5f-half,y,w*.5f+half,y+4*resources.displayMetrics.density,3f,3f,paint)
        }
        paint.color=0xff37535e.toInt()
        canvas.drawRect(w*.18f,h*.28f,w*.2f,h*.5f,paint)
        canvas.drawRect(w*.8f,h*.28f,w*.82f,h*.5f,paint)
        paint.color=0xff8caeb4.toInt()
        paint.textSize=12*resources.displayMetrics.density
        paint.textAlign=Paint.Align.CENTER
        canvas.drawText("S E N T I N E L   /   T R A I N I N G",w*.5f,h*.4f,paint)
        paint.textAlign=Paint.Align.LEFT
    }

    private fun drawBot(canvas: Canvas,bot: RangeBot) {
        val bounds=game.bounds(bot)
        val x=bounds.x*width; val bottom=bounds.bottom*height
        val scale=bounds.height*height/200f
        val fall=if(bot.defeatedAt<0L) 0f else ((game.time-bot.defeatedAt)/700f).coerceIn(0f,1f)
        paint.color=0x5510181c
        canvas.drawOval(x-42*scale,bottom-8*scale,x+42*scale,bottom+8*scale,paint)
        canvas.save()
        canvas.translate(x,bottom)
        canvas.scale(scale,scale)
        canvas.rotate(fall*85f)
        canvas.saveLayerAlpha(-100f,-220f,160f,40f,((1f-fall)*255).toInt())
        val step=sin(game.time/220.0+bot.id*2).toFloat()*14f*(1f-fall)
        fun limb(x1: Float,y1: Float,x2: Float,y2: Float,color: Int,stroke: Float) {
            paint.color=color; paint.strokeWidth=stroke; paint.strokeCap=Paint.Cap.ROUND
            canvas.drawLine(x1,y1,x2,y2,paint)
        }
        // Separate thighs/shins and swinging arms communicate a walking gait.
        limb(-16f,-83f,-20f-step*.5f,-45f,0xff526d7a.toInt(),19f)
        limb(-20f-step*.5f,-45f,-24f+step, -9f,0xff344c5b.toInt(),16f)
        limb(16f,-83f,20f+step*.5f,-45f,0xff526d7a.toInt(),19f)
        limb(20f+step*.5f,-45f,24f-step,-9f,0xff344c5b.toInt(),16f)
        limb(-24f+step,-5f,-12f+step,-5f,0xff13232d.toInt(),12f)
        limb(24f-step,-5f,36f-step,-5f,0xff13232d.toInt(),12f)
        limb(-36f,-143f,-50f,-109f+step*.5f,0xff7d949f.toInt(),15f)
        limb(-50f,-109f+step*.5f,-40f,-76f+step,0xff425d6b.toInt(),12f)
        limb(36f,-143f,50f,-109f-step*.5f,0xff7d949f.toInt(),15f)
        limb(50f,-109f-step*.5f,40f,-76f-step,0xff425d6b.toInt(),12f)
        paint.strokeCap=Paint.Cap.BUTT
        paint.color=0xff91a9b2.toInt()
        canvas.drawRoundRect(-33f,-155f,33f,-90f,12f,12f,paint)
        paint.color=0xff304957.toInt()
        canvas.drawRoundRect(-24f,-143f,24f,-105f,8f,8f,paint)
        paint.color=if(fall>0) 0xffffca76.toInt() else 0xff69f3db.toInt()
        canvas.drawCircle(0f,-126f,10f,paint)
        paint.color=0xff516c79.toInt()
        canvas.drawRoundRect(-22f,-201f,22f,-160f,12f,12f,paint)
        paint.color=0xff0e2731.toInt()
        canvas.drawRoundRect(-18f,-190f,18f,-177f,4f,4f,paint)
        paint.color=0xff8ffff0.toInt()
        canvas.drawRect(-13f,-187f,13f,-183f,paint)
        canvas.restore()
        canvas.restore()
    }

    private fun drawPulses(canvas: Canvas) {
        game.pulses.forEach { pulse ->
            val t=((game.time-pulse.launchedAt)/RangeSimulation.FLIGHT_MS.toFloat()).coerceIn(0f,1f)
            val tail=(t-.16f).coerceAtLeast(0f)
            fun x(p: Float)=(pulse.origin.x+(pulse.destination.x-pulse.origin.x)*p)*width
            fun y(p: Float)=(pulse.origin.y+(pulse.destination.y-pulse.origin.y)*p)*height
            paint.strokeCap=Paint.Cap.ROUND
            paint.color=0x446cf9df; paint.strokeWidth=12*resources.displayMetrics.density
            canvas.drawLine(x(tail),y(tail),x(t),y(t),paint)
            paint.color=0xff60f5dd.toInt(); paint.strokeWidth=4*resources.displayMetrics.density
            canvas.drawLine(x(tail),y(tail),x(t),y(t),paint)
            paint.color=android.graphics.Color.WHITE; paint.strokeWidth=1.5f*resources.displayMetrics.density
            canvas.drawLine(x(tail),y(tail),x(t),y(t),paint)
            canvas.drawCircle(x(t),y(t),3*resources.displayMetrics.density,paint)
        }
        paint.strokeCap=Paint.Cap.BUTT
        game.impacts.forEach { impact ->
            val t=((game.time-impact.startedAt)/650f).coerceIn(0f,1f)
            val x=impact.point.x*width; val y=impact.point.y*height
            paint.color=if(impact.hit) 0xffffd285.toInt() else 0xff71cfc9.toInt()
            paint.alpha=((1f-t)*255).toInt()
            paint.style=Paint.Style.STROKE; paint.strokeWidth=2*resources.displayMetrics.density
            val radius=(8+32*t)*resources.displayMetrics.density
            canvas.drawCircle(x,y,radius,paint)
            for(i in 0..7) {
                val a=i*PI/4
                canvas.drawLine(x+(cos(a)*radius).toFloat(),y+(sin(a)*radius).toFloat(),
                    x+(cos(a)*radius*1.3).toFloat(),y+(sin(a)*radius*1.3).toFloat(),paint)
            }
            paint.style=Paint.Style.FILL
            if(impact.hit) {
                paint.textAlign=Paint.Align.CENTER; paint.textSize=16*resources.displayMetrics.density
                canvas.drawText("+100",x,y-radius-10,paint)
                paint.textAlign=Paint.Align.LEFT
            }
            paint.alpha=255
        }
    }

    private fun drawReticle(canvas: Canvas,now: Long) {
        val unit=resources.displayMetrics.density
        val x=aim.x*width; val y=aim.y*height
        val hover=game.bots.any { it.defeatedAt<0L && game.bounds(it).contains(aim) }
        val pulse=1f+sin(game.time/170.0).toFloat()*.08f
        paint.style=Paint.Style.STROKE; paint.strokeWidth=1.5f*unit
        paint.color=if(hover) 0xffffd285.toInt() else 0xff84e4d9.toInt()
        canvas.drawCircle(x,y,(if(hover) 15f*pulse else 11f)*unit,paint)
        canvas.drawLine(x-20*unit,y,x-14*unit,y,paint)
        canvas.drawLine(x+14*unit,y,x+20*unit,y,paint)
        canvas.drawLine(x,y-20*unit,x,y-14*unit,paint)
        canvas.drawLine(x,y+14*unit,x,y+20*unit,paint)
        val holding=!poseConsumed && (pose=="fist" || (pose=="palm" && game.ammo<6 && !game.reloading && !game.paused))
        if (holding || game.reloading) {
            val progress=if(game.reloading) game.reloadProgress else ((now-poseSince)/(if(pose=="fist") 900f else 650f)).coerceIn(0f,1f)
            val cx=width*.5f; val cy=height*.64f; val radius=19*unit
            paint.color=0x884d6b76.toInt(); paint.strokeWidth=3*unit
            canvas.drawCircle(cx,cy,radius,paint)
            paint.color=0xff80f5db.toInt()
            canvas.drawArc(cx-radius,cy-radius,cx+radius,cy+radius,-90f,360f*progress,false,paint)
            paint.style=Paint.Style.FILL; paint.textSize=11*unit; paint.textAlign=Paint.Align.CENTER
            val label=if(game.reloading) "RELOADING" else if(pose=="fist") { if(game.paused) "HOLD TO RESUME" else "HOLD TO PAUSE" } else "HOLD TO RELOAD"
            canvas.drawText(label,cx,cy+radius+18*unit,paint)
            paint.textAlign=Paint.Align.LEFT
        }
        paint.style=Paint.Style.FILL
    }
}
