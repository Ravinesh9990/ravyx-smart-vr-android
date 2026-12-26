package com.ravyx.smartvr

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

internal enum class HandPose { NONE, POINT, PINCH, PALM, FIST }

internal fun TrackedHand.pose(): HandPose {
    if (joints.size != 21) return HandPose.NONE
    if (pinchRatio < .3f) return HandPose.PINCH
    fun extended(tip: Int, joint: Int): Boolean {
        fun distance(i: Int) = kotlin.math.hypot(joints[i].x-joints[0].x,joints[i].y-joints[0].y)
        return distance(tip) > distance(joint)*1.25f
    }
    val fingers = listOf(extended(8,6),extended(12,10),extended(16,14),extended(20,18))
    return when {
        fingers.all { it } && pinchRatio > .55f -> HandPose.PALM
        fingers.all { !it } && pinchRatio > .4f -> HandPose.FIST
        else -> HandPose.POINT
    }
}

/** Camera-normalized joint positions match the scene's fingertip selection coordinates. */
internal class HandOutlinePainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val chains = arrayOf(intArrayOf(0,1,2,3,4),intArrayOf(0,5,6,7,8),
        intArrayOf(5,9,10,11,12),intArrayOf(9,13,14,15,16),intArrayOf(13,17,18,19,20),intArrayOf(17,0))

    fun draw(canvas: Canvas, hand: TrackedHand, width: Int, height: Int, density: Float, labels: Boolean = true) {
        if (hand.joints.size != 21) return
        val pinched = hand.pinchRatio < .30f
        val color = if (pinched) 0xffffce85.toInt() else 0xff67edfa.toInt()
        fun x(i: Int) = hand.joints[i].x*width
        fun y(i: Int) = hand.joints[i].y*height
        path.rewind()
        path.moveTo(x(0),y(0))
        for(i in intArrayOf(1,2,5,9,13,17)) path.lineTo(x(i),y(i))
        path.close()
        paint.style = Paint.Style.FILL
        paint.color = if(pinched) 0x22ffce85 else 0x2267edfa
        canvas.drawPath(path,paint)
        paint.color=color
        paint.strokeCap=Paint.Cap.ROUND
        paint.strokeWidth=2*density
        for(chain in chains) for(index in 0 until chain.size-1) {
            canvas.drawLine(x(chain[index]),y(chain[index]),x(chain[index+1]),y(chain[index+1]),paint)
        }
        for(i in hand.joints.indices) {
            paint.color=if(i==8 || i==4) 0xffffe7b3.toInt() else color
            canvas.drawCircle(x(i),y(i),if(i%4==0 && i>0) 4*density else 2.5f*density,paint)
        }
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=1.5f*density
        canvas.drawLine(x(4),y(4),x(8),y(8),paint)
        canvas.drawCircle(x(8),y(8),12*density,paint)
        paint.style=Paint.Style.FILL
        paint.strokeCap=Paint.Cap.BUTT
        if(labels) {
            val label=if(pinched) "PINCH • SELECT" else "HAND TRACKED • 21 JOINTS"
            paint.textSize=11*density
            paint.color=0xee0d202c.toInt()
            val textWidth=paint.measureText(label)
            val left=(x(0)-textWidth/2).coerceIn(8*density,(width-textWidth-16*density).coerceAtLeast(8*density))
            val top=(y(0)+20*density).coerceIn(80*density,(height-110*density).coerceAtLeast(80*density))
            canvas.drawRoundRect(left-6*density,top-15*density,left+textWidth+6*density,top+5*density,5*density,5*density,paint)
            paint.color=color
            canvas.drawText(label,left,top,paint)
        }
    }
}
