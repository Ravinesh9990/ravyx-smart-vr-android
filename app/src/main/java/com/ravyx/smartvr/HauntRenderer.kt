package com.ravyx.smartvr

import android.graphics.*
import kotlin.math.*

/** Perspective projection of a small house mesh, with near-plane clipping and stereo eye offsets. */
internal class HauntRenderer {
    private data class V(val x: Float,val y: Float,val z: Float)
    private data class Face(val points: List<V>,val color: Int)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val path=Path()
    private val faces=buildList {
        fun quad(color: Long,vararg xyz: Float) {
            add(Face(xyz.toList().chunked(3).map { V(it[0],it[1],it[2]) },color.toInt()))
        }
        for(i in 0..17) {
            val z=i.toFloat()
            // Individual floor planks, corridor walls and ceiling segments.
            for(plank in 0..7) {
                val x=-2f+plank*.5f
                quad(if((i+plank)%3==0) 0xff3a3029 else 0xff2c2724,
                    x,0f,z,x+.48f,0f,z,x+.48f,0f,z+1f,x,0f,z+1f)
            }
            quad(0xff302d31,-2f,0f,z,-2f,3.2f,z,-2f,3.2f,z+1f,-2f,0f,z+1f)
            quad(0xff353034,2f,0f,z+1f,2f,3.2f,z+1f,2f,3.2f,z,2f,0f,z)
            quad(0xff171a21,-2f,3.2f,z,2f,3.2f,z,2f,3.2f,z+1f,-2f,3.2f,z+1f)
            // Low wooden wall panels.
            for(side in listOf(-1f,1f)) {
                val x=side*1.985f
                quad(0xff211d20,x,0f,z,x,.78f,z,x,.78f,z+1f,x,0f,z+1f)
                quad(0xff655044,x,.78f,z,x,.83f,z,x,.83f,z+1f,x,.78f,z+1f)
            }
        }
        // Front door behind the camera; the exit becomes visible during the chase.
        quad(0xff302625,-2f,0f,0f,-2f,3.2f,0f,2f,3.2f,0f,2f,0f,0f)
        quad(0xff584336,-.8f,0f,.025f,-.8f,2.5f,.025f,.8f,2.5f,.025f,.8f,0f,.025f)
        quad(0xff15232a,-.6f,.2f,.04f,-.6f,2.25f,.04f,.6f,2.25f,.04f,.6f,.2f,.04f)
        quad(0xffa7864c,.46f,1.1f,.06f,.46f,1.23f,.06f,.54f,1.23f,.06f,.54f,1.1f,.06f)
        quad(0xff1c2028,-2f,0f,18f,2f,0f,18f,2f,3.2f,18f,-2f,3.2f,18f)
        // Recessed doors, portraits and moonlit windows on either side.
        for(z in listOf(3f,7f,11f,15f)) {
            for(side in listOf(-1f,1f)) {
                val x=side*1.96f
                quad(0xff574437,x,0f,z,x,2.5f,z,x,2.5f,z+1.3f,x,0f,z+1.3f)
                val inside=side*1.94f
                quad(0xff201e24,inside,.08f,z+.1f,inside,2.36f,z+.1f,inside,2.36f,z+1.2f,inside,.08f,z+1.2f)
                quad(0xff957749,side*1.92f,1.1f,z+.95f,side*1.92f,1.22f,z+.95f,
                    side*1.92f,1.22f,z+1.05f,side*1.92f,1.1f,z+1.05f)
            }
        }
        for(z in listOf(1f,5f,9f,13f)) {
            quad(0xff655340,-1.96f,1.3f,z,-1.96f,2.5f,z,-1.96f,2.5f,z+.65f,-1.96f,1.3f,z+.65f)
            quad(0xff101b25,-1.94f,1.4f,z+.05f,-1.94f,2.4f,z+.05f,-1.94f,2.4f,z+.6f,-1.94f,1.4f,z+.6f)
            quad(0xff314353,1.94f,1.2f,z,1.94f,2.7f,z,1.94f,2.7f,z+1f,1.94f,1.2f,z+1f)
            quad(0xff6b7a84,1.92f,1.2f,z+.46f,1.92f,2.7f,z+.46f,1.92f,2.7f,z+.54f,1.92f,1.2f,z+.54f)
            quad(0xff6b7a84,1.92f,1.92f,z,1.92f,2f,z,1.92f,2f,z+1f,1.92f,1.92f,z+1f)
        }
        // A console table in the foyer, with the key on it.
        quad(0xff614936,-1.7f,.9f,5.8f,-.6f,.9f,5.8f,-.6f,.9f,6.9f,-1.7f,.9f,6.9f)
        quad(0xff30251e,-.6f,.8f,5.8f,-.6f,.9f,5.8f,-.6f,.9f,6.9f,-.6f,.8f,6.9f)
        for(z in listOf(5.9f,6.8f)) for(x in listOf(-1.6f,-.7f)) {
            quad(0xff493525,x,0f,z,x+.07f,0f,z,x+.07f,.9f,z,x,.9f,z)
        }
    }
    private var width=0f
    private var height=0f
    private var cameraZ=0f
    private var cameraX=0f
    private var eyeHeight=1.55f
    private var yaw=0f
    private var pitch=0f

