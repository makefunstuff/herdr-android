package com.makefunstuff.herdr.ui.agents

import com.makefunstuff.herdr.core.hc.HcMapping
import com.makefunstuff.herdr.core.github.PrRef
import com.makefunstuff.herdr.ui.board.github
import com.makefunstuff.herdr.ui.manage.ExplainSheet
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.platform.LocalView
import com.makefunstuff.herdr.ui.design.confirmTap
import com.makefunstuff.herdr.ui.common.copyToClipboard
import com.makefunstuff.herdr.core.chat.OptionRole
import com.makefunstuff.herdr.core.guard.Guarded

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import com.makefunstuff.herdr.core.home.HomeBoard
import com.makefunstuff.herdr.ui.design.HerdrChip
import com.makefunstuff.herdr.ui.design.HerdrSheet
import com.makefunstuff.herdr.ui.design.SheetTitle
import com.makefunstuff.herdr.ui.design.LoadingState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.makefunstuff.herdr.LocalPanes
import com.makefunstuff.herdr.Routes
import com.makefunstuff.herdr.core.board.CardAnswer
import com.makefunstuff.herdr.core.board.WorkCard
import com.makefunstuff.herdr.core.board.WorkStatus
import com.makefunstuff.herdr.core.board.WorkTask
import com.makefunstuff.herdr.core.chat.AgentInput
import com.makefunstuff.herdr.core.chat.BlockedPrompt
import com.makefunstuff.herdr.core.home.AgentRow
import com.makefunstuff.herdr.core.home.Home
import com.makefunstuff.herdr.core.home.HomeAgent
import com.makefunstuff.herdr.core.home.Waiting
import com.makefunstuff.herdr.core.push.Alerts
import com.makefunstuff.herdr.ui.board.BoardPanel
import com.makefunstuff.herdr.ui.board.PanelCancel
import com.makefunstuff.herdr.ui.board.ReadBoards
import com.makefunstuff.herdr.ui.board.prNumberOf
import com.makefunstuff.herdr.ui.board.rememberBoardProblems
import com.makefunstuff.herdr.ui.board.rememberBoards
import com.makefunstuff.herdr.ui.code.code
import com.makefunstuff.herdr.ui.common.EmptyState
import com.makefunstuff.herdr.ui.common.LocalContainer
import com.makefunstuff.herdr.ui.common.MarkdownText
import com.makefunstuff.herdr.ui.common.StatusDot
import com.makefunstuff.herdr.ui.common.openUrl
import com.makefunstuff.herdr.ui.common.toast
import com.makefunstuff.herdr.ui.design.BarIcon
import com.makefunstuff.herdr.ui.design.ErrorMessage
import com.makefunstuff.herdr.ui.design.HerdrFab
import com.makefunstuff.herdr.ui.design.HerdrField
import com.makefunstuff.herdr.ui.design.HerdrIcons
import com.makefunstuff.herdr.ui.design.LocalBarDrawer
import com.makefunstuff.herdr.core.api.AgentStatus
import com.makefunstuff.herdr.ui.design.HerdrMenu
import com.makefunstuff.herdr.ui.design.HerdrTopBar
import com.makefunstuff.herdr.ui.design.MenuRow
import com.makefunstuff.herdr.ui.design.Notice
import com.makefunstuff.herdr.ui.design.PrimaryButton
import com.makefunstuff.herdr.ui.design.SecondaryButton
import com.makefunstuff.herdr.ui.design.QuietButton
import com.makefunstuff.herdr.ui.design.SectionHeading
import com.makefunstuff.herdr.ui.manage.AgentActionsSheet
import com.makefunstuff.herdr.ui.share.Ask
import com.makefunstuff.herdr.ui.theme.Herdr
import com.makefunstuff.herdr.ui.theme.Space
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Rows a resting section shows before "more". */
private const val FOLDED = 4



/** What is being said back from a card: an answer to an agent's question. */
private sealed interface Reply {
    val item: Waiting
    data class ToAgent(override val item: Waiting.Question, val prompt: com.makefunstuff.herdr.core.chat.BlockedPrompt? = null, val mode: ReplyMode = ReplyMode.Deny) : Reply
}

enum class ReplyMode { Deny, Custom }

/** What the board or the machine said no with; [retry] re-reads a status (never sends anything again). */
private data class Refusal(val words: String, val review: Waiting.Question? = null, val retry: (() -> Unit)? = null)

/**
 * The Tasks tab, as Shepherdr 3.1's Tasks list: a filter row, then what waits for you across
 * machines (each card with its answers: Yes, No and Reply for a question; the card's choices for a
 * task), the Ready tasks with Accept, then the work by status: at work, queued, to do, done. One
 * row per task: a task's agent is its row. Agents that work on no task are rows too, and swipe:
 * right marks one seen, left shows Pin. The + offers New task, the Assistant and
 * Start an agent. On a wide window it is the left pane ([com.makefunstuff.herdr.Panes]): what it
 * opens shows beside it, chosen here. [listState] comes from above, so it stays as the list moves
 * between the two layouts.
 */
