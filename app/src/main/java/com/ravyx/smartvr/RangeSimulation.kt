package com.ravyx.smartvr

import kotlin.math.min

internal data class RangePoint(val x: Float, val y: Float)
internal data class RangeBounds(val x: Float, val bottom: Float, val height: Float) {
    fun contains(point: RangePoint): Boolean =
        point.x in (x - height * .23f)..(x + height * .23f) &&
            point.y in (bottom - height)..bottom
}
internal data class RangeBot(
    val id: Int,
    var lane: Float,
    var distance: Float,
    var defeatedAt: Long = -1L,
)
internal data class LightPulse(val origin: RangePoint, val destination: RangePoint, val launchedAt: Long)
internal data class RangeImpact(val point: RangePoint, val startedAt: Long, val hit: Boolean)

/** Deterministic range state; all animation uses active play time, never background time. */
internal class RangeSimulation {
    var time = 0L
        private set
    var paused = false
    var ammo = 6
        private set
    var score = 0
        private set
    var defeated = 0
        private set
    var escaped = 0
        private set
    var reloadStarted = -1L
        private set
    var lastShot = -1000L
        private set
    val bots = List(4) { RangeBot(it, (it - 1.5f) * .42f, 16f + it * 2f) }
    val pulses = mutableListOf<LightPulse>()
    val impacts = mutableListOf<RangeImpact>()
    val wave get() = 1 + defeated / 6
    val reloading get() = reloadStarted >= 0L
    val reloadProgress get() = if (reloading) ((time - reloadStarted) / 1600f).coerceIn(0f, 1f) else 1f

    fun bounds(bot: RangeBot): RangeBounds {
        val height = (.19f * 14f / (bot.distance + 2f)).coerceAtMost(.5f)
        return RangeBounds(.5f + bot.lane * .4f * 14f / (bot.distance + 5f),
            .48f + .44f * (1f - bot.distance / 24f), height)
    }

    fun fire(aim: RangePoint): Boolean {
        if (paused || reloading || ammo == 0 || time - lastShot < 200L || pulses.size >= 6) return false
        ammo--
        lastShot = time
        pulses += LightPulse(muzzle(aim), aim, time)
        return true
    }

    fun reload(): Boolean {
        if (paused || reloading || ammo == 6) return false
        reloadStarted = time
        return true
    }

    fun advance(deltaMs: Long) {
        if (paused) return
        val delta = deltaMs.coerceIn(0, 50)
        time += delta
        if (reloading && time - reloadStarted >= 1600L) {
            ammo = 6
            reloadStarted = -1L
        }
        bots.forEach { bot ->
            if (bot.defeatedAt >= 0L) {
                if (time - bot.defeatedAt > 900L) respawn(bot)
            } else {
                bot.distance -= delta / 1000f * min(1.2f, .65f + wave * .05f)
                if (bot.distance < 3.5f) {
                    escaped++
                    respawn(bot)
                }
            }
        }
        val arrived = pulses.filter { time - it.launchedAt >= FLIGHT_MS }
        arrived.forEach { pulse ->
            val bot = bots.filter { it.defeatedAt < 0L && bounds(it).contains(pulse.destination) }
                .minByOrNull { it.distance }
            if (bot != null) {
                bot.defeatedAt = time
                defeated++
                score += 100
            }
            impacts += RangeImpact(pulse.destination, time, bot != null)
        }
        pulses.removeAll(arrived.toSet())
        impacts.removeAll { time - it.startedAt > 650L }
    }

    fun reset() {
        time = 0L
        paused = false
        ammo = 6
        score = 0
        defeated = 0
        escaped = 0
        reloadStarted = -1L
        lastShot = -1000L
        pulses.clear()
        impacts.clear()
        bots.forEach { it.distance = 16f + it.id * 2f; it.defeatedAt = -1L }
    }

    private fun respawn(bot: RangeBot) {
        bot.distance = 22f + bot.id
        bot.defeatedAt = -1L
    }

    companion object {
        const val FLIGHT_MS = 700L
        fun muzzle(aim: RangePoint) = RangePoint(.76f + (aim.x - .5f) * .06f, .68f)
    }
}
