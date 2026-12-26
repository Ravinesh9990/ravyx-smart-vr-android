package com.ravyx.smartvr

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build

/** Only plays while this journey is visible; releases focus and players when it leaves. */
internal class HauntAudio(private val context: Context) {
    private val manager=context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val attributes=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private data class Clip(val player: MediaPlayer, var prepared: Boolean = false)
    private val clips=mutableMapOf<String,Clip>()
    private var active=false
    private var chase=false
    private var muted=false
    private var focused=false
    private var released=false
    private var lastPhase=HauntPhase.READY
    private var errorReported=false
    var onUnavailable: (() -> Unit)?=null
    private val listener=AudioManager.OnAudioFocusChangeListener { change ->
        focused=change==AudioManager.AUDIOFOCUS_GAIN
        if(change<=0) {
            clips.values.forEach { if(it.prepared && it.player.isPlaying) it.player.pause() }
        } else updateLoops()
    }
    private val request=if(Build.VERSION.SDK_INT>=26) AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes).setOnAudioFocusChangeListener(listener).build() else null

    init {
        load("ambient",R.raw.haunt_ambient,true,.36f)
        load("chase",R.raw.haunt_chase,true,.46f)
        load("scare",R.raw.haunt_scare,false,.55f)
    }
    private fun unavailable() {
        if(!errorReported) { errorReported=true; onUnavailable?.invoke() }
    }
    private fun load(name: String,resource: Int,loop: Boolean,volume: Float) {
        val player=MediaPlayer()
        val clip=Clip(player)
        clips[name]=clip
        try {
            player.setAudioAttributes(attributes)
            context.resources.openRawResourceFd(resource).use {
                player.setDataSource(it.fileDescriptor,it.startOffset,it.length)
            }
            player.isLooping=loop
            player.setVolume(volume,volume)
            player.setOnErrorListener { _,_,_ -> unavailable(); true }
            player.setOnPreparedListener {
                if(!released) {
                    clip.prepared=true
                    updateLoops()
                }
            }
            player.prepareAsync()
        } catch(_: Exception) { unavailable() }
    }
    fun setState(enabled: Boolean,isMuted: Boolean,phase: HauntPhase) {
        if(released) return
        val previouslyWanted=active && !muted
        active=enabled && phase!=HauntPhase.READY && phase!=HauntPhase.SAFE
        muted=isMuted
        chase=phase==HauntPhase.CHASE
        if(active && !muted && !focused && !previouslyWanted) focused=acquireFocus()
        if(!active || muted) {
            clips.values.forEach { if(it.prepared && it.player.isPlaying) it.player.pause() }
            if(focused) abandonFocus()
            focused=false
        }
        updateLoops()
        if(phase!=lastPhase && enabled && !muted && focused &&
            (phase==HauntPhase.APPARITION || phase==HauntPhase.DEAD)) {
            clips["scare"]?.takeIf { it.prepared }?.player?.apply { seekTo(0); start() }
        }
        lastPhase=phase
    }
    private fun updateLoops() {
        if(released) return
        for(name in listOf("ambient","chase")) {
            val clip=clips[name] ?: continue
            if(!clip.prepared) continue
            val shouldPlay=active && !muted && focused && (name=="ambient" || chase)
            if(shouldPlay && !clip.player.isPlaying) clip.player.start()
            else if(!shouldPlay && clip.player.isPlaying) clip.player.pause()
        }
    }
    @Suppress("DEPRECATION")
    private fun acquireFocus(): Boolean = if(Build.VERSION.SDK_INT>=26) {
        manager.requestAudioFocus(request!!)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    } else manager.requestAudioFocus(listener,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    @Suppress("DEPRECATION")
    private fun abandonFocus() {
        if(Build.VERSION.SDK_INT>=26) manager.abandonAudioFocusRequest(request!!)
        else manager.abandonAudioFocus(listener)
    }
    fun release() {
        if(released) return
        released=true
        if(focused) abandonFocus()
        clips.values.forEach { it.player.setOnPreparedListener(null); it.player.release() }
        clips.clear()
    }
}