@Composable
fun TasksScreen(
    nav: NavController,
    listState: LazyListState = rememberLazyListState(),
) {
    val container = LocalContainer.current
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val panes = LocalPanes.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hosts by container.hosts.hosts.collectAsStateWithLifecycle()
    val seen by container.seen.marks.collectAsStateWithLifecycle()
    val triage by container.triage.state.collectAsStateWithLifecycle()
    val push by container.push.state.collectAsStateWithLifecycle()
    val boards = rememberBoards()
    val boardProblems = rememberBoardProblems()
    val readNow = remember { Channel<Unit>(Channel.CONFLATED) }
    ReadBoards(readNow)
    // Beside a wide window's list: what is open in the middle, to show it chosen here.
    val entry by nav.currentBackStackEntryAsState()
    val inMiddle = if (panes.wide) entry?.let(::opened) else null
    // The agent whose long-press sheet is open, with the task it works on.
    var menuAgent by remember { mutableStateOf<Pair<HomeAgent, WorkTask?>?>(null) }
    // "Why this state?" asked from TalkBack's actions on a card.
    var why by remember { mutableStateOf<HomeAgent?>(null) }
    // The row swiped open on the left (Pin), by agent key: one at a time.
    var swiped by remember { mutableStateOf<String?>(null) }
    val triageActions = rememberTriageActions()
    var reply by remember { mutableStateOf<Reply?>(null) }
    var stagedAlways by remember { mutableStateOf(false) }
    val deckContentTop = remember { androidx.compose.runtime.mutableStateOf(Float.NaN) }
    var deckScrollNonce by remember { mutableStateOf(0) }
    val listBounds = remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var stagedKey by remember { mutableStateOf<String?>(null) }
    var refusal by remember { mutableStateOf<Refusal?>(null) }
    var deniedReplyKey by remember { mutableStateOf<String?>(null) }
    var draftBackup by remember { mutableStateOf<Pair<String, String>?>(null) }
    var allDone by rememberSaveable { mutableStateOf(false) }
    var allIdle by rememberSaveable { mutableStateOf(false) }
    // Cards answered here, by key, with how they stood; and the ones whose answer is on its way.
    val handled = remember { mutableStateMapOf<String, String>() }
    val answerWatchers = remember { mutableStateMapOf<String, Job>() }
    DisposableEffect(Unit) {
        onDispose {
            answerWatchers.values.forEach { it.cancel() }
            answerWatchers.clear()
        }
    }
    var queueRefreshPending by remember { mutableStateOf(false) }
    val busy = remember { mutableStateMapOf<String, String>() }
    val agents = remember(hosts) { HomeAgent.of(hosts.filter { it.machine.enabled }) }
    val home = remember(agents, boards, seen, triage, push.rules) { Home.of(agents, boards, seen, triage, push.rules) }
    /** A card as it stood when it was answered here, keyed by the live board need for tasks. */
    fun sig(w: Waiting): String = when (w) {
        is Waiting.Question -> "${w.agent.agent.stateChangeSeq}"
        is Waiting.Task -> "${w.task.status}|${w.task.line}|${w.task.age}|" +
            (boards.firstOrNull { it.machineId == w.machineId }?.work?.needs?.firstOrNull { it.task == w.task.id }?.id ?: "")
        is Waiting.Coordinator -> "asks"
        is Waiting.Secret -> "secret"
    }
    val askedCache = remember { mutableStateMapOf<String, Asked>() }
    fun cacheAsked(key: String, asked: Asked?) {
        if (asked != null) askedCache[key] = asked else askedCache.remove(key)
        if (asked?.prompt != null) container.promptIdentities[key] = asked.prompt.identity()
        else container.promptIdentities.remove(key)
    }
    /** The signature of a card as it stands now: a follow-up with a new prompt is never suppressed. */
    fun currentSig(w: Waiting): String = when (w) {
        is Waiting.Question -> {
            val key = "${w.agent.key}/${w.agent.agent.stateChangeSeq}"
            sig(w) + "|" + (container.promptIdentities[key] ?: askedCache[key]?.prompt?.identity().orEmpty())
        }
        else -> sig(w)
    }
    val needsYou = home.needsYou.filter { handled[it.key] != currentSig(it) }
    val showMachine = hosts.size > 1
    // A card answered here shows again once it changed and waits anew.
    LaunchedEffect(home.needsYou, handled.keys.toList()) {
        val now = home.needsYou.associate { it.key to currentSig(it) }
        handled.keys.filter { now[it] != handled[it] }.forEach { handled.remove(it) }
        handled.keys.filter { it !in now.keys }.forEach { handled.remove(it) }
        answerWatchers.keys.filter { it !in handled }.forEach { answerWatchers.remove(it)?.cancel() }
        val live = home.needsYou.filterIsInstance<Waiting.Question>().map { "${it.agent.key}/${it.agent.agent.stateChangeSeq}" }.toSet()
        (askedCache.keys + container.promptIdentities.keys).filter { it !in live }.forEach {
            askedCache.remove(it)
            container.promptIdentities.remove(it)
        }
        if (queueRefreshPending && handled.keys.all { key -> home.needsYou.none { it.key == key } }) {
            queueRefreshPending = false
        }
    }
    /** Watch one delivered answer briefly; never send another key while the same menu remains. */
    fun watchAnswer(q: Waiting.Question, expectedIdentity: String, expectedHandled: String) {
        answerWatchers[q.key]?.cancel()
        lateinit var watcher: Job
        watcher = scope.launch(start = CoroutineStart.LAZY) {
            try {
                lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                    // Only a read that showed the same blocked menu counts toward "it is still
                    // waiting"; failed reads back off and, if they never got an answer, are reported
                    // as unverified (with a Retry that only reads again).
                    var confirmedSame = 0
                    var failures = 0
                    var attempts = 0
                    while (attempts < 8 && confirmedSame < 4 && failures < 3) {
                        attempts++
                        if (handled[q.key] != expectedHandled) return@repeatOnLifecycle
                        val found = runCatching {
                            val session = container.hosts.session(q.machineId) ?: return@runCatching null
                            val text = session.awaitAgent(q.agent.agent.paneId, 5_000).read(q.agent.agent.paneId, lines = 40, visible = true)
                            val prompt = com.makefunstuff.herdr.core.chat.BlockedPrompt.parse(text)
                            val status = session.awaitAgent(q.agent.agent.paneId, 1_000).status(q.agent.agent.paneId)
                            Triple(prompt, status, text)
                        }.getOrNull()
                        if (found == null) {
                            failures++
                            delay(1_500L * failures)
                            continue
                        }
                        val (prompt, status, screen) = found
                        val cacheKey = "${q.agent.key}/${q.agent.agent.stateChangeSeq}"
                        val cachedIdentity = askedCache[cacheKey]?.prompt?.identity() ?: container.promptIdentities[cacheKey]
                        if ((prompt == null && askedCache[cacheKey] != null) || (prompt != null && prompt.identity() != cachedIdentity)) {
                            cacheAsked(cacheKey, if (prompt != null) Asked(prompt.question, prompt, screen) else null)
                        }
                        if (status != com.makefunstuff.herdr.core.api.AgentStatus.Blocked || prompt == null || prompt.identity() != expectedIdentity) {
                            queueRefreshPending = false
                            return@repeatOnLifecycle
                        }
                        confirmedSame++
                        delay(1_500)
                    }
                    if (handled[q.key] == expectedHandled) {
                        handled.remove(q.key)
                        queueRefreshPending = false
                        refusal = if (confirmedSame > 0) {
                            Refusal(
                                "Answer sent, but the same request is still waiting. Open chat to review it; it was not sent again.",
                                q,
                            )
                        } else Refusal(
                            "Couldn't check whether the answer went through. Retry only reads the agent's status; nothing is sent again.",
                            q,
                            retry = {
                                if (handled[q.key] == null) {
                                    handled[q.key] = expectedHandled
                                    queueRefreshPending = true
                                }
                                watchAnswer(q, expectedIdentity, expectedHandled)
                            },
                        )
                    }
                }
            } finally {
                if (answerWatchers[q.key] === watcher) answerWatchers.remove(q.key)
            }
        }
        answerWatchers[q.key] = watcher
        watcher.start()
    }

    /** Re-read a pane's prompt even when it left the filtered queue (a follow-up can be next). */
    fun refreshPrompt(q: Waiting.Question) {
        scope.launch {
            repeat(4) {
                if (!lifecycleOwner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return@launch
                val found = runCatching {
                    val session = container.hosts.session(q.machineId) ?: return@runCatching null
                    val text = session.awaitAgent(q.agent.agent.paneId, 5_000).read(q.agent.agent.paneId, lines = 40, visible = true)
                    Triple(com.makefunstuff.herdr.core.chat.BlockedPrompt.parse(text), session.awaitAgent(q.agent.agent.paneId, 1_000).status(q.agent.agent.paneId), text)
                }.getOrNull() ?: return@repeat
                val key = "${q.agent.key}/${q.agent.agent.stateChangeSeq}"
                val (prompt, status, screen) = found
                cacheAsked(key, if (prompt != null) Asked(prompt.question, prompt, screen) else null)
                if (status != com.makefunstuff.herdr.core.api.AgentStatus.Blocked) return@launch
                delay(1_500)
            }
        }
    }

    /** Suppressed questions stay under watch: a follow-up on the same sequence reappears. */
    LaunchedEffect(handled.keys.toList()) {
        while (true) {
            delay(10_000)
            handled.keys.filter { it.startsWith("agent/") }.forEach { key ->
                val agent = agents.firstOrNull { "agent/${it.key}" == key } ?: return@forEach
                if (agent.agent.agentStatus == AgentStatus.Blocked && agent.machineId in hosts.filter { it.machine.enabled && it.online }.map { h -> h.machine.id }) {
                    refreshPrompt(Waiting.Question(agent, null))
                }
            }
        }
    }

    val guard = com.makefunstuff.herdr.ui.common.LocalGuard.current
    val view = LocalView.current
    var askedNonce by remember { mutableStateOf(0) }

    fun invalidateAsked(q: Waiting.Question) {
        cacheAsked("${q.agent.key}/${q.agent.agent.stateChangeSeq}", null)
        askedNonce++
        PromptInvalidation.nonce++
    }

    fun press(q: Waiting.Question, prompt: BlockedPrompt, index: Int) {
        if (!isSimplePrompt(prompt)) { context.toast("Answer this one in the chat"); return }
        if (q.key in busy) return
        val label = prompt.options[index].label
        busy[q.key] = "Answering: $label"
        view.confirmTap()
        scope.launch {
            runCatching {
                val session = container.hosts.session(q.machineId) ?: error("This machine isn't in the app any more")
                val api = session.awaitAgent(q.agent.agent.paneId, 10_000)
                if (api.status(q.agent.agent.paneId) != com.makefunstuff.herdr.core.api.AgentStatus.Blocked) error("It isn't waiting any more.")
                if (HcMapping.address(q.agent.agent.paneId) != null) {
                    val core = session.awaitHerdrCore(paneId = q.agent.agent.paneId)
                    val pane = core.get(HcMapping.address(q.agent.agent.paneId)!!)
                    if ((pane.statusMs ?: pane.createdMs) != q.agent.agent.stateChangeSeq) error("The agent moved on. Look at it again.")
                } else {
                    val port = api as? com.makefunstuff.herdr.core.chat.ClassicAgentPort
                    val record = port?.record(q.agent.agent.paneId) ?: error("The agent is gone. Look at it again.")
                    if (record.agentStatus != com.makefunstuff.herdr.core.api.AgentStatus.Blocked) error("It isn't waiting any more.")
                    if (record.stateChangeSeq != q.agent.agent.stateChangeSeq) error("The agent moved on. Look at it again.")
                }
                AgentInput.choose(api, q.agent.agent.paneId, prompt, index, named = true)
                session.refresh()
            }
                .onSuccess {
                    val expectedHandled = "${q.agent.agent.stateChangeSeq}|${prompt.identity()}"
                    handled[q.key] = expectedHandled
                    queueRefreshPending = true
                    watchAnswer(q, prompt.identity(), expectedHandled)
                    container.inbox.dismiss(Alerts.agentTag(q.machineId, q.agent.agent.paneId))
                    context.toast("Answered: $label")
                }
                .onFailure {
                    queueRefreshPending = false
                    invalidateAsked(q)
                    stagedAlways = false; stagedKey = null
                    context.toast(it.message ?: "Couldn't answer")
                }
            busy.remove(q.key)
        }
    }

    /** An answer from the card; a permanent "always allow" asks for the fingerprint first, as on the chat's card and the notification. */
    fun answer(q: Waiting.Question, prompt: BlockedPrompt, index: Int) {
        if (prompt.requiresExplicitReview(index)) {
            context.toast("Review the full permission scope in the terminal before choosing")
            panes.open(nav, Routes.terminal(q.machineId, q.agent.agent.paneId))
            return
        }
        // A permanent grant, or any option carrying its own scope description, asks for the
        // fingerprint first with that scope visible.
        if (shouldGuardAlways(prompt, index)) {
            val scope = listOfNotNull(
                prompt.options[index].description?.takeIf { it.isNotBlank() }, prompt.evidenceSummary(),
            ).joinToString("; ")
            guard.run(Guarded.AlwaysAllow, "${prompt.options[index].label}?", scope) { press(q, prompt, index) }
        } else if (isAmbiguousApproval(prompt, index)) panes.open(nav, Routes.agent(q.machineId, q.agent.agent.paneId))
        else press(q, prompt, index)
    }

    fun say(r: Reply, text: String) {
        val q = (r as? Reply.ToAgent)?.item ?: return
        if (q.key in busy) return
        busy[q.key] = "Sending"
        val draftKey = com.makefunstuff.herdr.data.DraftStore.agent(q.machineId, q.agent.agent.paneId)
        val attempt = java.util.UUID.randomUUID().toString()
        var followUpSent = false
        // Keep each reply separate from the chat draft until recovery. No is not sent yet.
        if (r.mode == ReplyMode.Deny && text.isNotBlank()) container.drafts.addPendingReply(draftKey, attempt, text)
        scope.launch {
            runCatching {
                val session = container.hosts.session(q.machineId) ?: error("This machine isn't in the app any more")
                val api = session.awaitAgent(q.agent.agent.paneId, 10_000)
                val prompt = r.prompt ?: error("Answer this one in the chat")
                val live = AgentInput.promptNow(api, q.agent.agent.paneId)
                if (!prompt.same(live)) error("The question changed. Look at it again before sending.")
                if (api.status(q.agent.agent.paneId) != com.makefunstuff.herdr.core.api.AgentStatus.Blocked) error("It isn't waiting any more.")
                if (HcMapping.address(q.agent.agent.paneId) != null) {
                    val core = session.awaitHerdrCore(paneId = q.agent.agent.paneId)
                    val pane = core.get(HcMapping.address(q.agent.agent.paneId)!!)
                    if ((pane.statusMs ?: pane.createdMs) != q.agent.agent.stateChangeSeq) error("The agent moved on. Look at it again.")
                } else {
                    val port = api as? com.makefunstuff.herdr.core.chat.ClassicAgentPort
                    val record = port?.record(q.agent.agent.paneId) ?: error("The agent is gone. Look at it again.")
                    if (record.agentStatus != com.makefunstuff.herdr.core.api.AgentStatus.Blocked) error("It isn't waiting any more.")
                    if (record.stateChangeSeq != q.agent.agent.stateChangeSeq) error("The agent moved on. Look at it again.")
                }
                val tellIndex = prompt?.options?.indices?.firstOrNull { prompt.role(it) == OptionRole.TellInstead }
                val customIndex = prompt?.customIndex
                if (prompt == null || (r.mode == ReplyMode.Deny && tellIndex == null) || (r.mode == ReplyMode.Custom && customIndex == null)) error("Answer this one in the chat")
                when (r.mode) {
                    ReplyMode.Deny -> AgentInput.refuseAndTell(api, q.agent.agent.paneId, prompt, tellIndex!!, text, named = true)
                    ReplyMode.Custom -> AgentInput.typeAnswer(api, q.agent.agent.paneId, prompt, text, named = true)
                }
                followUpSent = true
                session.refresh()
                "Sent: $text"
            }
                .onSuccess {
                    if (r.mode == ReplyMode.Deny) container.drafts.clearPendingReply(draftKey, attempt)
                    val expectedHandled = "${q.agent.agent.stateChangeSeq}|${r.prompt?.identity().orEmpty()}"
                    handled[q.key] = expectedHandled; queueRefreshPending = true; watchAnswer(q, r.prompt?.identity().orEmpty(), expectedHandled); if (reply == r) reply = null; context.toast(it)
                }
                .onFailure {
                    invalidateAsked(q)
                    stagedAlways = false; stagedKey = null
                    when {
                        // The coroutine was cancelled after No may have gone through. Keep the
                        // separate pending copy; the chat recovers it once, without touching edits.
                        it is kotlinx.coroutines.CancellationException -> {
                            if (r.mode == ReplyMode.Deny) {
                                if (followUpSent) container.drafts.clearPendingReply(draftKey, attempt)
                                else container.drafts.markPendingReplyRecoverable(draftKey, attempt)
                            }
                        }
                        it is com.makefunstuff.herdr.core.chat.AgentInput.DeniedButUndelivered -> {
                            if (r.mode == ReplyMode.Deny) container.drafts.markPendingReplyRecoverable(draftKey, attempt)
                            deniedReplyKey = "${q.key}/${q.agent.agent.stateChangeSeq}/${r.prompt?.identity()}"
                            draftBackup = "${q.key}/${q.agent.agent.stateChangeSeq}/${r.prompt?.identity()}" to text
                            context.toast("No was sent, but your message didn't go through. Open the chat to retry.")
                            refusal = null
                        }
                        else -> {
                            // No was not sent, so there is nothing to recover in the chat.
                            if (r.mode == ReplyMode.Deny) container.drafts.clearPendingReply(draftKey, attempt)
                            refusal = Refusal(it.message ?: "Couldn't send that")
                        }
                    }
                }
            busy.remove(q.key)
            readNow.trySend(Unit)
        }
    }

    /**
     * A Shepherdr 3 task's [what] through Shepherdr: its merge (the fingerprint first, when that is on) or an
     * answer to its card. The card hides once it is done.
     */
    /**
     * Whether [machineId]'s cards still come from the board it runs now, on this connection. A card
     * read from its other task source (it was switched) or before a reconnect names a task by an id
     * that may be another task's there: nothing is sent for it.
     */
    fun sameBoard(machineId: String): Boolean =
        container.hosts.session(machineId)?.state?.value?.let { container.boards.sameBoard(machineId, it) } == true

    /** Says a card was read from another board than the machine runs now, and reads that one. */
    fun boardChanged(machineId: String, words: String = "This machine's board changed since the card was read, so nothing was sent. It is being read again.") {
        refusal = Refusal(words)
        scope.launch { runCatching { container.boards.readOne(machineId, freshMs = 0) } }
        readNow.trySend(Unit)
    }

    /**
     * The origin of the board read on screen for [machineId]: the connection and kind of board it
     * was read from, when the read matches its session now. An action on one of its cards pins this
     * and refuses if the machine reconnects, switches its board, or the read is replaced meanwhile.
     */
    fun captureOrigin(machineId: String): Pair<Long, com.makefunstuff.herdr.core.board.BoardApi>? {
        val session = container.hosts.session(machineId) ?: return null
        val host = session.state.value
        val read = container.boards.lists.value[machineId] ?: return null
        val connectionId = read.connectionId ?: return null
        val boardApi = read.boardApi ?: return null
        if (!read.sameOrigin(host, connectionId, boardApi) || !container.boards.sameBoard(machineId, host)) return null
        return connectionId to boardApi
    }

    /** Whether [machineId]'s session and board read are still the origin [connectionId] and [boardApi]. */
    fun originCurrent(machineId: String, connectionId: Long, boardApi: com.makefunstuff.herdr.core.board.BoardApi): Boolean {
        val session = container.hosts.session(machineId) ?: return false
        val host = session.state.value
        val read = container.boards.lists.value[machineId] ?: return false
        return read.sameOrigin(host, connectionId, boardApi) && container.boards.sameBoard(machineId, host)
    }

    fun work(
        w: Waiting.Task,
        what: String,
        origin: Pair<Long, com.makefunstuff.herdr.core.board.BoardApi>,
        verify: (suspend (com.makefunstuff.herdr.core.board.WorkBoard, WorkTask) -> Unit)? = null,
        run: suspend (com.makefunstuff.herdr.core.board.WorkBoard, WorkTask) -> String,
    ) {
        if (w.key in busy) return
        val machineId = w.machineId
        busy[w.key] = "$what · ${w.task.name}"
        scope.launch {
            runCatching {
                val session = container.hosts.session(machineId) ?: error("This machine isn't in the app any more")
                val board = session.awaitWorkBoard()
                // Again once the board is in hand: a switch or a reconnect while it was fetched.
                if (!originCurrent(machineId, origin.first, origin.second)) error("This machine's board changed since the card was read, so nothing was sent.")
                val live = board.overview().tasks.firstOrNull { it.id == w.task.id }
                if (live == null || live.status != w.task.status) error("${w.task.name} changed since its card was shown, so nothing was sent.")
                verify?.invoke(board, live)
                // After every suspension (overview, details): the origin must still be current
                // immediately before the board call that changes anything.
                if (!originCurrent(machineId, origin.first, origin.second)) error("This machine's board changed since the card was read, so nothing was sent.")
                run(board, live)
            }
                .onSuccess {
                    handled[w.key] = sig(w)
                    queueRefreshPending = true
                    context.toast(it.ifEmpty { "Done" })
                }
                .onFailure { queueRefreshPending = false; refusal = Refusal(it.message ?: "Shepherdr refused") }
            busy.remove(w.key)
            readNow.trySend(Unit)
        }
    }

    /** A secret ask whose box is open, with the board read and connection that supplied the ask. */
    data class SecretBox(
        val w: Waiting.Secret,
        val connectionId: Long?,
        val boardApi: com.makefunstuff.herdr.core.board.BoardApi?,
    )
    var giving by remember { mutableStateOf<SecretBox?>(null) }

    /** Opens a secret's box only while the board read on screen still asks for exactly that secret. */
    fun openSecret(w: Waiting.Secret) {
        val read = container.boards.lists.value[w.machineId]
        val host = hosts.firstOrNull { it.machine.id == w.machineId }
        val asks = read?.hasUnsatisfiedSecret(w.need.id, w.need.chat, w.ask.id) == true
        val sameOrigin = read != null && host != null && read.sameOrigin(host, read.connectionId, read.boardApi)
        if (!asks || !sameOrigin) {
            refusal = Refusal("This secret isn't being asked for on the board shown here any more, so its box wasn't opened. It is being read again.")
            readNow.trySend(Unit)
            return
        }
        giving = SecretBox(w, read.connectionId, read.boardApi)
    }

    /** A Ready task whose Accept card is up, its origin, its board and the PR it displayed. */
    data class AcceptBox(
        val w: Waiting.Task,
        val t: WorkTask,
        val connectionId: Long,
        val boardApi: com.makefunstuff.herdr.core.board.BoardApi,
        val expectedPr: String,
    )
    var acceptFor by remember { mutableStateOf<AcceptBox?>(null) }
    var mergeLookup by remember { mutableStateOf<String?>(null) }

    // The Accept card first, which says what you approve (shp's own, as it has no evidence to read).
    fun merge(w: Waiting.Task, t: WorkTask, expectedPr: String = t.pr) {
        if (t.status != WorkStatus.Ready) return
        val machineId = w.machineId
        val origin = captureOrigin(machineId) ?: return boardChanged(machineId)
        if (mergeLookup == w.key) return
        mergeLookup = w.key
        val expected = expectedPr.ifBlank { t.pr }
        scope.launch {
            try {
                val session = container.hosts.session(machineId)
                val board = runCatching { session?.awaitWorkBoard() }.getOrNull()
                val overview = runCatching { board?.overview() }.getOrNull()
                val lookups = origin.second !is com.makefunstuff.herdr.core.board.BoardApi.Shp && expected.isNotBlank()
                val fresh = if (lookups) runCatching { board?.pullRequest(t) }.getOrNull() else null
                if (!originCurrent(machineId, origin.first, origin.second)) { boardChanged(machineId); return@launch }
                val live = overview?.tasks?.firstOrNull { it.id == t.id }
                if (live == null || live.status != WorkStatus.Ready || live.pr != t.pr) {
                    refusal = Refusal("${t.name} changed since its card was shown, so nothing was opened. Its board is being read again.")
                    scope.launch { runCatching { container.boards.readOne(machineId, freshMs = 0) } }
                    readNow.trySend(Unit)
                    return@launch
                }
                // On a board that reads pull requests, the card's PR must still be the board's: a
                // failed lookup, no PR at all, or a different PR all keep Accept closed.
                when (if (lookups) prAcceptProblem(expected, fresh) else null) {
                    PrAcceptProblem.Unverified -> {
                        refusal = Refusal("Couldn't check ${t.name}'s pull request against the board, so nothing was opened. Accept stays closed until it can be verified.")
                        return@launch
                    }
                    PrAcceptProblem.Missing -> {
                        refusal = Refusal("${t.name}'s pull request isn't on the board any more, so nothing was opened. Open the task to check it.")
                        return@launch
                    }
                    PrAcceptProblem.Conflict -> {
                        refusal = Refusal("${t.name}'s link and the board now name different pull requests, so nothing was accepted. Open the task to resolve it.")
                        return@launch
                    }
                    null -> Unit
                }
                acceptFor = AcceptBox(w, t, origin.first, origin.second, expected)
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c
            } catch (e: Exception) {
                refusal = Refusal(e.message ?: "Couldn't read the board.")
            } finally {
                if (mergeLookup == w.key) mergeLookup = null
            }
        }
    }

    fun choose(w: Waiting.Task, card: WorkCard, i: Int) {
        // Pin the card's origin before the guard opens: a reconnect or switch while the
        // confirmation is up must not turn the old card into an answer on the new board.
        val origin = captureOrigin(w.machineId) ?: return boardChanged(w.machineId)
        val label = card.question.choices.getOrNull(i)?.label.orEmpty()
        val run = {
            work(
                w, "Answering: $label", origin,
                verify = { board, live ->
                    val fresh = board.details(live).cards.firstOrNull { it.chat == card.chat && it.question.id == card.question.id }
                        ?: error("${w.task.name}'s question changed, so nothing was sent.")
                    val sameChoices = fresh.question.choices.size == card.question.choices.size &&
                        fresh.question.choices.indices.all { k ->
                            fresh.question.choices[k].label == card.question.choices[k].label &&
                                fresh.question.choices[k].description == card.question.choices[k].description
                        }
                    val shown = card.question
                    val now = fresh.question
                    val sameCard = now.title == shown.title && now.kind == shown.kind && now.multi == shown.multi &&
                        now.press == shown.press && now.always == shown.always && now.noteRequiredFor == shown.noteRequiredFor &&
                        now.asks == shown.asks && now.screen == shown.screen && sameChoices &&
                        fresh.task == card.task && fresh.space == card.space && fresh.replyTo == card.replyTo &&
                        fresh.chat == card.chat
                    // A card already answered, sent or closed is not answered again.
                    if (!sameCard || now.sent != null || now.said != null || now.closed != null || now.via != null) {
                        error("${w.task.name}'s question changed, so nothing was sent.")
                    }
                },
            ) { board, _ -> board.answer(CardAnswer(card, i)).ifEmpty { "Answered" } }
        }
        // A permanent grant asks for the fingerprint first, as a terminal Always option does.
        if (i == card.question.always) guard.run(Guarded.AlwaysAllow, "${card.question.choices.getOrNull(i)?.label ?: "Always allow"}?", card.question.title.ifEmpty { card.question.asks ?: w.task.title }) { run() } else run()
    }

    /** A task opens on its board, as its chat. */
    fun openTask(w: Waiting.Task) = panes.openBoard(nav, w.machineId, w.task.id)

    fun openAgent(a: HomeAgent) = panes.openAgent(nav, a.machineId, a.agent, hosts.any { it.machine.id == a.machineId && it.onShepherdr })

    /**
     * What an agent's long-press sheet offers besides its triage, as TalkBack's actions on its card
     * or row: its terminal, why it is in this state, and the sheet itself for the rest.
     */
    fun sheetActions(a: HomeAgent, task: WorkTask?) = listOfNotNull(
        CustomAccessibilityAction("Open terminal") { panes.open(nav, Routes.terminal(a.machineId, a.agent.paneId)); true },
        // Classic herdr explains its agents' states; herdr-core doesn't.
        CustomAccessibilityAction("Why this state?") { why = a; true }.takeIf { HcMapping.address(a.agent.paneId) == null },
        CustomAccessibilityAction("More actions") { menuAgent = a to task; true },
    )

    // 3.1's Tasks list: what waits for you, then the work by status, one row per task (its agent on it).
    val asked = needsYou.mapNotNull { w -> w.task?.let { w.machineId to it.id } }.toSet()
    // Where Shepherdr's label doesn't tie an agent to its task (an agent outside herdr-core), its title does: the same
    // words on the same machine are one piece of work, shown once.
    fun titleOf(a: HomeAgent, t: WorkTask?) = a.machineId to (t?.title ?: a.agent.subtitle ?: a.agent.displayName)
    val askedTitles = needsYou.mapNotNull { w ->
        when (w) {
            is Waiting.Question -> titleOf(w.agent, w.task)
            is Waiting.Task -> w.machineId to w.task.title
            is Waiting.Coordinator, is Waiting.Secret -> null
        }
    }.toSet()
    var query by rememberSaveable { mutableStateOf("") }
    var stackMode by rememberSaveable { mutableStateOf(true) }
    fun hit(vararg words: String?) = stackMode || query.isBlank() || words.filterNotNull().any { it.contains(query.trim(), ignoreCase = true) }
    fun hitRow(r: AgentRow) = hit(r.task?.title, r.task?.name, r.agent.agent.displayName, r.agent.agent.subtitle)
    // The filter narrows all of it, as 3.1's "Filter tasks" does.
    fun rows(list: List<AgentRow>) = list.filter { r ->
        if (r.task != null) (r.agent.machineId to r.task!!.id) !in asked else titleOf(r.agent, null) !in askedTitles
    }.filter(::hitRow)
    val agentRows = rows(home.pinned + home.working + home.done + home.idle)
    val taskWithAgent = agentRows.mapNotNull { r -> r.task?.let { r.agent.machineId to it.id } }.toSet()
    val agentTitles = agentRows.map { titleOf(it.agent, it.task) }.toSet() + askedTitles
    val ready = needsYou.filter { it is Waiting.Task && it.task.status == WorkStatus.Ready && hit(it.task.title, it.task.name, it.task.listName) }
    val waiting = (needsYou - ready.toSet()).filter { w ->
        when (w) {
            is Waiting.Task -> hit(w.task.title, w.task.name, w.task.listName)
            is Waiting.Question -> hit(w.task?.title, w.task?.name, w.agent.agent.displayName, w.agent.agent.subtitle)
            is Waiting.Secret -> hit(w.task?.title, w.task?.name, w.space?.name, w.ask.name)
            is Waiting.Coordinator -> hit(w.space.name)
        }
    }
    // Tasks no agent row carries, by status: Shepherdr's own rows.
    fun tasks(vararg st: WorkStatus) = boards.flatMap { b ->
        b.tasks.filter { t ->
            t.status in st && (b.machineId to t.id) !in asked && (b.machineId to t.id) !in taskWithAgent && (b.machineId to t.title) !in agentTitles &&
                hit(t.title, t.name, t.listName)
        }.map { b to it }
    }
    val workingTasks = tasks(WorkStatus.Work, WorkStatus.Merging)
    val queued = tasks(WorkStatus.Queued)
    val todo = tasks(WorkStatus.Todo)
    val doneTasks = tasks(WorkStatus.Done)
    val pinnedRows = rows(home.pinned)
    val workingRows = rows(home.working)
    val doneRows = rows(home.done)
    val idleRows = rows(home.idle)
    val counts = mapOf(
        TaskFilter.NeedsYou to waiting.size, TaskFilter.Ready to ready.size,
        TaskFilter.Working to workingRows.size + workingTasks.size, TaskFilter.Queued to queued.size,
        TaskFilter.Todo to todo.size, TaskFilter.Done to doneRows.size + doneTasks.size,
        TaskFilter.Idle to idleRows.size,
    )
    var shown by rememberSaveable { mutableStateOf(TaskFilter.All) }
    fun on(f: TaskFilter) = stackMode || shown == TaskFilter.All || shown == f
    // The Decision Stack queue follows the selected status filter and the search filter,
    // preserving needsYou order (waiting / ready are already hit-filtered).
    val deckQueue = needsYou
    val enabledHosts = hosts.filter { it.machine.enabled }
    val onlineIds = enabledHosts.filter { it.online }.map { it.machine.id }.toSet()
    // Count work, not panes: linked agents and board rows share one machine/task identity.
    val workingAgents = (home.working + home.pinned).filter {
        it.agent.machineId in onlineIds && it.agent.agent.agentStatus == AgentStatus.Working
    }
    val linkedRunningTasks = workingAgents.mapNotNull { row -> row.task?.let { tk -> row.agent.machineId to tk.id } }.toSet()
    val unlinkedRunningAgents = workingAgents.filter { it.task == null }.distinctBy { it.agent.machineId to it.agent.agent.paneId }
    val agentTitlesUnfiltered = unlinkedRunningAgents.map { titleOf(it.agent, null) }.toSet()
    val boardOnlyRunning = boards.flatMap { b ->
        b.tasks.filter { tk -> tk.status == WorkStatus.Work || tk.status == WorkStatus.Merging }
            .filter { (b.machineId to it.id) !in asked && (b.machineId to it.id) !in linkedRunningTasks && (b.machineId to it.title) !in agentTitlesUnfiltered && (b.machineId to it.title) !in askedTitles }
            .map { b.machineId to it.id }
    }.distinct()
    val activeCount = linkedRunningTasks.size + unlinkedRunningAgents.size + boardOnlyRunning.size
    val onlineHosts = enabledHosts.filter { it.online }
    val unverifiedHosts = enabledHosts.filter {
        !it.online || !it.agentsKnown || !it.boardChecked || (it.machine.taskSource != null && !it.hasBoard) ||
            (it.hasBoard && !container.boards.isCurrent(it.machine.id, it))
    }
    val unreachableSpaces = boards.flatMap { board ->
        board.work.spaces.filter { it.unreachable }.map { "${board.machineLabel}: ${it.name}" }
    }
    val verificationLabels = (unverifiedHosts.map { it.machine.label } + boardProblems.map { it.first } + unreachableSpaces).distinct()
    val verificationComplete = unverifiedHosts.isEmpty() && boardProblems.isEmpty() && unreachableSpaces.isEmpty() &&
        boards.map { it.machineId }.toSet().containsAll(enabledHosts.filter { it.hasBoard }.map { it.machine.id }) &&
        enabledHosts.filter { it.hasBoard }.all { container.boards.isCurrent(it.machine.id, it) }
    fun retryVerification() {
        val targets = enabledHosts.filter { host ->
            !host.online || !host.agentsKnown || !host.boardChecked ||
                (host.machine.taskSource != null && !host.hasBoard) || boardProblems.any { it.first == host.machine.label } ||
                boards.any { it.machineId == host.machine.id && it.work.spaces.any { space -> space.unreachable } } ||
                (host.hasBoard && !container.boards.isCurrent(host.machine.id, host))
        }
        targets.forEach { host ->
            container.hosts.session(host.machine.id)?.let { session ->
                session.retry()
                session.refresh()
                if ((host.machine.taskSource != null && !host.hasBoard) || boards.any { it.machineId == host.machine.id && it.work.spaces.any { space -> space.unreachable } }) {
                    scope.launch { session.checkBoard() }
                }
                if (host.hasBoard) scope.launch { container.boards.readOne(host.machine.id, freshMs = 0) }
            }
        }
        readNow.trySend(Unit)
    }
    var fleetChooser by remember { mutableStateOf(false) }
    val openDrawer = LocalBarDrawer.current
    fun openFleet() { if (openDrawer != null) openDrawer() else fleetChooser = true }
    var focusedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val deckIndex = deckQueue.indexOfFirst { it.key == focusedKey }.takeIf { it >= 0 } ?: 0
    LaunchedEffect(deckQueue) {
        if (focusedKey == null || deckQueue.none { it.key == focusedKey }) focusedKey = deckQueue.firstOrNull()?.key
    }
    val currentDecision = deckQueue.getOrNull(deckIndex)
    val currentQuestion = currentDecision as? Waiting.Question
    val askedKey = currentQuestion?.let { "${it.agent.key}/${it.agent.agent.stateChangeSeq}" }
    LaunchedEffect(focusedKey, askedKey) { askedNonce++; deckContentTop.value = Float.NaN }
    LaunchedEffect(askedKey, askedNonce) {
        if (askedKey == null || (askedCache.containsKey(askedKey) && askedNonce == 0)) return@LaunchedEffect
        val q = currentQuestion ?: return@LaunchedEffect
        val session = container.hosts.session(q.machineId) ?: return@LaunchedEffect
        repeat(4) {
            val found = runCatching {
                val text = session.awaitAgent(q.agent.agent.paneId, 5_000).read(q.agent.agent.paneId, lines = 40, visible = true)
                val prompt = com.makefunstuff.herdr.core.chat.BlockedPrompt.parse(text)
                val said = q.agent.agent.title?.takeIf { HcMapping.address(q.agent.agent.paneId) != null }
                val guessed = PromptGuess.question(text) ?: said
                if (prompt == null) {
                    if (guessed != null) cacheAsked(askedKey, Asked(guessed, null, text))
                    return@runCatching null
                }
                Asked(prompt.question ?: guessed ?: return@runCatching null, prompt, text)
            }.getOrNull()
            if (found != null) { cacheAsked(askedKey, found); return@LaunchedEffect }
            delay(1_500)
        }
    }
    val deckAsked = askedKey?.let { askedCache[it] }
    val stagedPromptKey = askedKey?.let { "$it|${deckAsked?.prompt?.identity()}" }
    LaunchedEffect(askedKey) { stagedAlways = false; stagedKey = null }
    val deckShown = stackMode && enabledHosts.isNotEmpty() && deckQueue.isNotEmpty()
    // The Ready task's evidence and pull-request lookup live here, not in the deck item, so the dock
    // knows a conflict between its link and the board (and offers Open task, never Accept).
    val deckTask = (currentDecision as? Waiting.Task)?.takeIf { it.task.status == WorkStatus.Ready }
    val deckHost = deckTask?.let { task -> hosts.firstOrNull { it.machine.id == task.machineId } }
    val deckTaskKey = deckTask?.let {
        listOf(it.key, it.task.status, it.task.pr, deckHost?.connectionId, deckHost?.boardApi?.let { api -> api::class.simpleName })
    }
    var readyEvidence by remember(deckTaskKey) { mutableStateOf<com.makefunstuff.herdr.core.shepherdr.V2Evidence?>(null) }
    var prAnswer by remember(deckTaskKey) { mutableStateOf<com.makefunstuff.herdr.core.shepherdr.V2PrAnswer?>(null) }
    var prLookupState by remember(deckTaskKey) { mutableStateOf(PrLookupState.Loading) }
    // The pull request the deck card shows (its link, or the lookup's when the overview has none
    // yet). Only for the deck: List mode must verify each tapped card's own task, never this one's.
    val deckExpectedPr = if (deckShown) deckTask?.let { resolveDecisionPr(it.task.pr, prAnswer).link.ifBlank { it.task.pr } }.orEmpty() else ""
    LaunchedEffect(deckShown, deckTaskKey) {
        readyEvidence = null
        prAnswer = null
        prLookupState = PrLookupState.Loading
        val t = deckTask?.task ?: return@LaunchedEffect
        if (!deckShown) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                try {
                    val session = container.hosts.session(deckTask.machineId)
                    val board = session?.awaitWorkBoard()
                    val evidence = runCatching { board?.evidence(t) }.getOrNull()
                    val body = evidence?.evidence
                    // A summary-only evidence answer does not suppress the optional diff/check
                    // lookup. Fetch whatever is missing.
                    val needsPr = needsPrLookup(t.pr, body)
                    val lookup = if (needsPr) {
                        val ref = PrRef.parse(t.pr)
                        val githubPr = ref?.let { runCatching { session?.github()?.load(it)?.pr }.getOrNull() }
                        val boardPr = runCatching { board?.pullRequest(t) }.getOrNull()
                        // Both answers, compared: GitHub's record of the linked one never silently
                        // wins over a board that names another now.
                        combinePrLookups(githubPr, boardPr)
                    } else PrLookup(null, conflict = false)
                    val newPrAnswer = lookup.answer
                    // Publish one consistent snapshot; never pair new evidence with checks left over
                    // from an older response.
                    readyEvidence = evidence
                    prAnswer = newPrAnswer
                    prLookupState = when {
                        lookup.conflict -> PrLookupState.Conflict
                        !needsPr || newPrAnswer?.pr != null -> PrLookupState.Ready
                        newPrAnswer?.error != null -> PrLookupState.Failed
                        newPrAnswer?.why != null -> PrLookupState.Absent
                        else -> PrLookupState.Failed
                    }
                } catch (c: kotlinx.coroutines.CancellationException) {
                    throw c
                } catch (_: Exception) {
                    // Do not leave stale checks or line counts visible after a failed refresh; the
                    // next pass retries both together.
                    readyEvidence = null
                    prAnswer = null
                    prLookupState = PrLookupState.Failed
                }
                delay(30_000)
            }
        }
    }
    val deckPrConflict = deckShown && deckTask != null &&
        (prLookupState == PrLookupState.Conflict || resolveDecisionPr(deckTask.task.pr, prAnswer).conflict)
    fun openDecision(w: Waiting) = when (w) {
        is Waiting.Question -> openAgent(w.agent)
        is Waiting.Task -> openTask(w)
        is Waiting.Coordinator -> panes.open(nav, Routes.coordinator(w.machineId, w.space.id))
        is Waiting.Secret -> { val t = w.task; if (t != null) panes.openBoard(nav, w.machineId, t.id) else panes.open(nav, Routes.coordinator(w.machineId, w.space?.id)) }
    }

    fun inspectDecision(w: Waiting, resolvedPr: String? = null, prompt: BlockedPrompt? = null) = when (w) {
        is Waiting.Question -> scope.launch {
            val remote = HcMapping.address(w.agent.agent.paneId)?.takeIf { it.contains('/') }?.substringBefore('/')
            val target = remote?.let { name ->
                hosts.firstOrNull { it.machine.label.equals(name, ignoreCase = true) || it.machine.host.substringBefore('.').equals(name, ignoreCase = true) }?.machine?.id
            }
            if (remote != null && target == null) {
                panes.open(nav, Routes.terminal(w.machineId, w.agent.agent.paneId)); return@launch
            }
            val machineId = target ?: w.machineId
            val localId = w.agent.agent.paneId.substringAfter('/', w.agent.agent.paneId)
            val explicitDir = prompt?.workingDirectory()
            val dir = if (explicitDir != null) {
                // The request's directory, not the pane's current directory, owns this inspection.
                // Verify it on the resolved host before opening a checkout or offering a handoff.
                val verified = runCatching { container.hosts.session(machineId)?.code()?.info(explicitDir) }.getOrNull()
                if (verified == null) {
                    panes.open(nav, Routes.terminal(w.machineId, w.agent.agent.paneId))
                    return@launch
                }
                explicitDir
            } else w.agent.agent.cwd?.takeIf { it.isNotBlank() }
                ?: container.hosts.session(w.machineId)?.state?.value?.view?.panes
                    ?.firstOrNull { it.paneId == localId || it.paneId == w.agent.agent.paneId }?.let { it.foregroundCwd ?: it.cwd }
                ?: container.hosts.session(machineId)?.state?.value?.view?.panes
                    ?.firstOrNull { it.paneId == localId }?.let { it.foregroundCwd ?: it.cwd }
            if (dir.isNullOrBlank()) panes.open(nav, Routes.terminal(w.machineId, w.agent.agent.paneId))
            else panes.open(nav, Routes.codeAt(com.makefunstuff.herdr.ui.code.CodeSpot(
                machineId, dir, pane = localId, readOnly = true, fresh = true,
                chatMachine = w.machineId, chatPane = w.agent.agent.paneId, chatDir = dir,
            ), com.makefunstuff.herdr.ui.code.CheckoutTab.Changes))
        }
        is Waiting.Task -> if (w.task.status == WorkStatus.Ready) scope.launch {
            // A hosted PR's changed-files view is the exact comparison; never substitute a
            // working-tree diff with a different base.
            val prLink = resolvedPr ?: w.task.pr
            // Number-only references (pr:142, #142, 142) don't locate a hosted diff: open the task
            // rather than substitute a local working-tree diff for a PR the card names.
            if (prLink.startsWith("pr:") || (!prLink.startsWith("http") && prNumberOf(prLink) != null)) {
                openTask(w)
                return@launch
            }
            if (prLink.startsWith("http")) {
                val ref = PrRef.parse(prLink)
                val files = ref?.let { "https://github.com/${it.owner}/${it.name}/pull/${it.number}/files" }
                    ?: prLink.substringBefore('?').trimEnd('/') + "/files"
                if (!context.openUrl(files)) {
                    // Never substitute a local checkout with a different base or working tree.
                    context.copyToClipboard("Hosted PR", files, "Couldn't open it; the exact PR link is copied")
                }
                return@launch
            }
            val folderInfo = runCatching { container.hosts.session(w.machineId)?.awaitWorkBoard()?.folder(w.task) }.getOrNull()
            val there = folderInfo?.machine?.let { name -> hosts.firstOrNull { it.machine.label.equals(name, ignoreCase = true) || it.machine.host.equals(name, ignoreCase = true) || it.machine.host.substringBefore('.').equals(name, ignoreCase = true) }?.machine?.id }
            if (folderInfo?.folder.isNullOrBlank() || (folderInfo?.machine != null && there == null)) openTask(w)
            else panes.open(nav, Routes.codeAt(com.makefunstuff.herdr.ui.code.CodeSpot(there ?: w.machineId, folderInfo.folder, task = w.task.id, taskName = w.task.name, board = w.machineId.takeIf { it != there }, fresh = true), com.makefunstuff.herdr.ui.code.CheckoutTab.Changes))
        } else openTask(w)
        is Waiting.Coordinator, is Waiting.Secret -> openDecision(w)
    }
    var adding by remember { mutableStateOf(false) }
    val connecting = hosts.count { it.status is com.makefunstuff.herdr.core.host.HostStatus.Connecting }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = Herdr.colors.ground,
        bottomBar = {
            if (deckShown) {
                val w = currentDecision!!
                val deckInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "deck" }
                val bounds = listBounds.value
                val minVisible = with(androidx.compose.ui.platform.LocalDensity.current) { 48.dp.toPx() }
                if (deckInfo != null && bounds != null && deckContentTop.value.isFinite() &&
                    deckContentTop.value >= bounds.top && deckContentTop.value + minVisible <= bounds.bottom) {
                    androidx.compose.runtime.key(w.key to (deckAsked?.prompt?.identity() to stagedAlways)) {
                    DecisionDockFor(
                        w = w, alwaysAllow = stagedAlways && stagedKey == stagedPromptKey, asked = deckAsked,
                        prConflict = deckPrConflict,
                        onOpen = { openDecision(w) },
                        onMerge = { if (w is Waiting.Task) merge(w, w.task, deckExpectedPr) },
                        onGive = { if (w is Waiting.Secret) openSecret(w) },
                        onChoose = { prompt, i -> if (w is Waiting.Question) answer(w, prompt, i) },
                        onReply = { mode -> if (w is Waiting.Question && w.key !in busy) if (deckAsked?.prompt != null) reply = Reply.ToAgent(w, deckAsked?.prompt, mode) else openDecision(w) },
                    )
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(Space.m)) {
                        SecondaryButton("Back to decision", onClick = { deckScrollNonce++; scope.launch { listState.scrollToItem(1) } }, modifier = Modifier.weight(1f))
                    }
                }
            }
        },
        topBar = {
            HerdrTopBar("Tasks") {
                BarIcon(HerdrIcons.Search, "Search tasks, agents and chats", { panes.open(nav, Routes.search()) })
                BarIcon(HerdrIcons.Settings, "Settings", { nav.navigate(Routes.SETTINGS) })
            }
        },
        floatingActionButton = {
            // 3.1's + menu: New task, the Assistant, Start an agent. While a decision is on screen it
            // sits in the header, so it never covers a card's Retry or footer.
            if (!deckShown && enabledHosts.any { it.online }) HerdrFab(null, "New task, Assistant or agent") { adding = true }
        },
    ) { padding ->
        when {
            hosts.isEmpty() -> EmptyState(
                "No machines yet",
                "Add a machine that runs herdr. Its tasks and agents show up here, the ones waiting on you first.",
                icon = HerdrIcons.Server,
            ) { PrimaryButton("Add machine") { nav.navigate(Routes.edit()) } }

            hosts.none { it.machine.enabled } -> EmptyState(
                "No machines enabled",
                "Enable a machine in Settings to see its tasks and agents here.",
                icon = HerdrIcons.Server,
            ) { PrimaryButton("Manage machines") { nav.navigate(Routes.SETTINGS) } }

            agents.isEmpty() && boards.isEmpty() && hosts.none { it.online } && connecting > 0 ->
                Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingState("Connecting to ${hosts.size} machine${if (hosts.size == 1) "" else "s"}")
                }

            agents.isEmpty() && boards.isEmpty() && !verificationComplete -> EmptyState(
                "Tasks unavailable",
                "Still checking ${verificationLabels.joinToString(", ").ifEmpty { "the selected task boards" }}. Fleet and retry are available.",
                icon = HerdrIcons.Server,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    PrimaryButton("Retry") { retryVerification() }
                    SecondaryButton("Fleet") { openFleet() }
                }
            }

            agents.isEmpty() && boards.isEmpty() && verificationComplete && !stackMode -> Column(Modifier.padding(padding)) {
                TasksDeckHeader(onlineHosts, activeCount, stackMode, { stackMode = it }, { openFleet() })
                Box(Modifier.weight(1f)) {
                    EmptyState(
                        "Nothing to do",
                        "No tasks or agents on any machine. Ask an Assistant to plan some, or start an agent.",
                        icon = HerdrIcons.ClipboardList,
                    )
                }
            }

            else -> Column(Modifier.padding(padding)) {
                TasksDeckHeader(onlineHosts, activeCount, stackMode, { stackMode = it }, { openFleet() }, onAdd = if (deckShown && enabledHosts.any { it.online }) ({ adding = true }) else null)
                LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).onGloballyPositioned { listBounds.value = it.boundsInRoot() },
                // Room under the last row for the + button.
                contentPadding = PaddingValues(bottom = if (deckShown) 180.dp else 96.dp),
            ) {
                if (stackMode) {
                    if (deckQueue.isNotEmpty()) {
                        item(key = "deck-progress") {
                            val heading = when (val decision = currentDecision!!) {
                                is Waiting.Question -> if (isPermission(deckAsked?.prompt)) "Permission" else "Question"
                                is Waiting.Task -> if (decision.task.status == WorkStatus.Ready) "Ready" else "Needs you"
                                is Waiting.Secret -> "Secret"
                                is Waiting.Coordinator -> "Assistant"
                            }
                            QueueProgress(deckIndex, deckQueue.size, heading = heading)
                        }
                        item(key = "deck") {
                            val w = currentDecision!!
                            val needId = boards.firstOrNull { it.machineId == w.machineId }?.work?.needs?.firstOrNull { it.task == (w as? Waiting.Task)?.task?.id }?.id
                            val needHost = hosts.firstOrNull { it.machine.id == w.machineId }
                            val needOrigin = needHost?.let { Triple(it.connectionId, it.boardApi, it.boardApi::class) }
                            var needDetails by remember(w.key, (w as? Waiting.Task)?.task?.status, (w as? Waiting.Task)?.task?.line, needId, needOrigin) { mutableStateOf<com.makefunstuff.herdr.core.board.WorkTaskDetails?>(null) }
                            LaunchedEffect(w.key, (w as? Waiting.Task)?.task?.status, (w as? Waiting.Task)?.task?.line, needId, needOrigin) {
                                needDetails = if (w is Waiting.Task && w.task.status == WorkStatus.Need && needHost != null && needOrigin != null) {
                                    val conn = needHost.connectionId
                                    val api = needHost.boardApi
                                    val found = runCatching { container.hosts.session(w.machineId)?.awaitWorkBoard()?.details(w.task) }.getOrNull()
                                    // Only details read on the same connection and board source that
                                    // supplied the card: a reconnect or a switch discards them.
                                    if (found != null && originCurrent(w.machineId, conn, api)) found else null
                                } else null
                            }
                            val deckMaxHeightDp = with(androidx.compose.ui.platform.LocalDensity.current) {
                                ((listState.layoutInfo.viewportSize.height - (if (stackMode) 200.dp else 340.dp).toPx()).coerceAtLeast(160.dp.toPx())).toFloat() / density
                            }
                            DecisionDeck(
                                total = deckQueue.size, current = deckIndex,
                                maxContentHeightDp = deckMaxHeightDp, scrollKey = w.key to (askedKey to needId to deckScrollNonce), onContentPosition = { deckContentTop.value = it },
                                onPrev = { deckScrollNonce++; focusedKey = deckQueue.getOrNull(deckIndex - 1)?.key; scope.launch { listState.scrollToItem(0) } },
                                onNext = { deckScrollNonce++; focusedKey = deckQueue.getOrNull(deckIndex + 1)?.key; scope.launch { listState.scrollToItem(0) } },
                            ) {
                                DecisionCard(
                                    w = w, showMachine = showMachine, busy = busy[w.key],
                                    onOpen = { openDecision(w) },
                                    onInspect = { link -> inspectDecision(w, link, deckAsked?.prompt) },
                                    onMerge = { if (w is Waiting.Task) merge(w, w.task, deckExpectedPr) },
                                    onGive = { if (w is Waiting.Secret) openSecret(w) },
                                    onChoose = { prompt, i -> if (w is Waiting.Question) answer(w, prompt, i) },
                                    onReply = { mode -> if (w is Waiting.Question) if (deckAsked?.prompt != null) reply = Reply.ToAgent(w, deckAsked?.prompt, mode) else openDecision(w) },
                                    alwaysAllow = stagedAlways && stagedKey == stagedPromptKey,
                                    onAlwaysAllowChange = { on -> stagedAlways = on; stagedKey = if (on) stagedPromptKey else null },
                                    asked = deckAsked,
                                    evidence = readyEvidence,
                                    needCard = needDetails?.cards?.takeIf { it.size == 1 }?.firstOrNull(),
                                    prAnswer = prAnswer,
                                    prLookupState = prLookupState,
                                    onNeedChoose = { card, i -> if (w is Waiting.Task) choose(w, card, i) },
                                )
                            }
                        }
                    } else {
                        item(key = "deck-progress") {
                            QueueProgress(
                                0, 0,
                                heading = when {
                                    queueRefreshPending -> "Refreshing queue…"
                                    home.needsYou.isEmpty() && verificationComplete -> "Queue clear"
                                    home.needsYou.isEmpty() -> "Checking fleet"
                                    else -> "No decisions in this filter"
                                },
                                emptyLabel = when {
                                    queueRefreshPending -> "…"
                                    verificationComplete -> "0 LEFT"
                                    else -> "CHECKING"
                                },
                            )
                        }
                        if (home.needsYou.isEmpty() && verificationComplete && !queueRefreshPending) {
                        item(key = "deck-clear") {
                            val boardHost = boards.firstOrNull { container.hosts.session(it.machineId)?.state?.value?.onShepherdr == true }
                            QueueClearCard(
                                active = activeCount,
                                onFleet = { openFleet() },
                                newTaskLabel = if (boardHost != null) "New task" else "Start an agent",
                                onNewTask = { if (boardHost != null) panes.open(nav, Routes.start(boardHost.machineId, board = true)) else panes.open(nav, Routes.start(board = false)) },
                            )
                        }
                        }
                    }
                }
                if (!stackMode) item(key = "task-filter") {
                    HerdrField(
                        query, { query = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = Space.screen).padding(top = Space.s, bottom = Space.xs),
                        placeholder = { Text("Filter tasks") }, leadingIcon = { Icon(HerdrIcons.Search, null, Modifier.size(18.dp)) },
                        singleLine = true,
                    )
                }
                if (!stackMode) item(key = "filters") { FilterRow(shown, counts) { shown = it } }
                if (!verificationComplete) item(key = "verification") {
                    ErrorMessage(
                        "Still checking ${verificationLabels.joinToString(", ").ifEmpty { "the selected task boards" }}",
                        Modifier.padding(horizontal = Space.screen, vertical = Space.xs),
                        onRetry = { retryVerification() },
                    )
                }
                boardProblems.forEach { (label, p) ->
                    item(key = "problem/$label") {
                        ErrorMessage("$label's tasks: $p", Modifier.padding(horizontal = Space.screen, vertical = Space.xs), onRetry = { retryVerification() })
                    }
                }
                val lines = Lines(
                    inMiddle, showMachine, triageActions, swiped, { swiped = it },
                    onOpen = ::openAgent, onMenu = { a, t -> menuAgent = a to t },
                    more = ::sheetActions,
                )
                if (stackMode || shown == TaskFilter.All) section("Pinned", "Pinned · ${pinnedRows.size}", pinnedRows, showAll = true, onMore = {}, lines)
                if (on(TaskFilter.NeedsYou) && !stackMode) {
                    item(key = "h-needs") {
                        SectionHeading(
                            if (waiting.isEmpty()) "Needs you" else "Needs you · ${waiting.size}",
                            Modifier.padding(horizontal = Space.screen), top = Space.s,
                            color = if (waiting.isEmpty()) Herdr.colors.muted else Herdr.colors.red,
                        )
                    }
                    if (waiting.isEmpty()) item(key = "none-waiting") {
                        Text(
                            "Nothing waits for you", style = MaterialTheme.typography.bodyMedium, color = Herdr.colors.muted,
                            modifier = Modifier.padding(horizontal = Space.screen, vertical = Space.xs),
                        )
                    }
                }
                @Composable
                fun card(w: Waiting) = WaitingRow(
                    w, showMachine, busy = busy[w.key],
                    space = (w.task?.space?.takeIf { it.isNotEmpty() }?.let { id ->
                        boards.firstOrNull { it.machineId == w.machineId }?.work?.spaces?.firstOrNull { it.id == id }?.name
                    }).orEmpty(),
                    onOpen = {
                        when (w) {
                            is Waiting.Question -> openAgent(w.agent)
                            is Waiting.Task -> openTask(w)
                            is Waiting.Coordinator -> panes.open(nav, Routes.coordinator(w.machineId, w.space.id))
                            is Waiting.Secret -> {
                                val t = w.task
                                if (t != null) panes.openBoard(nav, w.machineId, t.id) else panes.open(nav, Routes.coordinator(w.machineId, w.space?.id))
                            }
                        }
                    },
                    onGive = { if (w is Waiting.Secret) openSecret(w) },
                    onMerge = { if (w is Waiting.Task) merge(w, w.task) },
                    onChoose = { prompt, i -> if (w is Waiting.Question) answer(w, prompt, i) },
                    onReply = { prompt, mode -> if (w is Waiting.Question) if (prompt != null) reply = Reply.ToAgent(w, prompt, mode) else openDecision(w) },
                    onMenu = (w as? Waiting.Question)?.let { { menuAgent = it.agent to it.task } },
                    more = (w as? Waiting.Question)?.let { sheetActions(it.agent, it.task) }.orEmpty(),
                )
                if (on(TaskFilter.NeedsYou) && !stackMode) items(waiting, key = { it.key }) { card(it) }
                if (on(TaskFilter.Ready) && ready.isNotEmpty() && !stackMode) {
                    item(key = "h-ready") { SectionHeading("Ready · ${ready.size}", Modifier.padding(horizontal = Space.screen), top = Space.l, color = Herdr.colors.done) }
                    items(ready, key = { it.key }) { card(it) }
                }
                if (on(TaskFilter.Working)) {
                    section("Working", "Working · ${workingRows.size + workingTasks.size}", workingRows, showAll = true, onMore = {}, lines, extra = workingTasks.size)
                    taskRows("working", workingTasks, showMachine, onHeading = workingRows.isEmpty(), heading = "Working · ${workingTasks.size}") { (b, t) -> panes.openBoard(nav, b.machineId, t.id, alone = true) }
                }
                if (on(TaskFilter.Queued)) taskRows("queued", queued, showMachine, heading = "Queued · ${queued.size}") { (b, t) -> panes.openBoard(nav, b.machineId, t.id, alone = true) }
                if (on(TaskFilter.Todo)) taskRows("todo", todo, showMachine, heading = "To do · ${todo.size}") { (b, t) -> panes.openBoard(nav, b.machineId, t.id, alone = true) }
                if (on(TaskFilter.Done)) {
                    // Done holds the finishes not looked at yet: Mark all seen empties it (they rest with the idle ones).
                    section(
                        "Done", "Done · ${doneRows.size + doneTasks.size}", doneRows, showAll = allDone, onMore = { allDone = !allDone }, lines,
                        onSeen = if (home.fresh > 0) ({ container.seen.set(Home.seenAll(seen, home, agents)) }) else null,
                        extra = doneTasks.size,
                    )
                    taskRows(
                        "done", if (allDone) doneTasks else doneTasks.take(DONE_SHOWN), showMachine, onHeading = doneRows.isEmpty(),
                        heading = "Done · ${doneTasks.size}",
                    ) { (b, t) -> panes.openBoard(nav, b.machineId, t.id, alone = true) }
                    if (doneTasks.size > DONE_SHOWN) item(key = "more-done-tasks") {
                        Text(
                            if (allDone) "Show less" else "Show ${doneTasks.size - DONE_SHOWN} more",
                            style = MaterialTheme.typography.labelLarge, color = Herdr.colors.accent,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { allDone = !allDone }.padding(horizontal = Space.screen, vertical = Space.m),
                        )
                    }
                }
                if (on(TaskFilter.Idle)) {
                    section("Idle", "Idle · ${idleRows.size}", idleRows, showAll = allIdle, onMore = { allIdle = !allIdle }, lines)
                }
                if (!triage.used && (workingRows.size + doneRows.size + idleRows.size) > 0 && shown == TaskFilter.All) {
                    item(key = "triage-hint") {
                        Notice(
                            "Swipe an agent right: seen. Left: pin. Its long-press menu has those and its space's Notify.",
                            Modifier.padding(horizontal = Space.screen, vertical = Space.l),
                        )
                    }
                }
                }
            }
        }
    }

    if (fleetChooser) {
        HerdrSheet(onDismissRequest = { fleetChooser = false }) {
            SheetTitle("Fleet", "Choose a machine or space")
            if (hosts.isEmpty()) {
                Text("No machines yet. Add one in Settings.", Modifier.padding(horizontal = Space.screen, vertical = Space.m))
            } else hosts.forEach { host ->
                val status = when {
                    !host.machine.enabled -> "Disabled"
                    host.online -> "Online"
                    else -> "Offline"
                }
                Text(
                    "${host.machine.label} · $status",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().clickable {
                        fleetChooser = false
                        panes.open(nav, Routes.machine(host.machine.id))
                    }.padding(horizontal = Space.screen, vertical = Space.m),
                )
            }
        }
    }

    if (adding) {
        NewMenu(
            hosts.filter { it.machine.enabled && it.online }, onDismiss = { adding = false },
            onTask = { mid -> adding = false; panes.open(nav, Routes.start(mid)) },
            onAssistant = { mid -> adding = false; panes.open(nav, Routes.coordinator(mid)) },
            onAgent = { mid -> adding = false; panes.open(nav, Routes.start(mid)) },
        )
    }

    menuAgent?.let { (a, task) ->
        container.hosts.session(a.machineId)?.let { session ->
            AgentActionsSheet(
                session = session,
                agent = a.agent,
                paneLabel = a.agent.paneId,
                onDismiss = { menuAgent = null },
                onTerminal = { menuAgent = null; panes.open(nav, Routes.terminal(a.machineId, a.agent.paneId)) },
                triage = { TriageRows(a) },
                task = task,
            )
        }
    }
    why?.let { a -> container.hosts.session(a.machineId)?.let { ExplainSheet(it, a.agent.paneId, onDismiss = { why = null }) } }
    reply?.let { r ->
        val backup = draftBackup
        val recoveryKey = (r as? Reply.ToAgent)?.let { "${it.item.key}/${it.item.agent.agent.stateChangeSeq}/${it.prompt?.identity()}" }.orEmpty()
        var text by remember(r) { mutableStateOf(if (backup?.first == recoveryKey) backup.second else "") }
        val dismiss = { reply = null }
        val denyReply = (r as? Reply.ToAgent)?.mode == ReplyMode.Deny
        BoardPanel(
            when (r) {
                is Reply.ToAgent -> if (denyReply) "Deny and reply" else "Answer ${r.item.task?.name ?: r.item.agent.agent.displayName}"
            },
            onDismiss = dismiss,
            buttons = {
                PanelCancel(dismiss)
                if (deniedReplyKey == "${r.item.key}/${r.item.agent.agent.stateChangeSeq}/${r.prompt?.identity()}") {
                    // The denial went through; only the message needs recovery in the chat.
                    PrimaryButton("Open chat", onClick = {
                        val q = (r as? Reply.ToAgent) ?: return@PrimaryButton
                        draftBackup = null
                        reply = null
                        panes.open(nav, Routes.agent(q.item.machineId, q.item.agent.agent.paneId))
                    })
                } else {
                    PrimaryButton(if (denyReply) "Deny and send" else "Send", enabled = text.isNotBlank() && r.item.key !in busy) { say(r, text.trim()) }
                }
            },
        ) {
            (r as? Reply.ToAgent)?.prompt?.question?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Herdr.colors.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (denyReply) Text(
                "This sends No first, then your message.",
                style = MaterialTheme.typography.bodySmall, color = Herdr.colors.red,
            )
            HerdrField(text, { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 3, enabled = r.item.key !in busy && deniedReplyKey != recoveryKey, placeholder = { Text("Your answer") })
        }
    }
    refusal?.let { r ->
        BoardPanel(
            "That didn't go through", onDismiss = { refusal = null }, accent = Herdr.colors.red,
            buttons = {
                when {
                    r.retry != null -> {
                        PrimaryButton("Retry") {
                            val retry = r.retry
                            refusal = null
                            retry?.invoke()
                        }
                        r.review?.let { question -> SecondaryButton("Open chat") { refusal = null; openDecision(question) } }
                    }
                    r.review != null -> PrimaryButton("Open chat") {
                        val question = r.review
                        refusal = null
                        openDecision(question)
                    }
                    else -> PrimaryButton("OK") { refusal = null }
                }
            },
        ) {
            MarkdownText(r.words)
        }
    }
    giving?.let { box ->
        val w = box.w
        val host = hosts.firstOrNull { it.machine.id == w.machineId }
        val read = container.boards.lists.value[w.machineId]
        // The ask must still be on the board read that opened the box, on the same connection and
        // source. A re-read that no longer asks for it (or a reconnect) closes the box: a secret is
        // never sent to an old destination on a new connection.
        val sameOrigin = host != null && read != null && read.sameOrigin(host, box.connectionId, box.boardApi) &&
            container.boards.sameBoard(w.machineId, host)
        val stillAsks = sameOrigin && read?.hasUnsatisfiedSecret(w.need.id, w.need.chat, w.ask.id) == true
        LaunchedEffect(stillAsks) {
            if (!stillAsks) {
                giving = null
                refusal = Refusal("This secret isn't being asked for on the board shown here any more, so its box was closed and nothing was sent.")
                readNow.trySend(Unit)
            }
        }
        if (stillAsks) SecretSheet(
            w, onDismiss = { giving = null },
            onKept = { said ->
                giving = null
                handled[w.key] = sig(w)
                queueRefreshPending = true
                context.toast(said)
                readNow.trySend(Unit)
            },
            keep = { level, value ->
                val session = container.hosts.session(w.machineId) ?: error("This machine isn't in the app any more")
                fun originCurrent(): Boolean {
                    val h = session.state.value
                    val r = container.boards.lists.value[w.machineId]
                    return r != null && r.sameOrigin(h, box.connectionId, box.boardApi)
                }
                if (!originCurrent()) error("This machine's board changed since the secret was asked for, so nothing was sent.")
                val board = session.awaitWorkBoard()
                // Read the board afresh: the cached overview may still show an ask that has gone.
                val fresh = board.overview()
                if (!originCurrent()) error("This machine's board changed while the secret was being sent, so nothing was sent.")
                val need = fresh.needs.firstOrNull { it.chat == w.need.chat && it.id == w.need.id }
                val freshAsk = need?.secret?.takeIf { it.id == w.ask.id && it.saved == null }
                    ?: error("This secret isn't being asked for any more, so nothing was sent.")
                if (freshAsk.levels.isNotEmpty() && freshAsk.levels.none { it.id == level }) {
                    error("That scope isn't offered for this secret any more, so nothing was sent.")
                }
                board.keepSecret(w.need.chat, freshAsk, level, value)
            },
        )
    }
    acceptFor?.let { box ->
        val w = box.w
        val t = box.t
        // The card's own board, by source AND connection: switched or reconnected under the sheet,
        // or the task changed on that board, the sheet goes rather than accept the task of that id.
        val host = hosts.firstOrNull { it.machine.id == w.machineId }
        val read = container.boards.lists.value[w.machineId]
        val originOk = host != null && read != null && read.sameOrigin(host, box.connectionId, box.boardApi) &&
            container.boards.sameBoard(w.machineId, host)
        val liveTask = boards.firstOrNull { it.machineId == w.machineId }?.tasks?.firstOrNull { it.id == t.id }
        val stillReadySamePr = liveTask != null && liveTask.status == WorkStatus.Ready && liveTask.pr == t.pr
        val current = originOk && stillReadySamePr
        LaunchedEffect(current) {
            if (!current) {
                acceptFor = null
                if (!originOk) boardChanged(w.machineId)
                else {
                    refusal = Refusal("${t.name} changed since its Accept card was shown, so nothing was accepted. Its board is being read again.")
                    scope.launch { runCatching { container.boards.readOne(w.machineId, freshMs = 0) } }
                    readNow.trySend(Unit)
                }
            }
        }
        if (!current) return@let
        val boardKey = box.connectionId to box.boardApi
        val board by androidx.compose.runtime.produceState<com.makefunstuff.herdr.core.board.WorkBoard?>(null, w.machineId, boardKey, t.id, t.pr, box.expectedPr) {
            value = runCatching { container.hosts.session(w.machineId)?.awaitWorkBoard() }.getOrNull()
        }
        val shp = box.boardApi is com.makefunstuff.herdr.core.board.BoardApi.Shp
        // The fingerprint last, then the board checked once more on the same origin (the task still
        // Ready with the same pull request, the board's own PR answer agreeing with what the card
        // displayed) before accepting.
        val confirm: ((() -> Unit) -> Unit) = { run ->
            if (!originCurrent(w.machineId, box.connectionId, box.boardApi)) {
                acceptFor = null
                boardChanged(w.machineId)
            } else guard.run(Guarded.Merge, "Accept ${t.name}?", t.title) {
                scope.launch {
                    val session = container.hosts.session(w.machineId)
                    val b = board ?: runCatching { session?.awaitWorkBoard() }.getOrNull()
                    val overview = runCatching { b?.overview() }.getOrNull()
                    val lookups = !shp && box.expectedPr.isNotBlank()
                    val fresh = if (lookups) runCatching { b?.pullRequest(t) }.getOrNull() else null
                    val live = overview?.tasks?.firstOrNull { it.id == t.id }
                    when {
                        !originCurrent(w.machineId, box.connectionId, box.boardApi) -> {
                            acceptFor = null
                            boardChanged(w.machineId)
                        }
                        live == null || live.status != WorkStatus.Ready || live.pr != t.pr -> {
                            acceptFor = null
                            refusal = Refusal("${t.name} changed since its Accept card was shown, so nothing was accepted. Its board is being read again.")
                            scope.launch { runCatching { container.boards.readOne(w.machineId, freshMs = 0) } }
                            readNow.trySend(Unit)
                        }
                        lookups && prAcceptProblem(box.expectedPr, fresh) != null -> {
                            acceptFor = null
                            refusal = Refusal(when (prAcceptProblem(box.expectedPr, fresh)) {
                                PrAcceptProblem.Missing -> "${t.name}'s pull request isn't on the board any more, so nothing was accepted. Open the task to check it."
                                PrAcceptProblem.Conflict -> "${t.name}'s link and the board now name different pull requests, so nothing was accepted. Open the task to resolve it."
                                else -> "Couldn't check ${t.name}'s pull request against the board, so nothing was accepted. Try again."
                            })
                        }
                        else -> { view.confirmTap(); run() }
                    }
                }
            }
        }
        if (shp) com.makefunstuff.herdr.ui.board.ShpAcceptSheet(
            board, t, onDismiss = { acceptFor = null },
            onAccepted = { context.toast(it); readNow.trySend(Unit) },
            confirm = confirm,
        ) else com.makefunstuff.herdr.ui.board.AcceptSheet(
            board, t, onDismiss = { acceptFor = null },
            onProof = { id -> nav.navigate(com.makefunstuff.herdr.Routes.artifact(w.machineId, id, null)) },
            onAccepted = {
                context.toast(it)
                readNow.trySend(Unit)
                container.changes.accepted(w.machineId, t)
            },
            confirm = confirm,
        )
    }
}