    fun draw(canvas: Canvas,game: HauntSimulation,w: Int,h: Int,lookYaw: Float,lookPitch: Float,stereo: Boolean) {
        if(stereo) {
            drawEye(canvas,game,0f,w/2f,h.toFloat(),lookYaw,lookPitch,-.032f)
            drawEye(canvas,game,w/2f,w/2f,h.toFloat(),lookYaw,lookPitch,.032f)
        } else drawEye(canvas,game,0f,w.toFloat(),h.toFloat(),lookYaw,lookPitch,0f)
    }
    private fun drawEye(canvas: Canvas,game: HauntSimulation,left: Float,w: Float,h: Float,lookYaw: Float,lookPitch: Float,eyeOffset: Float) {
        canvas.save()
        canvas.clipRect(left,0f,left+w,h)
        canvas.translate(left,0f)
        width=w; height=h
        cameraZ=game.cameraZ
        cameraX=eyeOffset
        eyeHeight=if(game.phase==HauntPhase.HIDE) .65f else 1.55f
        val running=game.phase==HauntPhase.CHASE
        if(running) eyeHeight+=sin(game.time/80.0).toFloat()*.055f
        yaw=lookYaw+if(game.fleeing) PI.toFloat() else 0f
        pitch=lookPitch.coerceIn(-.85f,.85f)
        canvas.drawColor(if(game.phase==HauntPhase.SAFE) 0xff7c9998.toInt() else 0xff0b101a.toInt())
        val transformed=faces.map { face -> face to face.points.map(::transform) }
            .sortedByDescending { (_,vertices) -> vertices.sumOf { it.z.toDouble() }/vertices.size }
        for((face,vertices) in transformed) {
            val clipped=clip(vertices)
            if(clipped.size<3) continue
            path.rewind()
            clipped.forEachIndexed { i,v ->
                val (x,y)=project(v)
                if(i==0) path.moveTo(x,y) else path.lineTo(x,y)
            }
            path.close()
            val depth=vertices.map { it.z }.average().toFloat().coerceAtLeast(0f)
            val light=(.9f-depth/28f+sin(game.time/1400.0).toFloat()*.025f).coerceIn(.24f,.95f)
            val color=face.color
            paint.shader=null
            paint.style=Paint.Style.FILL
            paint.color=Color.rgb((Color.red(color)*light).toInt(),(Color.green(color)*light).toInt(),(Color.blue(color)*light).toInt())
            canvas.drawPath(path,paint)
        }
        // Lamp glows and cobweb strands are placed in world coordinates.
        for(z in listOf(2f,6f,10f,14f)) {
            val lamp=transform(V(0f,2.95f,z))
            if(lamp.z>.2f) {
                val (x,y)=project(lamp)
                val r=(min(width,height)*.09f/lamp.z).coerceAtLeast(2f)
                paint.shader=RadialGradient(x,y,r*4,0x55cda36b,Color.TRANSPARENT,Shader.TileMode.CLAMP)
                canvas.drawCircle(x,y,r*4,paint)
                paint.shader=null; paint.color=0xffcba87a.toInt()
                canvas.drawOval(x-r,y-r*.4f,x+r,y+r*.4f,paint)
            }
        }
        if(game.phase==HauntPhase.KEY) {
            val key=transform(V(-1.08f,1.03f,6.4f))
            if(key.z>.15f) {
                val (x,y)=project(key)
                paint.color=0xffffd58c.toInt(); paint.style=Paint.Style.STROKE; paint.strokeWidth=3f
                canvas.drawCircle(x,y,10f,paint)
                canvas.drawLine(x+10,y,x+35,y,paint)
                canvas.drawLine(x+28,y,x+28,y+8,paint)
                paint.style=Paint.Style.FILL
            }
        }
        if(game.phase in listOf(HauntPhase.APPARITION,HauntPhase.LOOK_AWAY,HauntPhase.HIDE,HauntPhase.CHASE,HauntPhase.DEAD)) {
            var ghostZ=if(running) cameraZ+max(1.2f,5f-game.age/3500f) else 9f
            if(game.phase==HauntPhase.APPARITION && game.age in 650L..1300L) ghostZ=cameraZ+1.2f
            if(game.phase==HauntPhase.DEAD) ghostZ=cameraZ+1f
            ghost(canvas,V(sin(game.time/900.0).toFloat()*.3f,1.35f,ghostZ),game.time)
        }
        if(game.phase==HauntPhase.SAFE) {
            paint.color=0xff8dada1.toInt()
            canvas.drawRect(0f,0f,width,height,paint)
            paint.color=0xff293f38.toInt()
            for(i in 0..7) {
                val x=i*width/7f
                canvas.drawRect(x-8,0f,x+8,height*.7f,paint)
                canvas.drawCircle(x,height*.2f,width*.18f,paint)
            }
            paint.color=0xffbaccc0.toInt()
            canvas.drawOval(width*.3f,height*.35f,width*.7f,height*.95f,paint)
        } else {
            // Lantern/first-person avatar sway reinforces the running sequence.
            val sway=if(running) sin(game.time/95.0).toFloat()*width*.045f else sin(game.time/700.0).toFloat()*width*.008f
            paint.color=0xff293139.toInt()
            canvas.drawRoundRect(width*.76f+sway,height*.81f,width*.85f+sway,height*1.02f,20f,20f,paint)
            paint.color=0xff4e4339.toInt()
            canvas.drawRoundRect(width*.72f+sway,height*.74f,width*.88f+sway,height*.88f,8f,8f,paint)
            paint.color=0xffc4ab76.toInt()
            canvas.drawRect(width*.74f+sway,height*.76f,width*.86f+sway,height*.84f,paint)
            paint.shader=RadialGradient(width*.8f+sway,height*.8f,width*.38f,0x22e9c789,Color.TRANSPARENT,Shader.TileMode.CLAMP)
            canvas.drawCircle(width*.8f+sway,height*.8f,width*.38f,paint)
            paint.shader=null
            // A gloved right hand grips the lantern; the other arm pumps during the chase.
            paint.color=0xff454349.toInt()
            canvas.drawRoundRect(width*.77f+sway,height*.87f,width*.85f+sway,height*.94f,12f,12f,paint)
            paint.color=0xff1f252e.toInt()
            paint.strokeWidth=max(1f,width*.003f)
            for(i in 0..2) canvas.drawLine(width*.78f+sway,height*(.887f+i*.014f),width*.845f+sway,height*(.887f+i*.014f),paint)
            if(running) {
                val pump=sin(game.time/95.0+PI).toFloat()*height*.035f
                paint.color=0xff222a36.toInt()
                canvas.drawRoundRect(width*.1f,height*.89f+pump,width*.2f,height*1.08f+pump,16f,16f,paint)
                paint.color=0xff454349.toInt()
                canvas.drawRoundRect(width*.095f,height*.85f+pump,width*.205f,height*.92f+pump,16f,16f,paint)
            }
        }
        // A soft vignette, rather than repeated flashing.
        paint.shader=RadialGradient(width*.5f,height*.5f,max(width,height)*.65f,
            intArrayOf(Color.TRANSPARENT,0x44000000,0xee000000.toInt()),floatArrayOf(0f,.6f,1f),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,width,height,paint)
        paint.shader=null
        if(game.phase==HauntPhase.DEAD && game.age<1200L) {
            drawGhostFace(canvas,width*.5f,height*.45f,min(width,height)*.48f,game.time)
        }
        if(game.budget>0L) {
            val cx=width*.5f; val cy=height*.61f; val radius=min(width,height)*.035f
            paint.style=Paint.Style.STROKE; paint.strokeWidth=max(2f,width*.006f); paint.color=0x886d7287.toInt()
            canvas.drawCircle(cx,cy,radius,paint)
            paint.color=0xffffd7a0.toInt()
            canvas.drawArc(cx-radius,cy-radius,cx+radius,cy+radius,-90f,game.progress*360,false,paint)
            paint.style=Paint.Style.FILL
        }
        if(eyeOffset!=0f) {
            paint.color=Color.WHITE; paint.textAlign=Paint.Align.CENTER
            paint.textSize=min(width/22f,22f)
            canvas.drawText(game.title,width*.5f,height*.25f,paint)
            if(game.budget>0) canvas.drawText("${(game.remaining+999)/1000}s • ${game.requiredPose.name}",width*.5f,height*.29f,paint)
            paint.textAlign=Paint.Align.LEFT
        }
        canvas.restore()
    }

