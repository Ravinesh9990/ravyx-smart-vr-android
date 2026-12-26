package com.ravyx.smartvr

internal enum class HauntPhase { READY, ENTRY, KEY, APPARITION, LOOK_AWAY, HIDE, CHASE, SEAL, SAFE, DEAD }

/** An on-rails journey. Only active foreground play advances its clock. */
internal class HauntSimulation {
    var phase = HauntPhase.READY
        private set
    var time = 0L
        private set
    private var phaseStarted = 0L
    var holdMs = 0L
        private set
    var runActions = 0
        private set
    var hasKey = false
        private set
    var failure = ""
        private set
    val age get() = time-phaseStarted
    val playing get() = phase !in listOf(HauntPhase.READY,HauntPhase.SAFE,HauntPhase.DEAD)
    val budget get() = when(phase) {
        HauntPhase.KEY -> 11000L
        HauntPhase.LOOK_AWAY,HauntPhase.HIDE -> 10000L
        HauntPhase.CHASE -> 14000L
        HauntPhase.SEAL -> 9000L
        else -> 0L
    }
    val remaining get() = (budget-age).coerceAtLeast(0)
    val holdTarget get() = when(phase) {
        HauntPhase.KEY -> 600L
        HauntPhase.LOOK_AWAY -> 900L
        HauntPhase.HIDE -> 1200L
        HauntPhase.CHASE -> 220L
        HauntPhase.SEAL -> 1000L
        else -> 1L
    }
    val progress get() = (holdMs.toFloat()/holdTarget).coerceIn(0f,1f)
    val requiredPose get() = when(phase) {
        HauntPhase.KEY -> HandPose.PINCH
        HauntPhase.HIDE -> HandPose.FIST
        HauntPhase.CHASE -> if(runActions%2==0) HandPose.PALM else HandPose.FIST
        HauntPhase.SEAL -> HandPose.PALM
        else -> HandPose.NONE
    }
    val cameraZ get() = when(phase) {
        HauntPhase.READY -> .5f
        HauntPhase.ENTRY -> .5f + 5.5f*(age/6500f).coerceAtMost(1f)
        HauntPhase.CHASE -> 6f - 5f*(age/14000f).coerceAtMost(1f)
        HauntPhase.SEAL,HauntPhase.SAFE -> .65f
        else -> 6f
    }
    val fleeing get() = phase in listOf(HauntPhase.CHASE,HauntPhase.SEAL,HauntPhase.SAFE)
    val title get() = when(phase) {
        HauntPhase.READY -> "The Hollow House"
        HauntPhase.ENTRY -> "The door closes behind you"
        HauntPhase.KEY -> "Take the old brass key"
        HauntPhase.APPARITION -> "You are not alone"
        HauntPhase.LOOK_AWAY -> "Do not meet its eyes"
        HauntPhase.HIDE -> "Hide under the table"
        HauntPhase.CHASE -> "Run for the front door"
        HauntPhase.SEAL -> "Push the door shut"
        HauntPhase.SAFE -> "You escaped"
        HauntPhase.DEAD -> "The house claimed you"
    }
    val instruction get() = when(phase) {
        HauntPhase.READY -> "A guided journey through a haunted house. Your gestures decide whether you escape."
        HauntPhase.ENTRY -> "The journey moves for you. Turn your phone / head, or drag, to look around."
        HauntPhase.KEY -> "Touch thumb to index and hold the pinch until the circle fills."
        HauntPhase.APPARITION -> "Something has heard you…"
        HauntPhase.LOOK_AWAY -> "Turn your head / phone left or right and hold your gaze away. Drag also works."
        HauntPhase.HIDE -> "Close your hand into a fist and keep it closed until the circle fills."
        HauntPhase.CHASE -> "Alternate OPEN PALM → FIST three times. Now: ${if(runActions%2==0) "OPEN PALM" else "FIST"} ($runActions/6)"
        HauntPhase.SEAL -> "Spread all four fingers. Hold your open palm to seal the door."
        HauntPhase.SAFE -> "The key turned. The door held. The ghost cannot follow you outside."
        HauntPhase.DEAD -> failure
    }

    fun clearHold() { holdMs=0L }
    fun saveState(): List<Any> = listOf(phase.ordinal,time,phaseStarted,runActions,hasKey,failure)
    fun restoreState(state: List<Any>) {
        phase=HauntPhase.entries[(state[0] as Number).toInt()]
        time=(state[1] as Number).toLong()
        phaseStarted=(state[2] as Number).toLong()
        runActions=(state[3] as Number).toInt()
        hasKey=state[4] as Boolean
        failure=state[5] as String
        holdMs=0L
    }
    fun start() { if(phase==HauntPhase.READY) transition(HauntPhase.ENTRY) }
    fun reset() {
        phase=HauntPhase.READY; time=0; phaseStarted=0; holdMs=0
        runActions=0; hasKey=false; failure=""
    }
    fun advance(deltaMs: Long, pose: HandPose, lookingAway: Boolean) {
        val delta=deltaMs.coerceIn(0,50)
        if(phase==HauntPhase.READY || phase==HauntPhase.SAFE) return
        time+=delta
        when(phase) {
            HauntPhase.ENTRY -> if(age>=6500L) transition(HauntPhase.KEY)
            HauntPhase.APPARITION -> if(age>=2200L) transition(HauntPhase.LOOK_AWAY)
            HauntPhase.KEY,HauntPhase.LOOK_AWAY,HauntPhase.HIDE,HauntPhase.CHASE,HauntPhase.SEAL -> {
                val correct=if(phase==HauntPhase.LOOK_AWAY) lookingAway else pose==requiredPose
                holdMs=if(correct) holdMs+delta else 0L
                if(holdMs>=holdTarget) {
                    when(phase) {
                        HauntPhase.KEY -> { hasKey=true; transition(HauntPhase.APPARITION) }
                        HauntPhase.LOOK_AWAY -> transition(HauntPhase.HIDE)
                        HauntPhase.HIDE -> transition(HauntPhase.CHASE)
                        HauntPhase.CHASE -> {
                            runActions++
                            holdMs=0
                            if(runActions>=6) transition(HauntPhase.SEAL)
                        }
                        HauntPhase.SEAL -> transition(HauntPhase.SAFE)
                        else -> Unit
                    }
                } else if(age>=budget) {
                    failure=when(phase) {
                        HauntPhase.KEY -> "You did not take the key. The ghost found you before you could leave."
                        HauntPhase.LOOK_AWAY -> "You kept looking at the apparition. It reached you."
                        HauntPhase.HIDE -> "You did not hold the hiding gesture. The ghost found your hiding place."
                        HauntPhase.CHASE -> "Your escape gestures were too slow. The ghost caught you."
                        else -> "You did not seal the door in time. The ghost followed you outside."
                    }
                    transition(HauntPhase.DEAD)
                }
            }
            else -> Unit
        }
    }
    private fun transition(next: HauntPhase) {
        phase=next
        phaseStarted=time
        holdMs=0
    }
}
