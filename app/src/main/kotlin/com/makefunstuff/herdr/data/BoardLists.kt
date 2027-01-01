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
     * state from before the read, so one that answers late can't pass for a newer connection's or
     * another source's.
     */
    fun put(machineId: String, work: WorkOverview, state: HostState) {
        readAt[machineId] = now()
        _lists.update { it + (machineId to Read(work, connectionId = state.connectionId, boardApi = state.boardApi)) }
        onBoard(machineId, work)
    }

    /** Whether [machineId]'s cards come from the board [state] runs now, on its connection ([Read.sameBoard]). */
    fun sameBoard(machineId: String, state: HostState): Boolean = _lists.value[machineId]?.sameBoard(state) == true

    /** Whether [machineId]'s last successful read belongs to this exact connection and board source. */
    fun isCurrent(machineId: String, state: HostState): Boolean {
        val read = _lists.value[machineId] ?: return false
        return read.work != null && read.problem == null && read.connectionId == state.connectionId && read.boardApi == state.boardApi
    }

    /** Reads every connected machine's board now, side by side; one read within [freshMs] is left as it is. */
    suspend fun readAll(freshMs: Long = 3_000) = coroutineScope {
        val t = now()
        hosts.hosts.value.filter { it.online && it.hasBoard && t - (readAt[it.machine.id] ?: 0L) >= freshMs }
            .map { h -> async { read(h.machine.id) } }.awaitAll()
        Unit
    }

    /** Reads [machineId]'s board now, unless it was read within [freshMs]: for a screen about one machine. */
    suspend fun readOne(machineId: String, freshMs: Long = 3_000) {
        if (now() - (readAt[machineId] ?: 0L) >= freshMs) read(machineId)
    }

    private suspend fun read(machineId: String) {
        try {
            val session = hosts.session(machineId) ?: return
            // Capture the connection before the request; a slower old read must not become current
            // after a reconnect or a board-source switch. If detection changed the source on this
            // same connection, use the detected source for the read that follows it.
            val before = session.state.value
            val board = withTimeout(30_000) { session.awaitWorkBoard() }
            val after = session.state.value
            val state = if (after.connectionId == before.connectionId) after else before
            val work = withTimeout(30_000) { board.overview() }
            // A slow read from an old connection, or one overtaken by a newer read, is dropped:
            // recording it would make the newer board look stale until the next refresh.
            if (!canRecord(state.connectionId, session.state.value.connectionId, _lists.value[machineId]?.connectionId)) {
                return@read
            }
            put(machineId, work, state)
            onRead(machineId, work.tasks)
        } catch (e: CancellationException) {
            if (e !is kotlinx.coroutines.TimeoutCancellationException) throw e
            failed(machineId, "The board took too long to answer")
        } catch (t: Throwable) {
            failed(machineId, t.message ?: "Couldn't read the board")
        }
    }

    private fun canRecord(readConnection: Long, currentConnection: Long, existing: Long?): Boolean =
        readConnection == currentConnection && (existing == null || existing <= readConnection)

    private fun failed(machineId: String, problem: String) {
        _lists.update { lists ->
            val old = lists[machineId]
            lists + (machineId to Read(old?.work, problem, old?.connectionId, old?.boardApi))
        }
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