/** The fleet pill and view toggle, pinned above the list so they stay reachable. */
@Composable
private fun TasksDeckHeader(
    onlineHosts: List<com.makefunstuff.herdr.core.host.HostState>,
    activeCount: Int,
    stackMode: Boolean,
    onStackMode: (Boolean) -> Unit,
    onFleet: () -> Unit,
    /** The + menu, in the header while the decision dock is on screen (no floating button then). */
    onAdd: (() -> Unit)? = null,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = Space.screen).padding(top = Space.s),
    ) {
        if (maxWidth < 420.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                FleetPill(onlineHosts.size, activeCount, onClick = onFleet, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                    StackToggle(stackMode, onPick = onStackMode)
                    onAdd?.let { add -> BarIcon(HerdrIcons.Plus, "New task, Assistant or agent", add) }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                FleetPill(onlineHosts.size, activeCount, onClick = onFleet, modifier = Modifier.weight(1f))
                StackToggle(stackMode, onPick = onStackMode)
                onAdd?.let { add -> BarIcon(HerdrIcons.Plus, "New task, Assistant or agent", add) }
            }
        }
    }
}

/** What every one-line agent on the list shares: what is open beside it, its swipes, its taps. */
private class Lines(
    val inMiddle: String?,
    val showMachine: Boolean,
    val actions: TriageActions,
    /** The row swiped open on the left, by agent key. */
    val swiped: String?,
    val onSwiped: (String?) -> Unit,
    val onOpen: (HomeAgent) -> Unit,
    val onMenu: (HomeAgent, WorkTask?) -> Unit,
    /** The rest of an agent's long-press sheet, as TalkBack's actions on its row. */
    val more: (HomeAgent, WorkTask?) -> List<CustomAccessibilityAction>,
)

