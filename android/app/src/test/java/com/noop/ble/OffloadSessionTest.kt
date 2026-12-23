package com.noop.ble

import com.noop.protocol.DeviceFamily
import org.junit.Assert.*
import org.junit.Test

class OffloadSessionTest {
    private val v4 = DeviceFamily.WHOOP4
    private val v5 = DeviceFamily.WHOOP5
    private fun session() = OffloadSession(idleMs = 60_000, stuckMs = 300_000)

    @Test fun silenceEndsTheSession() {
        val session = session()
        val token = session.begin(0, null)!!
        // The client only reports frames that show progress, so events every 15 s change nothing here.
        assertEquals(1_000L, session.remainingMs(token, 59_000, v4))
        assertEquals(0L, session.remainingMs(token, 61_000, v4))
    }

    @Test fun aSlowChunkIsLeftAlone() {
        val session = session()
        val token = session.begin(0, null)!!
        // One chunk taking two minutes: records keep arriving but nothing is stored until its end.
        for (now in 5_000L..120_000L step 5_000) {
            assertTrue(session.remainingMs(token, now, v4)!! > 0)
            session.frameReceived(token, now)
        }
        assertTrue(session.cursorCommitted(token, 1, 120_000))
        assertEquals(1, session.storedChunks())
    }

    @Test fun receivingForeverWithoutStoringAnythingIsStopped() {
        val session = session()
        val token = session.begin(0, 42)!!
        for (now in 5_000L..300_000L step 5_000) {
            session.frameReceived(token, now)
            assertFalse(session.cursorCommitted(token, 42, now))            // the same chunk again
            assertFalse(session.cursorCommitted(token, 0xFFFFFFFFL, now))   // "no cursor"
        }
        assertEquals(0L, session.remainingMs(token, 300_000, v4))
        assertEquals("a 5/MG keeps its idle rule only", 60_000L, session.remainingMs(token, 300_000, v5))
        assertEquals(0, session.storedChunks())
    }

    @Test fun productiveOffloadCanRunForHours() {
        val session = session()
        val token = session.begin(0, null)!!
        for (chunk in 1L..10_000L) {
            val now = chunk * 10_000
            assertTrue(session.remainingMs(token, now, v4)!! > 0)
            assertTrue(session.cursorCommitted(token, chunk, now))
        }
        assertEquals(60_000L, session.remainingMs(token, 100_000_000, v4))
    }

    @Test fun retiredPersistBlocksReplacementUntilItFinishes() {
        val session = session()
        val old = session.begin(0, 10)!!
        assertTrue(session.enter(old))
        session.retire()
        assertNull(session.begin(60_000, 10))
        assertFalse(session.enter(old))
        session.leave()
        val replacement = session.begin(61_000, 10)!!
        assertFalse(session.isCurrent(old)) // timeout, completion and queued ACK all use this fence
        assertNull(session.remainingMs(old, 200_000, v4))
        assertFalse(session.cursorCommitted(old, 999, 200_000))
        assertEquals(50_000L, session.remainingMs(replacement, 71_000, v4))
    }

    @Test fun resetInvalidatesDeferredRetryBeforeAnotherSessionStarts() {
        val session = session()
        session.begin(0, null)
        session.retire()
        val deferredGeneration = session.generation()
        session.retire()
        assertNotEquals(deferredGeneration, session.generation())
    }

    @Test fun progressTimeoutReadoutDoesNotClaimTheStrapWentQuiet() {
        val error = WhoopBleClient.timeoutSyncError(null, false, durableProgressDeadline = true)!!
        assertTrue(error.contains("stopped advancing"))
        assertFalse(error.contains("went quiet"))
        assertNull(WhoopBleClient.timeoutSyncError(null, true, durableProgressDeadline = true))
        assertEquals("future clock", WhoopBleClient.timeoutSyncError("future clock", false, true))
    }
}

class OffloadRecoveryTest {
    private val ask = OffloadRecovery.Step.ASK_AGAIN
    private val reconnect = OffloadRecovery.Step.RECONNECT
    private val wait = OffloadRecovery.Step.WAIT

    @Test fun aSilentStrapIsAskedAgainThenReconnected() {
        val recovery = OffloadRecovery()
        assertEquals(listOf(ask, reconnect), List(2) { recovery.onSilentStall(0) })
    }

    @Test fun aStrapThatNeverRecoversIsNotDroppedOverAndOver() {
        val recovery = OffloadRecovery()
        val steps = List(50) { recovery.onSilentStall(0) }
        assertEquals(listOf(ask, reconnect, ask, reconnect), steps.take(4))
        assertEquals(2, steps.count { it == reconnect })
        assertEquals(wait, steps.last())
        assertFalse(recovery.takeReconnect())
    }

    @Test fun aBacklogThatNeedsManyReconnectsGetsThem() {
        // #2805: a two day backlog stopped every few hundred chunks and needed seven restarts by hand.
        val recovery = OffloadRecovery()
        repeat(7) {
            assertTrue(recovery.takeReconnect())
            recovery.reset()   // chunks were stored on the new connection
        }
    }

    @Test fun aStallAfterProgressStartsOver() {
        val recovery = OffloadRecovery()
        assertEquals(ask, recovery.onSilentStall(0))
        assertEquals(ask, recovery.onSilentStall(12))
        assertEquals(reconnect, recovery.onSilentStall(0))
    }

    @Test fun connectByHandAlwaysGetsAFreshTry() {
        val recovery = OffloadRecovery()
        repeat(10) { recovery.onSilentStall(0) }
        recovery.reset()
        assertEquals(listOf(ask, reconnect), List(2) { recovery.onSilentStall(0) })
    }
}

class ConnectSyncTest {
    @Test fun aSkippedConnectSyncRunsAsSoonAsItIsAllowed() {
        val lastAsked = 1_000_000L
        for (after in listOf(0L, 12_000L, 89_999L, 90_000L, 500_000L)) {
            val now = lastAsked + after
            val allowedAt = now + msUntilConnectSync(now, lastAsked)
            assertTrue(BackfillPolicy.shouldRun(BackfillTrigger.CONNECT, allowedAt / 1000.0, lastAsked / 1000.0))
        }
        assertEquals(78_000L, msUntilConnectSync(lastAsked + 12_000, lastAsked))
        assertEquals(0L, msUntilConnectSync(lastAsked + 500_000, lastAsked))
    }
}
