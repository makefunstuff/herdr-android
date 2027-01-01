package com.makefunstuff.herdr.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.makefunstuff.herdr.LocalPanes
import com.makefunstuff.herdr.Routes
import com.makefunstuff.herdr.core.board.CardAnswer
import com.makefunstuff.herdr.core.board.WorkBoard
import com.makefunstuff.herdr.core.board.WorkOverview
import com.makefunstuff.herdr.core.board.WorkSpace
import com.makefunstuff.herdr.core.board.WorkStatus
import com.makefunstuff.herdr.core.board.WorkTask
import com.makefunstuff.herdr.core.guard.Guarded
import com.makefunstuff.herdr.core.host.HostSession
import com.makefunstuff.herdr.ui.common.EmptyState
import com.makefunstuff.herdr.ui.common.LocalContainer
import com.makefunstuff.herdr.ui.common.LocalGuard
import com.makefunstuff.herdr.ui.common.MarkdownText
import com.makefunstuff.herdr.ui.common.Pill
import com.makefunstuff.herdr.ui.common.detail
import com.makefunstuff.herdr.ui.common.label
import com.makefunstuff.herdr.ui.common.toast
import com.makefunstuff.herdr.ui.design.BarIcon
import com.makefunstuff.herdr.ui.design.ErrorMessage
import com.makefunstuff.herdr.ui.design.ErrorState
import com.makefunstuff.herdr.ui.design.HerdrChip
import com.makefunstuff.herdr.ui.design.HerdrFab
import com.makefunstuff.herdr.ui.design.HerdrField
import com.makefunstuff.herdr.ui.design.HerdrIcons
import com.makefunstuff.herdr.ui.design.HerdrShapes
import com.makefunstuff.herdr.ui.design.HerdrTopBar
import com.makefunstuff.herdr.ui.design.LoadingState
import com.makefunstuff.herdr.ui.design.Notice
import com.makefunstuff.herdr.ui.design.PrimaryButton
import com.makefunstuff.herdr.ui.design.QuietCard
import com.makefunstuff.herdr.ui.design.SectionHeading
import com.makefunstuff.herdr.ui.design.StateBlock
import com.makefunstuff.herdr.ui.design.StatusBadge
import com.makefunstuff.herdr.ui.design.confirmTap
import com.makefunstuff.herdr.ui.theme.CodeStyle
import com.makefunstuff.herdr.ui.theme.Herdr
import com.makefunstuff.herdr.ui.theme.Space
import com.makefunstuff.herdr.ui.theme.tone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The board's colour for this status, in the current theme. */
@Composable
@ReadOnlyComposable
fun WorkStatus.color(): Color = Herdr.colors.tone(tone)

/** What a person is part-way through on a Shepherdr 3 board: closing a task, adding one. */
private sealed interface WorkPending {
    data class Close(val task: WorkTask) : WorkPending
    data object Add : WorkPending
}

/**
 * The work board on one machine: Shepherdr 3's, or simple-herdr-projects' over SSH ([WorkBoardScreen]). With
 * [alone], [openTask] was opened from elsewhere (the Tasks tab): closing it goes back there. With [accept] (its
 * Finished alert), its Accept card opens over it while it is Ready.
 */
@Composable
fun BoardScreen(nav: NavController, machineId: String, openTask: String? = null, alone: Boolean = false, accept: Boolean = false) {
    val session = LocalContainer.current.hosts.session(machineId)
    if (session == null) {
        EmptyState("Machine not found", "It may have been removed.")
        return
    }
    val state by session.state.collectAsStateWithLifecycle()
    when {
        state.hasBoard -> WorkBoardScreen(nav, session, machineId, openTask, alone, accept)
        state.online && !state.boardChecked -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingState("Looking for a task board") }
        else -> EmptyState(
            "No work board",
            when (state.machine.taskSource) {
                com.makefunstuff.herdr.core.ssh.Machine.TASK_SHP ->
                    "simple-herdr-projects is chosen for this machine, but shp isn't on it."
                com.makefunstuff.herdr.core.ssh.Machine.TASK_SHEPHERDR ->
                    "Shepherdr 3 is chosen for this machine, but it isn't answering."
                else -> "Neither shp nor Shepherdr 3 is running on ${state.machine.label}. Its tasks show here once one is."
            },
            icon = HerdrIcons.SquareKanban,
        )
    }
}