/** A section of one-line agents under its [heading]; a long resting one folds after [FOLDED] rows. [onSeen]: Mark all seen. */
private fun LazyListScope.section(
    title: String,
    heading: String,
    rows: List<AgentRow>,
    showAll: Boolean,
    onMore: () -> Unit,
    lines: Lines,
    onSeen: (() -> Unit)? = null,
    /** Task rows listed after these under the same heading. */
    extra: Int = 0,
) {
    if (rows.isEmpty()) return
    item(key = "h-$title") {
        SectionHeading(
            heading,
            Modifier.padding(start = Space.screen, end = Space.s), top = Space.l,
            trailing = if (onSeen != null) ({ QuietButton(onClick = onSeen, color = Herdr.colors.accent) { Text("Mark all seen") } }) else null,
        )
    }
    val shown = if (showAll || rows.size <= FOLDED + 1) rows else rows.take(FOLDED)
    items(shown, key = { "${title}/${it.agent.key}" }) { row ->
        val key = row.agent.key
        SwipeRow(row, lines.actions, open = lines.swiped == key, onOpen = { lines.onSwiped(if (it) key else null) }) {
            AgentLine(
                row, lines.showMachine, selected = lines.inMiddle == key,
                onOpen = { lines.onOpen(row.agent) }, onMenu = { lines.onMenu(row.agent, row.task) },
                actions = lines.actions.accessibility(row) + lines.more(row.agent, row.task),
            )
        }
    }
    if (rows.size > FOLDED + 1) {
        item(key = "more-$title") {
            Text(
                if (showAll) "Show fewer" else "${rows.size - FOLDED} more",
                style = MaterialTheme.typography.labelLarge, color = Herdr.colors.accent,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onMore).padding(horizontal = Space.screen + Space.xs, vertical = Space.m),
            )
        }
    }
}

