package com.makefunstuff.herdr.data

import com.makefunstuff.herdr.core.board.BoardApi
import com.makefunstuff.herdr.core.board.WorkOverview
import com.makefunstuff.herdr.core.board.WorkTask
import com.makefunstuff.herdr.core.host.HostState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Every machine's task board (Shepherdr 3's or simple-herdr-projects') as the app last read it, for the Agents screen's Needs you list and
 * the Board tab. Read here ([readAll]) while one of them is on screen, and told of every other read
 * of a whole board (a machine's board screen).
 */
class BoardLists(
    private val hosts: HostManager,
    private val onRead: (String, List<WorkTask>) -> Unit = { _, _ -> },
    /** Every board read or put, wherever in the app. */
    private val onBoard: (String, WorkOverview) -> Unit = { _, _ -> },
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** One board as Shepherdr sent it ([work], null before one was read); [problem] when the last read failed (the board is then the read before). */
    data class Read(
        val work: WorkOverview?,
        val problem: String? = null,
        val connectionId: Long? = null,
        val boardApi: BoardApi? = null,
    ) {
        val tasks: List<WorkTask> get() = work?.tasks.orEmpty()

        /** Whether this read came from the kind of board [state]'s machine runs now (shp's or Shepherdr's). */
        fun sameSource(state: HostState): Boolean = boardApi != null && boardApi::class == state.boardApi::class

        /** [sameSource], on the connection [state] is on: what an action on one of its cards needs. */
        fun sameBoard(state: HostState): Boolean = work != null && sameSource(state) && connectionId == state.connectionId

        /**
         * Whether this read is still the one a card opened against [state] came from: the same
         * connection [connectionId] and the same kind of board [boardApi]. A re-read (or a reconnect)
         * that answered since is another read, even if it is this connection's.
         */
        fun sameOrigin(state: HostState, connectionId: Long?, boardApi: BoardApi?): Boolean =
            connectionId != null && boardApi != null &&
                state.connectionId == connectionId && state.boardApi::class == boardApi::class &&
                this.connectionId == connectionId && this.boardApi?.let { it::class } == boardApi::class

        /** Whether this read still holds the unsatisfied secret ask [askId] on [chat] for need [needId]. */
        fun hasUnsatisfiedSecret(needId: String, chat: String, askId: String): Boolean =
            work?.needs?.any { need ->
                need.id == needId && need.chat == chat &&
                    need.secret?.let { it.id == askId && it.saved == null } == true
            } == true
    }

    private val _lists = MutableStateFlow<Map<String, Read>>(emptyMap())
    /** When each board was last read, so two screens reading at once (a wide window's) don't read it twice. */
    private val readAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** By machine id; a machine never read isn't in it. */
    val lists: StateFlow<Map<String, Read>> = _lists.asStateFlow()

    /**
     * [machineId]'s task board, read somewhere in the app while its session stood as [state]: the
     * state from before the read, and the [boardApi] the board itself came from, so one that answers
     * late can't pass for a newer connection's or another source's.
     */
    fun put(machineId: String, work: WorkOverview, state: HostState, boardApi: BoardApi = state.boardApi) {
        // The live state decides whether this read is still current: `state` only names the
        // connection the read was made on (its boardApi may predate a detection done by the read).
        val session = hosts.session(machineId) ?: return
        val recorded = record(machineId, work, state.connectionId, boardApi, session)
        if (recorded) onBoard(machineId, work)
    }

    /** Atomically records a read if it is still this connection's and source's, and not older than a read kept. */
    private fun record(
        machineId: String,
        work: WorkOverview,
        connectionId: Long,
        boardApi: BoardApi,
        session: com.makefunstuff.herdr.core.host.HostSession,
    ): Boolean {
        var recorded = false
        _lists.update { lists ->
            // Reset on every attempt: update retries on contention, and a retry that rejects the
            // read must not leave an earlier attempt's true behind. Read the session's state live
            // on each attempt: a source switch may have committed since the last one.
            recorded = false
            val current = session.state.value
            val existing = lists[machineId]
            if (!canRecordRead(connectionId, boardApi, current, existing)) lists
            else {
                recorded = true
                lists + (machineId to Read(work, connectionId = connectionId, boardApi = boardApi))
            }
        }
        if (recorded) readAt[machineId] = now()
        return recorded
    }

    private fun canRecord(machineId: String, connectionId: Long, boardApi: BoardApi, current: HostState, existing: Read?): Boolean =
        canRecordRead(connectionId, boardApi, current, existing)

    /** Whether [machineId]'s cards come from the board [state] runs now, on its connection ([Read.sameBoard]). */
    fun sameBoard(machineId: String, state: HostState): Boolean = _lists.value[machineId]?.sameBoard(state) == true

    /** Whether [machineId]'s last successful read belongs to this exact connection and board source. */
    fun isCurrent(machineId: String, state: HostState): Boolean {
        val read = _lists.value[machineId] ?: return false
        // By source class, not version: a Shepherdr update on this connection is still its board.
        return read.sameBoard(state) && read.problem == null
    }

    /**
     * Reads every connected machine's board now, side by side; one read within [freshMs] is left as
     * it is. A machine whose cached board is not from its current connection and source is always read:
     * the throttle must not hold a reconnect or a source switch back until it expires.
     */
    suspend fun readAll(freshMs: Long = 3_000) = coroutineScope {
        val t = now()
        hosts.hosts.value.filter {
            it.online && it.hasBoard && (!isCurrent(it.machine.id, it) || t - (readAt[it.machine.id] ?: 0L) >= freshMs)
        }.map { h -> async { read(h.machine.id) } }.awaitAll()
        Unit
    }

    /** Reads [machineId]'s board now, unless its current board was read within [freshMs]: for a screen about one machine. */
    suspend fun readOne(machineId: String, freshMs: Long = 3_000) {
        val state = hosts.session(machineId)?.state?.value
        if (state == null || !isCurrent(machineId, state) || now() - (readAt[machineId] ?: 0L) >= freshMs) read(machineId)
    }

    private suspend fun read(machineId: String) {
        val session = hosts.session(machineId) ?: return
        // What the read starts on: a failure or a slow answer is stamped only while the session
        // still stands on this connection and source (switching the task source keeps the id).
        val before = session.state.value
        var originConnection = before.connectionId
        var originBoardApi: BoardApi = before.boardApi
        try {
            val board = withTimeout(30_000) { session.awaitWorkBoard() }
            val boardApi = board.api
            val after = session.state.value
            // The connection the board will run on: read after awaitWorkBoard(), which may have
            // reconnected. A source switch between detection and here makes this read unusable.
            originBoardApi = boardApi
            originConnection = after.connectionId
            if (after.boardApi::class != boardApi::class) return
            val work = withTimeout(30_000) { board.overview() }
            // Record the board under the source the board itself came from, only while the session
            // is still on that connection and source (a switch or reconnect during overview() drops it).
            val recorded = record(machineId, work, originConnection, boardApi, session)
            if (recorded) {
                onBoard(machineId, work)
                onRead(machineId, work.tasks)
            }
        } catch (e: CancellationException) {
            if (e !is kotlinx.coroutines.TimeoutCancellationException) throw e
            failed(machineId, "The board took too long to answer", session, originConnection, originBoardApi)
        } catch (t: Throwable) {
            failed(machineId, t.message ?: "Couldn't read the board", session, originConnection, originBoardApi)
        }
    }

    private fun failed(machineId: String, problem: String, session: com.makefunstuff.herdr.core.host.HostSession, connectionId: Long, boardApi: BoardApi) {
        _lists.update { lists ->
            // Check the session live on each attempt: a source switch may have committed meanwhile.
            val current = session.state.value
            if (current.connectionId != connectionId || current.boardApi::class != boardApi::class) return@update lists
            val entry = failedRead(lists[machineId], problem, connectionId, boardApi) ?: return@update lists
            lists + (machineId to entry)
        }
    }
}

/**
 * Whether a read from [connectionId] of a board [boardApi] may be recorded over [existing]:
 * only while the session [current] still stands on that connection and that source (a switch of
 * board source leaves the connection id unchanged), and never over a newer connection's read.
 */
internal fun canRecordRead(connectionId: Long, boardApi: BoardApi, current: HostState, existing: BoardLists.Read?): Boolean {
    if (connectionId != current.connectionId || boardApi::class != current.boardApi::class) return false
    val kept = existing?.connectionId
    return kept == null || kept <= connectionId
}

/**
 * The read to keep when a read of [boardApi] on [connectionId] failed, or null when [old] is a
 * newer connection's read (never marked with an old failure). The last board of the same source is
 * kept for display — under its own connection when that was an older one, so its cards stay
 * read-only — and with no board of this source there is only the failure to show.
 */
internal fun failedRead(old: BoardLists.Read?, problem: String, connectionId: Long, boardApi: BoardApi): BoardLists.Read? {
    if (old?.connectionId != null && old.connectionId > connectionId) return null
    val sameSourceOld = old != null && old.boardApi?.let { it::class } == boardApi::class
    return when {
        // This read: keep the last board under it (if any) and the failure.
        sameSourceOld && old!!.connectionId == connectionId -> BoardLists.Read(old.work, problem, connectionId, boardApi)
        // Same board source, older connection: keep its board visible but read-only (sameBoard is false).
        sameSourceOld -> BoardLists.Read(old!!.work, problem, old.connectionId, old.boardApi)
        // No earlier read, or one from another source: there is no board to show.
        else -> BoardLists.Read(null, problem, connectionId, boardApi)
    }
}

/**
 * Which finish of each agent the phone has shown ([com.makefunstuff.herdr.core.home.HomeAgent.finish],
 * by `machine/pane`): a finished agent is "new" on the Agents screen until its chat is opened here,
 * swiped right, or Mark all seen is pressed, or it is looked at on herdr's own screen (herdr then says idle).
 */
class SeenStore(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), Long.serializer())
    private val _marks = MutableStateFlow(load())
    val marks: StateFlow<Map<String, Long>> = _marks.asStateFlow()

    /** [machineId]'s [paneId] seen at its finish [finish]. */
    fun mark(machineId: String, paneId: String, finish: Long) = set(_marks.value + ("$machineId/$paneId" to finish))

    @Synchronized
    fun set(marks: Map<String, Long>) {
        if (marks == _marks.value) return
        _marks.value = marks
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(serializer, marks))
            tmp.renameTo(file)
        }
    }

    private fun load(): Map<String, Long> =
        runCatching { if (file.exists()) json.decodeFromString(serializer, file.readText()) else null }.getOrNull() ?: emptyMap()
}
