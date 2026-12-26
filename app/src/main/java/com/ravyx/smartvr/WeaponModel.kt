package com.ravyx.smartvr

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sin

/** Side-profile pistol with consistent proportions and a single shared muzzle origin. */
internal class RangeWeaponPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private lateinit var canvas: Canvas

    fun draw(canvas: Canvas, width: Int, height: Int, aim: RangePoint, reload: Float, recoil: Float) {
        this.canvas = canvas
        val muzzle = RangeSimulation.muzzle(aim)
        val unit = min(width / 430f, height / 760f) * .82f
        val angle = atan2(muzzle.y * height - aim.y * height, muzzle.x * width - aim.x * width) * 180f / PI.toFloat()
        val tilt = sin(reload * PI).toFloat()
        val magazine = when {
            reload < .15f -> 0f
            reload < .4f -> (reload - .15f) / .25f
            reload < .55f -> 1f
            reload < .8f -> ( .8f - reload) / .25f
            else -> 0f
        }
        canvas.save()
        canvas.translate(muzzle.x * width, muzzle.y * height + tilt * 22f * unit)
        canvas.rotate(angle - recoil * 9f + tilt * 24f)
        canvas.scale(unit, unit)
        val rack = if (reload in .8f..1f) sin((reload-.8f)/.2f*PI).toFloat() else 0f
        canvas.save()
        canvas.translate((recoil + rack) * 14f, 0f)
        // Muzzle at (0,0); rear of slide at (159,0). Grip extends below rear.
        polygon(0xff101820.toInt(), 4f,-19f, 158f,-19f, 170f,-8f, 163f,25f, 101f,29f, 17f,18f)
        metal(9f,-19f,159f,15f,0xffa5b3bd.toInt(),0xff394954.toInt())
        polygon(0xffd4dce1.toInt(), 9f,-19f,150f,-19f,158f,-14f, 15f,-14f)
        polygon(0xff25343e.toInt(), 10f,15f,159f,15f,165f,25f, 22f,25f)
        // Visible barrel and muzzle face.
        metal(-3f,-11f,9f,10f,0xff525f68.toInt(),0xff152029.toInt())
        paint.color = 0xff060b10.toInt()
        canvas.drawRoundRect(-4f,-7f,1f,6f,2f,2f,paint)
        // Rear slide serrations and ejection port.
        for (i in 0..7) line(123f+i*4f,-11f,120f+i*4f,10f,0xff22333e.toInt(),1.6f)
        metal(66f,-10f,103f,6f,0xff16232b.toInt(),0xff6b7e8b.toInt())
        line(68f,-9f,101f,-9f,0xffc6d0d6.toInt(),1f)
        metal(16f,-26f,23f,-19f,0xff142630.toInt(),0xff41545f.toInt())
        metal(145f,-25f,157f,-19f,0xff23303a.toInt(),0xff101b23.toInt())
        canvas.restore()
        // Trigger guard is open, rather than painted as a solid block.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.color = 0xff697a85.toInt()
        canvas.drawRoundRect(76f,23f,124f,60f,12f,12f,paint)
        paint.style = Paint.Style.FILL
        polygon(0xff9aa9b2.toInt(), 107f,23f,113f,25f,110f,44f,102f,49f,98f,46f,104f,41f)
        // Magazine remains behind the polymer grip until it drops clear.
        canvas.save()
        canvas.translate(magazine * 16f, magazine * 103f)
        metal(133f,52f,160f,116f,0xff6c7b84.toInt(),0xff17232b.toInt())
        metal(128f,109f,170f,119f,0xff83929b.toInt(),0xff26343e.toInt())
        canvas.restore()
        polygon(0xff192731.toInt(), 119f,23f,161f,23f,181f,106f,132f,114f,113f,58f)
        polygon(0xff42515b.toInt(), 127f,39f,153f,37f,169f,99f,139f,104f,122f,58f)
        for (row in 0..10) for (column in 0..4) {
            paint.color = 0xff15242e.toInt()
            canvas.drawCircle(128f+column*5f+row*1.2f,49f+row*4.6f,.9f,paint)
        }
        line(134f,110f,177f,103f,0xff8b9ba4.toInt(),2f)
        // Slide reciprocates briefly after firing and at the end of reload.
        if (recoil > 0f || rack > .01f) {
            metal(12f,-13f,35f + (recoil + rack)*15f,9f,0xffb9c8d1.toInt(),0xff40525f.toInt())
        }
        if (recoil > .5f) {
            paint.color = 0xffffe6a2.toInt()
            paint.alpha = (recoil*255).toInt()
            canvas.drawCircle(-8f,0f,10f*recoil,paint)
            paint.alpha = 255
        }
        canvas.restore()
    }

    private fun polygon(color: Int, vararg points: Float) {
        paint.shader = null
        paint.style = Paint.Style.FILL
        paint.color = color
        path.rewind()
        path.moveTo(points[0],points[1])
        for (i in 2 until points.size step 2) path.lineTo(points[i],points[i+1])
        path.close()
        canvas.drawPath(path,paint)
    }
    private fun metal(left: Float, top: Float, right: Float, bottom: Float, light: Int, dark: Int) {
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(left,top,left,bottom,light,dark,Shader.TileMode.CLAMP)
        canvas.drawRoundRect(left,top,right,bottom,3f,3f,paint)
        paint.shader = null
    }
    private fun line(x: Float,y: Float,x2: Float,y2: Float,color: Int,width: Float) {
        paint.color = color
        paint.strokeWidth = width
        canvas.drawLine(x,y,x2,y2,paint)
    }
}