/** 3.1's status filters: all, then each group with its count, the ones holding nothing left out. */
enum class TaskFilter(val label: String) { All("All"), NeedsYou("Needs you"), Ready("Ready"), Working("Working"), Queued("Queued"), Todo("To do"), Done("Done"), Idle("Idle") }

/** Done tasks shown before "Show N more", as 3.1's list cuts them. */
private const val DONE_SHOWN = 5

/** The filter row under the bar: All, then every group that holds something, with its count. */
@Composable
private fun FilterRow(shown: TaskFilter, counts: Map<TaskFilter, Int>, onPick: (TaskFilter) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Space.screen),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        val choices = TaskFilter.entries.filter { it == TaskFilter.All || it == shown || (counts[it] ?: 0) > 0 }
        items(choices, key = { it.name }) { f ->
            val n = counts[f] ?: 0
            HerdrChip(if (f == TaskFilter.All) "All" else "${f.label} $n", selected = shown == f, onClick = { onPick(if (shown == f) TaskFilter.All else f) })
        }
    }
}

/** Shepherdr tasks no agent row carries, as rows under [heading] (or under the rows above, when [onHeading] is false). */
private fun LazyListScope.taskRows(
    key: String,
    list: List<Pair<HomeBoard, WorkTask>>,
    showMachine: Boolean,
    heading: String,
    onHeading: Boolean = true,
    onOpen: (Pair<HomeBoard, WorkTask>) -> Unit,
) {
    if (list.isEmpty()) return
    if (onHeading) item(key = "h-tasks-$key") { SectionHeading(heading, Modifier.padding(horizontal = Space.screen), top = Space.l) }
    items(list, key = { "t-$key/${it.first.machineId}/${it.second.id}" }) { bt ->
        val (b, t) = bt
        Box(Modifier.padding(horizontal = Space.screen)) {
            com.makefunstuff.herdr.ui.board.WorkTaskRow(
                t, onOpen = { onOpen(bt) },
                space = listOfNotNull(b.machineLabel.takeIf { showMachine }, b.work.spaces.firstOrNull { it.id == t.space }?.name).joinToString(" · "),
                showWord = false,
            )
        }
    }
}

