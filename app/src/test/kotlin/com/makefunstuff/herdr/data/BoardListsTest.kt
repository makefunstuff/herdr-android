package com.makefunstuff.herdr.data

import com.makefunstuff.herdr.core.board.WorkOverview
import com.makefunstuff.herdr.core.shepherdr.V2Need
import com.makefunstuff.herdr.core.shepherdr.V2SecretAsk
import com.makefunstuff.herdr.core.shepherdr.V2SecretLevel
import com.makefunstuff.herdr.core.host.HostState
import com.makefunstuff.herdr.core.host.HostStatus
import com.makefunstuff.herdr.core.ssh.Machine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which board a read belongs to: its cards act only on the board and connection that produced them. */
class BoardListsTest {
    private val machine = Machine(id = "m1", label = "devbox", host = "devbox", user = "demo", taskSource = Machine.TASK_SHEPHERDR)
    private val shepherdr = HostState(machine, status = HostStatus.Online, boardChecked = true, shpPresent = true, shepherdrVersion = "3.1.2", connectionId = 2)
    private val read = BoardLists.Read(WorkOverview(emptyList(), emptyList()), connectionId = shepherdr.connectionId, boardApi = shepherdr.boardApi)

    @Test fun aReadBelongsToTheBoardThatProducedIt() {
        assertTrue(read.sameSource(shepherdr))
        assertTrue(read.sameBoard(shepherdr))
        // Shepherdr updated under the connection: still its board.
        assertTrue(read.sameBoard(shepherdr.copy(shepherdrVersion = "3.1.3")))
    }

    @Test fun switchedToTheOtherSourceItsCardsAreNotThisBoards() {
        // The machine now shows shp's tasks: Shepherdr's AND-9 is not shp's AND-9.
        val shp = shepherdr.copy(machine = machine.copy(taskSource = Machine.TASK_SHP))
        assertFalse(read.sameSource(shp))
        assertFalse(read.sameBoard(shp))
        // And no source at all is none of them.
        val none = shepherdr.copy(shepherdrVersion = null, shpPresent = false)
        assertFalse(read.sameSource(none))
    }

    @Test fun anOpenSecretBelongsToTheReadThatAskedIt() {
        val ask = V2SecretAsk(id = "ask-1", name = "OPENAI_API_KEY", levels = listOf(V2SecretLevel("p:x", "This space")))
        val need = V2Need(id = "need-1", chat = "p:x", secret = ask)
        val read = BoardLists.Read(WorkOverview(emptyList(), emptyList(), needs = listOf(need)), connectionId = 2, boardApi = shepherdr.boardApi)
        assertTrue(read.hasUnsatisfiedSecret("need-1", "p:x", "ask-1"))
        assertTrue(read.sameOrigin(shepherdr, 2, shepherdr.boardApi))
        // A re-read on a new connection is another origin: the old destination is not written on it.
        val reconnected = shepherdr.copy(connectionId = 3)
        assertFalse(read.sameOrigin(reconnected, 2, shepherdr.boardApi))
        val fresh = read.copy(connectionId = 3)
        // The new connection's own re-read is the origin it may act on; the old capture never is.
        assertTrue(fresh.sameOrigin(reconnected, 3, shepherdr.boardApi))
        assertFalse(fresh.sameOrigin(shepherdr.copy(connectionId = 2), 3, shepherdr.boardApi))
        // The board re-read without that ask (or with it saved) is not the ask the box was opened for.
        val gone = read.copy(work = WorkOverview(emptyList(), emptyList()))
        assertFalse(gone.hasUnsatisfiedSecret("need-1", "p:x", "ask-1"))
        assertFalse(gone.sameOrigin(reconnected, 2, shepherdr.boardApi))
        val saved = read.copy(work = WorkOverview(emptyList(), emptyList(), needs = listOf(need.copy(secret = ask.copy(saved = "vault")))))
        assertFalse(saved.hasUnsatisfiedSecret("need-1", "p:x", "ask-1"))
        val otherAsk = read.copy(work = WorkOverview(emptyList(), emptyList(), needs = listOf(need.copy(id = "need-2"))))
        assertFalse(otherAsk.hasUnsatisfiedSecret("need-1", "p:x", "ask-1"))
    }

    @Test fun postDetectionPutIsRecordedButStalePutIsNot() {
        // awaitWorkBoard() detected Shepherdr on this connection: the caller's pre-read state had
        // boardApi None, but the read is current against the live state.
        val detected = shepherdr.copy(connectionId = 2)
        assertTrue(canRecordRead(2, detected.boardApi, detected, null))
        // A read from the old connection is dropped after a reconnect, even with the same source.
        assertFalse(canRecordRead(2, detected.boardApi, detected.copy(connectionId = 3), null))
        // A read from the old source is dropped after a source switch on the same connection.
        val switched = detected.copy(machine = machine.copy(taskSource = Machine.TASK_SHP))
        assertFalse(canRecordRead(2, detected.boardApi, switched, null))
        // Never overwrite a newer connection's read.
        assertFalse(canRecordRead(2, detected.boardApi, detected, BoardLists.Read(WorkOverview(emptyList(), emptyList()), connectionId = 3)))
    }

    @Test fun failuresAreKeptForTheCurrentOriginAndNeverOlder() {
        val api = shepherdr.boardApi
        // A first read failing has no board to show, but its problem is recorded.
        val first = failedRead(null, "timeout", 2, api)!!
        assertEquals(null, first.work)
        assertEquals("timeout", first.problem)
        assertEquals(2L, first.connectionId)
        assertFalse(first.sameBoard(shepherdr))
        // A failure on the connection that produced the read keeps that board, with the problem.
        val kept = failedRead(read, "timeout", 2, api)!!
        assertTrue(kept.work === read.work)
        assertEquals("timeout", kept.problem)
        assertEquals(2L, kept.connectionId)
        // A failure after reconnect keeps the older board for display, still read-only.
        val older = failedRead(read, "timeout", 3, api)!!
        assertEquals(2L, older.connectionId)
        assertEquals("timeout", older.problem)
        assertFalse(older.sameBoard(shepherdr.copy(connectionId = 3)))
        // A failure of another board source shows no task board at all.
        val other = failedRead(read, "timeout", 2, com.makefunstuff.herdr.core.board.BoardApi.Shp)!!
        assertEquals(null, other.work)
        assertEquals("timeout", other.problem)
        // An old connection's failure never marks a newer read as failed.
        assertEquals(null, failedRead(BoardLists.Read(read.work, null, connectionId = 3, boardApi = api), "timeout", 2, api))
    }

    @Test fun afterAReconnectTheOldReadShowsButDoesNotAct() {
        val reconnected = shepherdr.copy(connectionId = 3)
        assertTrue(read.sameSource(reconnected))
        assertFalse(read.sameBoard(reconnected))
        // A failed read keeps the last board on screen: it is still this connection's.
        assertTrue(read.copy(problem = "The board took too long to answer").sameBoard(shepherdr))
        // A read with no board in it has no cards to act on.
        assertFalse(BoardLists.Read(null, "Couldn't read the board", shepherdr.connectionId, shepherdr.boardApi).sameBoard(shepherdr))
    }
}