    private fun ghost(canvas: Canvas,position: V,time: Long) {
        val point=transform(position)
        if(point.z<.2f) return
        val (x,y)=project(point)
        val scale=min(width,height)*.9f/point.z
        canvas.save()
        canvas.translate(x,y+sin(time/400.0).toFloat()*scale*.04f)
        paint.shader=RadialGradient(0f,0f,scale*.85f,0x44688692,Color.TRANSPARENT,Shader.TileMode.CLAMP)
        canvas.drawCircle(0f,0f,scale*.85f,paint)
        paint.shader=null
        path.rewind()
        path.moveTo(-scale*.26f,-scale*.4f)
        path.cubicTo(-scale*.58f,-scale*.1f,-scale*.4f,scale*.4f,-scale*.47f,scale*.9f)
        for(i in 0..8) path.lineTo(-scale*.47f+i*scale*.118f,scale*(if(i%2==0) .9f else .7f))
        path.cubicTo(scale*.38f,scale*.3f,scale*.6f,-scale*.12f,scale*.26f,-scale*.4f)
        path.close()
        paint.color=0xff9bafb4.toInt()
        canvas.drawPath(path,paint)
        paint.color=0xffbec9c6.toInt(); paint.strokeWidth=scale*.09f; paint.strokeCap=Paint.Cap.ROUND
        canvas.drawLine(-scale*.25f,-scale*.12f,-scale*.65f,scale*.23f,paint)
        canvas.drawLine(scale*.25f,-scale*.12f,scale*.65f,scale*.23f,paint)
        paint.strokeCap=Paint.Cap.BUTT
        drawGhostFace(canvas,0f,-scale*.33f,scale*.3f,time)
        canvas.restore()
    }
    private fun drawGhostFace(canvas: Canvas,x: Float,y: Float,radius: Float,time: Long) {
        paint.color=0xffb4c6c5.toInt()
        canvas.drawOval(x-radius,y-radius*1.15f,x+radius,y+radius*1.25f,paint)
        paint.color=0xff0a1119.toInt()
        canvas.drawOval(x-radius*.7f,y-radius*.35f,x-radius*.12f,y+radius*.05f,paint)
        canvas.drawOval(x+radius*.12f,y-radius*.35f,x+radius*.7f,y+radius*.05f,paint)
        canvas.drawOval(x-radius*.32f,y+radius*.3f,x+radius*.32f,y+radius,paint)
        paint.color=0xffcedcc4.toInt()
        val gleam=.035f+sin(time/700.0).toFloat()*.008f
        canvas.drawCircle(x-radius*.38f,y-radius*.12f,radius*gleam,paint)
        canvas.drawCircle(x+radius*.38f,y-radius*.12f,radius*gleam,paint)
    }
    private fun transform(v: V): V {
        val dx=v.x-cameraX; val dy=v.y-eyeHeight; val dz=v.z-cameraZ
        val right=cos(yaw)*dx-sin(yaw)*dz
        val forward=sin(yaw)*dx+cos(yaw)*dz
        return V(right,cos(pitch)*dy-sin(pitch)*forward,sin(pitch)*dy+cos(pitch)*forward)
    }
    private fun project(v: V): Pair<Float,Float> {
        val focal=min(width,height)*.9f
        return width*.5f+v.x*focal/v.z to height*.5f-v.y*focal/v.z
    }
    private fun clip(vertices: List<V>): List<V> {
        val out=mutableListOf<V>()
        var previous=vertices.last()
        for(current in vertices) {
            val inside=current.z>=.12f
            val wasInside=previous.z>=.12f
            if(inside!=wasInside) {
                val t=(.12f-previous.z)/(current.z-previous.z)
                out+=V(previous.x+(current.x-previous.x)*t,previous.y+(current.y-previous.y)*t,.12f)
            }
            if(inside) out+=current
            previous=current
        }
        return out
    }
}