/**
 * A machine's board, as [BoardScreen] shows it there: what needs you first (tasks that ask or wait, then those
 * ready to merge, then coordinators that ask), then each space's tasks, done ones folded away. Shepherdr 3's is
 * kept current from its live link, or read every few seconds; simple-herdr-projects' is read over SSH.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkBoardScreen(
    nav: NavController,
    session: HostSession,
    machineId: String,
    openTask: String? = null,
    alone: Boolean = false,
    accept: Boolean = false,
) {
    val container = LocalContainer.current
    val panes = LocalPanes.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guard = LocalGuard.current
    val view = LocalView.current
    val owner = LocalLifecycleOwner.current
    val state by session.state.collectAsStateWithLifecycle()
    // Which board it is: shp's or Shepherdr's. Switched, the other one's tasks are not shown as this one's.
    val sourceKind = state.boardApi::class
    var board by remember(sourceKind) { mutableStateOf(container.boards.lists.value[machineId]?.takeIf { it.sameSource(state) }?.work) }
    var problem by remember(sourceKind) { mutableStateOf<String?>(null) }
    var loaded by remember(sourceKind) { mutableStateOf(board != null) }
    var openId by rememberSaveable { mutableStateOf(openTask) }
    var pending by remember { mutableStateOf<WorkPending?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var refusal by remember { mutableStateOf<String?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    val readNow = remember { Channel<Unit>(Channel.CONFLATED) }

    /** [o], read from a board [api] while the session stood as [from]: another source or connection is dropped. */
    fun got(o: WorkOverview, from: com.makefunstuff.herdr.core.host.HostState, api: com.makefunstuff.herdr.core.board.BoardApi) {
        val now = session.state.value
        if (api::class != now.boardApi::class || from.connectionId != now.connectionId) return
        board = o
        problem = null
        loaded = true
        container.boards.put(machineId, o, from, api)
        container.tally.tasks(machineId, o.tasks)
    }

    // Followed while the screen is in front: the live link's snapshots, and a read now after an action.
    LaunchedEffect(machineId, state.online, state.connectionId, sourceKind) {
        if (!state.online) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            coroutineScope {
                launch {
                    for (x in readNow) runCatching {
                        val b = session.awaitWorkBoard()
                        val from = session.state.value
                        if (from.boardApi::class != b.api::class) return@runCatching null
                        val o = b.overview()
                        // A reconnect or source switch while it read makes this answer unusable.
                        val after = session.state.value
                        if (after.connectionId != from.connectionId || after.boardApi::class != b.api::class) null
                        else Triple(o, from, b.api)
                    }.onSuccess { r -> if (r != null) got(r.first, r.second, r.third) }
                }
                while (true) {
                    try {
                        val b = session.awaitWorkBoard()
                        val from = session.state.value
                        if (from.boardApi::class != b.api::class) {
                            delay(500)
                            continue
                        }
                        // Read the session state as each snapshot arrives: the flow reconnects on
                        // its own, so the state from before the flow could stay stale forever.
                        b.overviews().collect { snapshot -> got(snapshot, session.state.value, b.api) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        problem = t.message ?: "Couldn't read the board"
                        loaded = true
                    }
                    delay(4_000)
                }
            }
        }
    }

    fun act(what: String, task: WorkTask?, approves: Boolean = false, run: suspend (WorkBoard) -> String) {
        if (busy != null) return
        busy = listOfNotNull(what, task?.name).joinToString(" · ")
        if (approves) view.confirmTap()
        scope.launch {
            runCatching { run(session.awaitWorkBoard()) }
                .onSuccess { context.toast(it.ifEmpty { "Done" }) }
                .onFailure { refusal = it.message ?: "Shepherdr refused" }
            busy = null
            readNow.trySend(Unit)
        }
    }

    /** The Ready task whose Accept card is up. */
    var acceptFor by remember(sourceKind) { mutableStateOf<WorkTask?>(null) }
    // Shepherdr's Accept: its card first, which says what you approve; the fingerprint then.
    fun merge(t: WorkTask) {
        acceptFor = t
    }
    // From a task's Finished alert: its Accept card, once, as soon as the board says it is Ready.
    var acceptAsked by rememberSaveable { mutableStateOf(accept) }
    LaunchedEffect(board, acceptAsked) {
        if (!acceptAsked) return@LaunchedEffect
        val t = board?.tasks?.firstOrNull { it.id == openTask } ?: return@LaunchedEffect
        if (t.status == WorkStatus.Ready) acceptFor = t
        acceptAsked = false
    }
    fun answer(a: CardAnswer, t: WorkTask) = act("Answering", t) { it.answer(a).ifEmpty { "Answered" } }
    /** [space]'s coordinator chat; the home space's without one. */
    fun openCoordinator(space: String? = null) {
        val route = Routes.coordinator(machineId, space)
        nav.navigate(route)
    }

    val o = board
    val source = when (state.boardApi) {
        is com.makefunstuff.herdr.core.board.BoardApi.V2 -> "Shepherdr"
        com.makefunstuff.herdr.core.board.BoardApi.Shp -> "simple-herdr-projects"
        else -> "No board"
    }
    val needsYou = o?.needsYou.orEmpty()
    // A space whose coordinator has a question open for you.
    val asking = o?.spaces.orEmpty().filter { it.asks }
    val done = o?.tasks.orEmpty().filter { it.status == WorkStatus.Done }
    val many = (o?.spaces?.size ?: 0) > 1
    fun spaceName(id: String) = o?.spaces?.firstOrNull { it.id == id }?.name.orEmpty()

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Herdr.colors.ground,
            topBar = {
                HerdrTopBar(
                    "Tasks",
                    subtitle = "${state.machine.label} · ${if (o == null) source else "${needsYou.size + asking.size} need you"}",
                    onBack = { nav.popBackStack() },
                ) {
                    if (state.onShepherdr) BarIcon(HerdrIcons.MessagesSquare, "Assistant chat", { openCoordinator() })
                    BarIcon(HerdrIcons.RefreshCw, "Read the board again", { readNow.trySend(Unit) })
                }
            },
            floatingActionButton = { if (o != null && state.onShepherdr) HerdrFab(null, "Add a task") { pending = WorkPending.Add } },
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                busy?.let { BusyLine(it) }
                when {
                    !state.online -> EmptyState(state.status.label(), state.status.detail() ?: "Waiting for ${state.machine.label}…", icon = HerdrIcons.Monitor)
                    !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingState("Reading the board on ${state.machine.label}") }
                    o == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ErrorState("The board isn't answering", problem.orEmpty(), onRetry = { readNow.trySend(Unit) })
                    }
                    else -> PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = { scope.launch { refreshing = true; readNow.trySend(Unit); delay(900); refreshing = false } },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = 96.dp),
                            // Compact rows, close together: about twice as many as cards fit a screen.
                            verticalArrangement = Arrangement.spacedBy(Space.xxs),
                        ) {
                            problem?.let { p -> item(key = "problem") { ErrorMessage(p, Modifier.padding(vertical = Space.xs), onRetry = { readNow.trySend(Unit) }) } }
                            if (needsYou.isNotEmpty() || asking.isNotEmpty()) {
                                item(key = "h-needs") { SectionHeading("Needs you · ${needsYou.size + asking.size}", top = Space.xs) }
                                items(needsYou, key = { "n-${it.id}" }) { t ->
                                    WorkTaskRow(t, space = if (many) spaceName(t.space) else "", onOpen = { openId = t.id })
                                }
                                items(asking, key = { "a-${it.id}" }) { s -> CoordinatorAsksRow(s, onOpen = { openCoordinator(s.id) }) }
                            }
                            o.spaces.forEach { s ->
                                val open = o.tasksIn(s.id).filter { !it.status.needsYou && it.status != WorkStatus.Done }
                                if (open.isEmpty() && !s.unreachable) return@forEach
                                item(key = "h-${s.id}") {
                                    // Shepherdr's space heading opens its coordinator's chat; shp has no Assistant.
                                    val label = listOfNotNull(s.name, open.size.takeIf { it > 0 }?.toString(), "can't be reached".takeIf { s.unreachable }).joinToString(" · ")
                                    if (state.onShepherdr) SectionHeading(
                                        label,
                                        Modifier.clickable(onClickLabel = "Open ${s.name}'s Assistant chat") { openCoordinator(s.id) }.heightIn(min = 48.dp),
                                        top = Space.m,
                                        trailing = { Icon(HerdrIcons.MessagesSquare, null, tint = Herdr.colors.muted, modifier = Modifier.size(18.dp)) },
                                    ) else SectionHeading(label, top = Space.m)
                                }
                                items(open, key = { it.id }) { t -> WorkTaskRow(t, onOpen = { openId = t.id }) }
                            }
                            // Tasks no space works in (queued or to do in a task list of their own): under their list's name.
                            o.tasks.filter { t -> !t.status.needsYou && t.status != WorkStatus.Done && o.spaces.none { it.id == t.space } }
                                .groupBy { it.listName.ifEmpty { "Other tasks" } }.forEach { (list, ts) ->
                                    item(key = "l-$list") { SectionHeading("$list · ${ts.size}", top = Space.m) }
                                    items(ts, key = { "l-${it.id}" }) { t -> WorkTaskRow(t, onOpen = { openId = t.id }) }
                                }
                            if (needsYou.isEmpty() && asking.isEmpty() && o.tasks.none { it.status != WorkStatus.Done }) item(key = "empty") {
                                StateBlock(
                                    HerdrIcons.SquareKanban, "Nothing open",
                                    if (state.onShepherdr) "Add a task with +, or ask a space's Assistant." else "Tasks appear here as simple-herdr-projects has them.",
                                    Modifier.padding(top = Space.xxl),
                                )
                            }
                            if (done.isNotEmpty()) {
                                item(key = "h-done") {
                                    SectionHeading(
                                        "Done · ${done.size}",
                                        Modifier.clickable(onClickLabel = if (showDone) "Hide done tasks" else "Show done tasks") { showDone = !showDone }.heightIn(min = 48.dp),
                                        top = Space.m,
                                        trailing = {
                                            Icon(if (showDone) HerdrIcons.ChevronUp else HerdrIcons.ChevronDown, null, tint = Herdr.colors.muted, modifier = Modifier.size(20.dp))
                                        },
                                    )
                                }
                                if (showDone) items(done, key = { "d-${it.id}" }) { t ->
                                    WorkTaskRow(t, space = if (many) spaceName(t.space) else "", onOpen = { openId = t.id })
                                }
                            }
                        }
                    }
                }
            }
        }

        val open = o?.tasks?.firstOrNull { it.id == openId }
        // simple-herdr-projects' tasks show their own screen: its worker's chat, asks and Accept.
        if (openId != null && open != null && state.boardApi is com.makefunstuff.herdr.core.board.BoardApi.Shp) {
            ShpTaskScreen(
                session, machineId, open, space = spaceName(open.space), busy = busy,
                onBack = { if (alone && openId == openTask) nav.popBackStack() else openId = null },
                backEnabled = true,
                onMerge = { merge(open) },
                onAnswer = { a -> answer(a, open) },
            )
        } else if (openId != null && open != null && open.chat.isNotEmpty()) {
            TaskChatScreen(
                nav, session, machineId, open, space = spaceName(open.space), busy = busy,
                onBack = { if (alone && openId == openTask) nav.popBackStack() else openId = null },
                backEnabled = true,
                onMerge = { merge(open) },
                onClose = { pending = WorkPending.Close(open) },
                artifacts = o?.artifacts,
                artifactsRead = o != null,
                onArtifact = { id, v -> nav.navigate(Routes.artifact(machineId, id, v)) },
                onArtifacts = if (o?.artifacts != null) ({ nav.navigate(Routes.artifacts(machineId, open.space)) }) else null,
            )
        } else if (openId != null && open != null) {
            WorkTaskScreen(
                session, open, space = spaceName(open.space), busy = busy,
                onBack = { if (alone && openId == openTask) nav.popBackStack() else openId = null },
                backEnabled = true,
                onMerge = { merge(open) },
                onClose = { pending = WorkPending.Close(open) },
                onAnswer = { a -> answer(a, open) },
            )
        }
        acceptFor?.let { t ->
            val board by produceState<WorkBoard?>(null, machineId) { value = runCatching { session.awaitWorkBoard() }.getOrNull() }
            if (state.boardApi is com.makefunstuff.herdr.core.board.BoardApi.Shp) ShpAcceptSheet(
                board, o?.tasks?.firstOrNull { it.id == t.id } ?: t, onDismiss = { acceptFor = null },
                onAccepted = { context.toast(it); readNow.trySend(Unit) },
                confirm = { run -> guard.run(Guarded.Merge, "Accept ${t.name}?", t.title) { view.confirmTap(); run() } },
            ) else AcceptSheet(
                board, o?.tasks?.firstOrNull { it.id == t.id } ?: t, onDismiss = { acceptFor = null },
                onProof = { id -> nav.navigate(Routes.artifact(machineId, id, null)) },
                onAccepted = { context.toast(it); readNow.trySend(Unit); container.changes.accepted(machineId, t) },
                confirm = { run -> guard.run(Guarded.Merge, "Accept ${t.name}?", t.title) { view.confirmTap(); run() } },
            )
        }
        when (val p = pending) {
            is WorkPending.Close -> BoardPanel(
                "Close ${p.task.name}?", onDismiss = { pending = null },
                buttons = {
                    PanelCancel { pending = null }
                    PrimaryButton("Close it") { pending = null; act("Closing", p.task) { it.close(p.task) } }
                },
            ) {
                Text(p.task.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    "It is marked done with nothing merged. Shepherdr refuses while it holds work main lacks.",
                    style = MaterialTheme.typography.bodyMedium, color = Herdr.colors.muted,
                )
            }
            WorkPending.Add -> if (o != null) AddWorkTaskPanel(
                o.spaces, onDismiss = { pending = null },
                onSend = { space, title, brief -> pending = null; act("Asking the Assistant", null) { it.addTask(space.id, title, brief) } },
            )
            null -> {}
        }
        refusal?.let { r ->
            BoardPanel("The board said no", onDismiss = { refusal = null }, accent = Herdr.colors.red, buttons = { PrimaryButton("OK") { refusal = null } }) {
                MarkdownText(r)
            }
        }
    }
}

