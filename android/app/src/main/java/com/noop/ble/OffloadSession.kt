package com.noop.ble

import com.noop.protocol.DeviceFamily

/**
 * Monotonic progress deadline and retirement fence for the Android offload drain.
 * A retired persist may finish, but a replacement cannot start until it has left the fence.
 * Tokens also fence handler work (timeouts, completion and queued acknowledgements).
 *
 * Two deadlines. [idleMs] runs from the last history frame, so a chunk that arrives slowly is left alone.
 * On a WHOOP 4.0 [stuckMs] also runs from the last chunk that was stored, so a strap that keeps sending
 * but never gets anywhere is still stopped.
 */
internal class OffloadSession(private val idleMs: Long, private val stuckMs: Long) {
    private var sequence = 0L
    private var active: Long? = null
    private var workers = 0
    private var frameAtMs = 0L
    private var storedAtMs = 0L
    private var lastTrim: Long? = null
    private var stored = 0

    @Synchronized fun current(): Long? = active

    @Synchronized fun generation(): Long = sequence

    /** Chunks stored in this session, or in the one that just ended. */
    @Synchronized fun storedChunks(): Int = stored

    @Synchronized fun begin(nowMs: Long, previousTrim: Long?): Long? {
        if (workers != 0 || active != null) return null
        frameAtMs = nowMs
        storedAtMs = nowMs
        lastTrim = previousTrim
        stored = 0
        return (++sequence).also { active = it }
    }

    @Synchronized fun isCurrent(token: Long): Boolean = active == token

    @Synchronized fun enter(token: Long): Boolean {
        if (active != token) return false
        workers++
        return true
    }

    @Synchronized fun leave() { check(workers > 0); workers-- }

    @Synchronized fun hasWorker(): Boolean = workers != 0

    @Synchronized fun retire() { active = null; sequence++ }

    /** A frame that is part of handing over history, see [WhoopBleClient.offloadFrameShowsProgress]. */
    @Synchronized fun frameReceived(token: Long, nowMs: Long) {
        if (active == token) frameAtMs = nowMs
    }

    /** Called only after decoded rows, rejects and the trim cursor are durable. True if this is new progress. */
    @Synchronized fun cursorCommitted(token: Long, trim: Long, nowMs: Long): Boolean {
        if (active != token || trim == lastTrim || trim == 0xFFFFFFFFL) return false
        lastTrim = trim
        frameAtMs = nowMs
        storedAtMs = nowMs
        stored++
        return true
    }

    @Synchronized fun remainingMs(token: Long, nowMs: Long, family: DeviceFamily): Long? {
        if (active != token) return null
        val idleLeft = idleMs - (nowMs - frameAtMs)
        val stuckLeft = if (family == DeviceFamily.WHOOP4) stuckMs - (nowMs - storedAtMs) else idleLeft
        return minOf(idleLeft, stuckLeft).coerceAtLeast(0L)
    }
}

/**
 * What to do about a history sync that stalled. A strap that accepts the request and then sends nothing has
 * only been seen to recover on a new connection, so ask once more and then reconnect.
 *
 * Reconnects are limited until something is stored again, so a strap that never recovers is not dropped over
 * and over. Reconnecting does not count as progress, a stored chunk or a finished sync does.
 */
internal class OffloadRecovery(private val limit: Int = 2) {
    enum class Step { ASK_AGAIN, RECONNECT, WAIT }

    private var silentStalls = 0
    private var reconnects = 0

    @Synchronized fun reset() { silentStalls = 0; reconnects = 0 }

    @Synchronized fun takeReconnect(): Boolean =
        if (reconnects < limit) { reconnects++; silentStalls = 0; true } else false

    /** The session timed out with the link up. [storedChunks] is how far it got first. */
    @Synchronized fun onSilentStall(storedChunks: Int): Step {
        silentStalls = if (storedChunks > 0) 1 else silentStalls + 1
        if (silentStalls == 1) return Step.ASK_AGAIN
        return if (takeReconnect()) Step.RECONNECT else Step.WAIT
    }
}

/** How long until a reconnect may ask for history again, given when it was last asked for. */
internal fun msUntilConnectSync(nowMs: Long, lastAskedMs: Long): Long =
    ((BackfillPolicy.EVENT_FLOOR_SECONDS * 1000).toLong() - (nowMs - lastAskedMs)).coerceAtLeast(0L)
