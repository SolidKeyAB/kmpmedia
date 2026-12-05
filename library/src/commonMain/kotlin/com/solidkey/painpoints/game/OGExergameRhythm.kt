package com.solidkey.painpoints.game

import kotlin.math.roundToLong

// ── Public types ───────────────────────────────────────────────────────────────

enum class RhythmEventType {
    TICK,
    JUMP_LAUNCH,
    AIRBORNE,
    LAND,
    GLIDE_FLUTTER,
    OBSTACLE_WARN,
    OBSTACLE_JUMP,
}

data class RhythmEvent(
    val type: RhythmEventType,
    val intensity: Float,
    val durationMs: Long,
)

// ── OGExergameRhythm ───────────────────────────────────────────────────────────

/**
 * State machine that maps continuous game state to [RhythmEvent] objects.
 *
 * Call [update] once per frame from your game loop. The returned list (usually 0 or 1 elements,
 * up to 3 on a jump) is what the caller feeds to `VibrationEffect` or TTS.
 *
 * Pure Kotlin — no Android, no Compose, no coroutines.
 */
class OGExergameRhythm {

    private var tickAccumMs: Long = 0L
    private var wasAirborne: Boolean = false
    private var glideAccumMs: Long = 0L
    private var warnAccumMs: Long = 0L
    private var obstacleJumpFired: Boolean = false

    // Tick interval: 500ms at walk (speedFrac=0) → 125ms at sprint (speedFrac=1)
    private fun tickIntervalMs(speedFrac: Float): Long {
        val clamped = speedFrac.coerceIn(0f, 1f)
        return (500f + (125f - 500f) * clamped).roundToLong()
    }

    /**
     * @param speedFrac 0.0 = walk, 1.0 = sprint
     * @param isAirborne true while the player is in the air
     * @param isGliding true during a glide state (implies airborne)
     * @param proximityAlert 0.0 = no obstacle, 1.0 = impact imminent
     * @param deltaMs frame delta in milliseconds
     * @return list of [RhythmEvent]s to fire this frame
     */
    fun update(
        speedFrac: Float,
        isAirborne: Boolean,
        isGliding: Boolean,
        proximityAlert: Float,
        deltaMs: Long,
    ): List<RhythmEvent> {
        val events = mutableListOf<RhythmEvent>()

        // ── Landing transition ─────────────────────────────────────────────────
        if (wasAirborne && !isAirborne) {
            events += RhythmEvent(RhythmEventType.LAND, intensity = 0.9f, durationMs = 60L)
        }

        // ── Jump launch (airborne start + speed spike) ─────────────────────────
        if (!wasAirborne && isAirborne && speedFrac > 0.3f) {
            events += RhythmEvent(RhythmEventType.JUMP_LAUNCH, intensity = 0.4f, durationMs = 40L)
            events += RhythmEvent(RhythmEventType.JUMP_LAUNCH, intensity = 0.6f, durationMs = 40L)
            events += RhythmEvent(RhythmEventType.JUMP_LAUNCH, intensity = 0.9f, durationMs = 40L)
        }

        wasAirborne = isAirborne

        if (isAirborne) {
            // ── Glide flutter ──────────────────────────────────────────────────
            if (isGliding) {
                glideAccumMs += deltaMs
                if (glideAccumMs >= 80L) {
                    glideAccumMs -= 80L
                    events += RhythmEvent(RhythmEventType.GLIDE_FLUTTER, intensity = 0.25f, durationMs = 20L)
                }
            } else {
                glideAccumMs = 0L
            }
        } else {
            glideAccumMs = 0L

            // ── Base tick ──────────────────────────────────────────────────────
            tickAccumMs += deltaMs
            val interval = tickIntervalMs(speedFrac)
            if (tickAccumMs >= interval) {
                tickAccumMs -= interval
                events += RhythmEvent(RhythmEventType.TICK, intensity = 0.5f + speedFrac * 0.4f, durationMs = 30L)
            }
        }

        // ── Proximity alerts ───────────────────────────────────────────────────
        if (proximityAlert > 0.9f) {
            if (!obstacleJumpFired) {
                obstacleJumpFired = true
                events += RhythmEvent(RhythmEventType.OBSTACLE_JUMP, intensity = 1.0f, durationMs = 50L)
            }
        } else {
            if (proximityAlert < 0.5f) {
                obstacleJumpFired = false
            }
            if (proximityAlert > 0.5f) {
                warnAccumMs += deltaMs
                if (warnAccumMs >= 200L) {
                    warnAccumMs -= 200L
                    events += RhythmEvent(
                        RhythmEventType.OBSTACLE_WARN,
                        intensity = proximityAlert,
                        durationMs = 30L,
                    )
                }
            } else {
                warnAccumMs = 0L
            }
        }

        return events
    }

    fun reset() {
        tickAccumMs = 0L
        wasAirborne = false
        glideAccumMs = 0L
        warnAccumMs = 0L
        obstacleJumpFired = false
    }
}