/** 3.1's + menu on a phone: New task, the Assistant, Start an agent; on which machine, when there are several. */
@Composable
private fun NewMenu(
    online: List<com.makefunstuff.herdr.core.host.HostState>,
    onDismiss: () -> Unit,
    onTask: (String?) -> Unit,
    onAssistant: (String) -> Unit,
    onAgent: (String?) -> Unit,
) {
    val boards = online.filter { it.onShepherdr }
    HerdrMenu(expanded = true, onDismissRequest = onDismiss, title = "New") {
        if (boards.isNotEmpty()) MenuRow("New task", HerdrIcons.SquarePen, { onTask(boards.singleOrNull()?.machine?.id) })
        boards.forEach { h ->
            MenuRow(if (boards.size == 1) "Assistant" else "Assistant · ${h.machine.label}", HerdrIcons.MessagesSquare, { onAssistant(h.machine.id) })
        }
        MenuRow("Start an agent", HerdrIcons.Bot, { onAgent(online.singleOrNull()?.machine?.id) })
    }
}

/** What the middle of a wide window shows, as the list names it: `machine/pane` for an agent's chat or terminal, else the route. */
private fun opened(entry: NavBackStackEntry): String? {
    val args = entry.arguments
    return when (entry.destination.route) {
        Routes.AGENT, Routes.TERMINAL -> "${args?.getString("mid")}/${Uri.decode(args?.getString("pane").orEmpty())}"
        else -> null
    }
}

/** Picks the line most likely to be the agent's question from the bottom of its screen. */
object PromptGuess {
    private val noise = Regex("^[\\s│╭╮╰╯─┃━┏┓┗┛>❯›·•|_=+-]*$")

    fun question(screen: String): String? {
        val lines = screen.lines()
            .map { it.trim().trim('│', '┃').trim() }
            .filter { it.isNotEmpty() && !noise.matches(it) }
        if (lines.isEmpty()) return null
        return lines.lastOrNull { it.endsWith("?") } ?: lines.last()
    }
}