/** The pull request's number in [pr]'s address, or null when it isn't one. */
internal fun prNumberOf(pr: String): String? =
    com.makefunstuff.herdr.core.github.PrRef.parse(pr)?.number?.toString()
        ?: Regex("""/pull/(\d+)(?:[/?#]|$)""").find(pr)?.groupValues?.get(1)
        ?: pr.trim().removePrefix("#").removePrefix("pr:").takeIf { it.matches(Regex("""^[1-9]\d*$""")) }

/** What the Add panel and Start work say about adding a task on Shepherdr 3. */
internal const val ADD_THROUGH_COORDINATOR =
    "Shepherdr makes tasks only through a space's Assistant: this sends it what you wrote, and it adds the task."

/**
 * [AddWorkTaskPanel] for [session]'s board from elsewhere (the Board tab): its spaces as last read, or read
 * now when they weren't yet.
 */
@Composable
internal fun AddWorkTask(session: HostSession, read: WorkOverview?, onDismiss: () -> Unit, onSend: (WorkSpace, String, String) -> Unit) {
    val spaces by produceState(read?.spaces, session.machine.id) {
        if (value == null) value = runCatching { session.awaitWorkBoard().overview().spaces }.getOrDefault(emptyList())
    }
    val l = spaces
    if (l == null || l.isEmpty()) BoardPanel("Add a task", onDismiss, buttons = { PanelCancel(onDismiss) }) {
        if (l == null) LoadingState("Reading ${session.machine.label}'s spaces") else ErrorMessage("Shepherdr didn't say which spaces it has")
    } else AddWorkTaskPanel(l, onDismiss, onSend)
}

