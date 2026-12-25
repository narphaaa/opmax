package com.opmax.ble

import android.content.SharedPreferences
import com.opmax.protocol.HIST_STALE_CLOCK_THRESHOLD_SEC
import kotlin.math.abs

/**
 * What a WHOOP 4.0 thinks the time is. Saved records carry the strap's own time, so if its clock is wrong by
 * more than a day they are moved by the difference. That difference has to come from its clock: the time of its
 * newest record is also old when it simply wasn't worn, and using that moved good nights to the wrong day.
 */
internal object StrapClock {
    private const val RESULT = 8
    private const val BODY = 9
    private const val SUCCESS = 1

    /**
     * The seconds in a GET_CLOCK reply, or null if the strap couldn't read its clock (it then says 0, sometimes
     * with a "success"). Firmware differs in whether a revision byte (1) comes first, so this takes whichever
     * reading is closest to [wall].
     */
    fun read(frame: ByteArray, wall: Long): Long? {
        if (frame.size < BODY + 8 || frame[RESULT].toInt() != SUCCESS) return null
        val plain = u32(frame, BODY)
        val afterRevision = if (frame[BODY].toInt() == 1 && frame.size >= BODY + 9) u32(frame, BODY + 1) else 0L
        // 0 is no time, and 1 is only the revision byte in front of it
        return listOf(plain, afterRevision).filter { it > 1L }.minByOrNull { abs(it - wall) }
    }

    /** Only a clock that is off by more than a day moves records. */
    fun isWrong(clock: ClockRef): Boolean = abs(clock.wall - clock.device) > HIST_STALE_CLOCK_THRESHOLD_SEC

    /**
     * Remember a wrong clock as it was just before it was put right. Records from before that keep the wrong
     * time until they are downloaded, and by the next link the clock itself no longer shows it.
     */
    fun save(prefs: SharedPreferences, address: String?, clock: ClockRef) {
        prefs.edit().putString(key(address ?: return), "${clock.device},${clock.wall}").apply()
    }

    fun saved(prefs: SharedPreferences, address: String?): ClockRef? {
        val parts = prefs.getString(key(address ?: return null), null)?.split(",")?.mapNotNull(String::toIntOrNull)
        return if (parts?.size == 2) ClockRef(device = parts[0], wall = parts[1]) else null
    }

    private fun key(address: String) = "strap.wrongClock.${address.lowercase()}"

    private fun u32(frame: ByteArray, at: Int): Long =
        (0..3).fold(0L) { sum, i -> sum or ((frame[at + i].toLong() and 0xFF) shl (8 * i)) }
}