/**
 * Adding a task on a Shepherdr 3 board: which space, a title and a brief. Sent to that space's
 * coordinator as a message, which makes the task; the panel says so.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddWorkTaskPanel(spaces: List<WorkSpace>, onDismiss: () -> Unit, onSend: (WorkSpace, String, String) -> Unit) {
    // The first space that isn't a home space: where work on a repo usually goes.
    var chosen by rememberSaveable { mutableStateOf((spaces.firstOrNull { !it.home } ?: spaces.firstOrNull())?.id) }
    var title by rememberSaveable { mutableStateOf("") }
    var brief by rememberSaveable { mutableStateOf("") }
    val space = spaces.firstOrNull { it.id == chosen }
    BoardPanel(
        "Add a task", onDismiss,
        buttons = {
            PanelCancel(onDismiss)
            PrimaryButton("Send to the Assistant", enabled = space != null && title.isNotBlank()) { space?.let { onSend(it, title.trim(), brief.trim()) } }
        },
    ) {
        Notice(ADD_THROUGH_COORDINATOR, icon = HerdrIcons.MessagesSquare)
        if (spaces.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            spaces.forEach { s -> HerdrChip(s.name, selected = s.id == chosen, onClick = { chosen = s.id }) }
        }
        HerdrField(title, { title = it }, label = "Title", singleLine = true, modifier = Modifier.fillMaxWidth())
        HerdrField(brief, { brief = it }, label = "Brief", minLines = 4, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("What should be done, and how you'll know it's done") })
    }
}
