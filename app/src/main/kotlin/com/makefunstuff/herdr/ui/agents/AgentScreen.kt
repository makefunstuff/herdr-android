package com.makefunstuff.herdr.ui.agents

import androidx.activity.compose.BackHandler
import com.makefunstuff.herdr.core.chat.ToolLine
import com.makefunstuff.herdr.core.hc.HcMapping
import com.makefunstuff.herdr.core.home.Home
import com.makefunstuff.herdr.core.home.HomeAgent
import com.makefunstuff.herdr.ui.design.HerdrChip
import com.makefunstuff.herdr.ui.design.confirmTap
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import com.makefunstuff.herdr.core.chat.BlockedPrompt
import com.makefunstuff.herdr.core.chat.FxSessions
import com.makefunstuff.herdr.core.chat.OptionRole
import com.makefunstuff.herdr.core.guard.Guarded
import com.makefunstuff.herdr.ui.common.LocalGuard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import com.makefunstuff.herdr.ui.design.typingInShortWindow
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.makefunstuff.herdr.Routes
import com.makefunstuff.herdr.ui.code.CodeSpot
import com.makefunstuff.herdr.bubble.BubbleChat
import com.makefunstuff.herdr.bubble.LocalBubble
import com.makefunstuff.herdr.ui.design.hairline
import com.makefunstuff.herdr.ui.common.rememberFloat
import com.makefunstuff.herdr.core.api.AgentStatus
import com.makefunstuff.herdr.core.chat.AgentChat
import com.makefunstuff.herdr.core.chat.ChatHeader
import com.makefunstuff.herdr.core.chat.AgentInput
import com.makefunstuff.herdr.core.push.Alerts
import com.makefunstuff.herdr.core.chat.ChatItem
import com.makefunstuff.herdr.core.chat.AwaySummary
import com.makefunstuff.herdr.core.chat.ChatTurns
import com.makefunstuff.herdr.core.chat.AgentCommand
import com.makefunstuff.herdr.core.chat.AgentCommands
import com.makefunstuff.herdr.core.chat.Completions
import com.makefunstuff.herdr.core.chat.Held
import com.makefunstuff.herdr.core.chat.ToolState
import com.makefunstuff.herdr.core.chat.VoiceNotes
import com.makefunstuff.herdr.ui.common.LocalVoiceMessages
import com.makefunstuff.herdr.ui.common.rememberVoiceMessages
import com.makefunstuff.herdr.core.chat.HeldMessage
import com.makefunstuff.herdr.core.chat.ModelPill
import com.makefunstuff.herdr.core.usage.UsageRules
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.makefunstuff.herdr.ui.common.EmptyState
import com.makefunstuff.herdr.ui.common.LocalContainer
import com.makefunstuff.herdr.ui.common.toast
import com.makefunstuff.herdr.ui.design.ChatComposer
import com.makefunstuff.herdr.ui.design.ChatSurface
import com.makefunstuff.herdr.ui.design.ComposerIconButton
import com.makefunstuff.herdr.ui.design.PrimaryButton
import com.makefunstuff.herdr.ui.design.SessionHeader
import com.makefunstuff.herdr.ui.design.SessionMode
import com.makefunstuff.herdr.ui.design.SessionModeBar
import com.makefunstuff.herdr.ui.design.LocalBarDrawer
import com.makefunstuff.herdr.ui.design.LocalInTab
import com.makefunstuff.herdr.ui.code.AddedRemoved
import com.makefunstuff.herdr.ui.common.rememberAttacher
import com.makefunstuff.herdr.ui.images.AttachMenu
import com.makefunstuff.herdr.ui.images.ChatImages
import com.makefunstuff.herdr.ui.images.ComposerTray
import com.makefunstuff.herdr.ui.images.LocalChatImages
import com.makefunstuff.herdr.ui.images.rememberImageTray
import androidx.compose.runtime.CompositionLocalProvider
import com.makefunstuff.herdr.core.host.Attachments
import com.makefunstuff.herdr.ui.common.rememberDraft
import com.makefunstuff.herdr.data.DraftStore
import com.makefunstuff.herdr.ui.design.HerdrIcons
import com.makefunstuff.herdr.ui.design.LoadingState
import com.makefunstuff.herdr.ui.design.NewLine
import com.makefunstuff.herdr.ui.design.NewestButton
import com.makefunstuff.herdr.ui.design.rememberStickToBottom
import com.makefunstuff.herdr.ui.common.StatusDot
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import com.makefunstuff.herdr.ui.manage.AgentActionsSheet
import com.makefunstuff.herdr.ui.manage.ManageRow
import com.makefunstuff.herdr.ui.spaces.TabMenuDialogs
import com.makefunstuff.herdr.ui.spaces.TabMenuOpen
import com.makefunstuff.herdr.ui.spaces.TabMenuRows
import com.makefunstuff.herdr.ui.spaces.rememberTabMenu
import com.makefunstuff.herdr.core.board.TabMenus
import com.makefunstuff.herdr.ui.theme.Herdr
import com.makefunstuff.herdr.ui.theme.Radius
import com.makefunstuff.herdr.ui.theme.Space
import com.makefunstuff.herdr.ui.theme.color
import com.makefunstuff.herdr.ui.theme.title
import kotlinx.coroutines.launch

/**
 * An agent as a chat: its conversation, its state, its questions with their choices, and a box to
 * send the next prompt. The terminal is one tap away for anything the chat can't do.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AgentScreen(nav: NavController, machineId: String, paneId: String) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session = container.hosts.session(machineId)
    if (session == null) {
        EmptyState("Machine not found", "It may have been removed.")
        return
    }
    val host by session.state.collectAsStateWithLifecycle()
    val snapshot = host.view
    // One of herdr-core's terminals (the desktop app's), not a classic herdr pane.
    val onCore = HcMapping.address(paneId) != null
    val agent = snapshot?.agents?.firstOrNull { it.paneId == paneId }
    val pane = snapshot?.pane(paneId)
    val status = agent?.agentStatus ?: pane?.agentStatus ?: AgentStatus.Unknown

    // What the agent is working on: herdr's title for it, or the title the agent gives its terminal.
    val activity = agent?.let { it.title?.takeIf { t -> t.isNotBlank() } ?: it.terminalTitle?.takeIf { t -> t.isNotBlank() } }

    val name = agent?.let { it.name?.takeIf { n -> n.isNotBlank() } ?: it.displayName } ?: pane?.displayName ?: paneId
    // The task it works on, from the boards as last read (Shepherdr 3's too): it names the chat and its sheet.
    val boards = com.makefunstuff.herdr.ui.board.rememberBoards()
    val task = remember(boards, agent, snapshot) {
        val a = agent ?: return@remember null
        val home = HomeAgent(machineId, host.machine.label, a, snapshot?.location(a.workspaceId, a.tabId).orEmpty(), snapshot?.workspace(a.workspaceId)?.label.orEmpty())
        Home.taskOf(home, boards.firstOrNull { it.machineId == machineId }?.tasks.orEmpty())
    }
    // Whose chat it is (3.1's header): its task, an Assistant, its own name or what its terminal says it works on;
    // under it its CLI, space › tab (the space alone for an Assistant), machine when there are several, folder.
    val workspaceLabel = agent?.let { snapshot?.workspace(it.workspaceId)?.label?.ifBlank { null } }
    val machines by container.hosts.hosts.collectAsStateWithLifecycle()
    // A space's own agent is titled by its space, as 3.1's phone header does; a task's by its key and
    // title, anything else by what it calls itself. The CLI, machine and folder go under it.
    val spaceHeading = workspaceLabel?.takeIf { !it.startsWith("Other terminals") && task == null && agent?.shepherdrSpace == null }
    val heading = spaceHeading
        ?: agent?.let { ChatHeader.agentTitle(it, task?.let { t -> ChatHeader.task(t.name, t.title) }, workspaceLabel?.takeIf { w -> !w.startsWith("Other terminals") }) }
        ?: name
    val place = when {
        spaceHeading != null -> null
        agent?.shepherdrSpace != null -> workspaceLabel
        else -> snapshot?.let { s -> pane?.let { s.location(it.workspaceId, it.tabId) } }
    }
    val contextLine = agent?.let { ChatHeader.agentLine(it, heading, place, ChatHeader.machine(host.machine.label, machines.size)) }
        ?: ChatHeader.line(place, ChatHeader.machine(host.machine.label, machines.size), ChatHeader.folder(pane?.foregroundCwd ?: pane?.cwd))
    // A tap on it goes to its task, its space's Assistant, else its machine's spaces.
    val panes = com.makefunstuff.herdr.LocalPanes.current
    val openPlace: (() -> Unit)? = when {
        LocalBubble.current != null -> null
        task != null && host.onShepherdr -> ({ panes.openBoard(nav, machineId, task.id, alone = true) })
        agent?.shepherdrSpace != null -> ({ panes.open(nav, Routes.coordinator(machineId, agent.shepherdrSpace)) })
        else -> ({ nav.navigate(Routes.machine(machineId)) })
    }
    val placeAction = when {
        task != null && host.onShepherdr -> "Open ${task.name}"
        agent?.shepherdrSpace != null -> "Open the Assistant's chat"
        else -> "Open ${host.machine.label}'s spaces"
    }
    // Floating over other apps as a bubble, from here; in that bubble, back to the app.
    val bubbleChat = remember(machineId, paneId) { BubbleChat.Agent(machineId, paneId) }
    val float = rememberFloat(bubbleChat, heading, host.machine.label)
    val inBubble = LocalBubble.current != null
    // The Spaces drawer and whether this screen sits in a tab strip (where its menu icon shows).
    val barDrawer = LocalBarDrawer.current
    val inTab = LocalInTab.current

    // The chat is open: its notification has done its job.
    LaunchedEffect(machineId, paneId) { container.inbox.dismiss(Alerts.agentTag(machineId, paneId)) }
    // The launcher's recent agents: this one first, as "claude · api-server".
    val shortcutTitle = agent?.let { a -> listOfNotNull(a.agent ?: name, snapshot?.workspace(a.workspaceId)?.label?.ifBlank { null }).joinToString(" · ") }
    LaunchedEffect(machineId, paneId, shortcutTitle) { shortcutTitle?.let { container.shortcuts.opened(machineId, paneId, it, host.machine.label) } }
    // A finish shown here is seen: the Agents screen no longer lists it as new.
    val finished = agent?.takeIf { it.agentStatus == AgentStatus.Done }?.let { it.completionSeq ?: it.stateChangeSeq }
    LaunchedEffect(machineId, paneId, finished) { finished?.let { container.seen.mark(machineId, paneId, it) } }

    val chat = remember(session, paneId) { AgentChat(session, paneId, scope) }
    DisposableEffect(chat) {
        chat.start()
        onDispose { chat.close() }
    }
    val state by chat.state.collectAsStateWithLifecycle()

    // Kept per chat across navigation, rotation and restarts; cleared only once the message is sent.
    var draft by rememberDraft(DraftStore.agent(machineId, paneId))
    var sending by remember { mutableStateOf(false) }
    var showKeys by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val stick = rememberStickToBottom(listState)
    // Pictures for the agent wait in the composer (and are copied to its machine) until the message goes.
    val tray = rememberImageTray(DraftStore.agent(machineId, paneId), machineId, session, host.online)
    // A file for the agent: copied to its machine, then named at the start of the draft.
    val attach = rememberAttacher(session, onAttached = { path -> draft = Attachments.withMention(draft, path) }, onImage = tray::add)
    var attachMenu by remember { mutableStateOf(false) }

    // What was sent while it worked waits above the composer; the quick replies; the model's details.
    val chatKey = DraftStore.agent(machineId, paneId)
    val composerState by container.composer.state.collectAsStateWithLifecycle()
    val held = composerState.held[chatKey].orEmpty()
    val replies = composerState.replies
    var heldSending by remember { mutableStateOf(false) }
    var heldOpen by remember { mutableStateOf(false) }
    var modelSheet by remember { mutableStateOf(false) }
    // Its tab in Shepherdr 3's tab bar, when it has one: the tab menu (Restart, Switch agent, Model…) acts on it.
    val tabMenu = rememberTabMenu()
    val work = com.makefunstuff.herdr.ui.board.rememberWorkBoards()[machineId]
    val tab = remember(work, paneId, agent?.shepherdrSpace) {
        work?.takeIf { host.onShepherdr }?.let { TabMenus.tabOf(it.spaces, paneId, agent?.shepherdrSpace) }
    }
    val kind = agent?.agent?.takeIf { it.isNotBlank() }
    val pill = remember(agent?.tokens, state.use) { ModelPill.of(agent?.tokens.orEmpty(), state.use) }
    // Its folder, for `@` files; its own `/` commands. Read over SSH the first time each is asked for.
    val cwd = (agent?.cwd ?: pane?.foregroundCwd ?: pane?.cwd)?.ifBlank { null }
    var commands by remember(machineId, kind, cwd) { mutableStateOf<List<AgentCommand>?>(null) }
    var files by remember(machineId, cwd) { mutableStateOf<List<String>?>(null) }
    // Why a list couldn't be read: it isn't asked for again while the chat is open.
    var commandsFailed by remember(machineId, kind, cwd) { mutableStateOf<String?>(null) }
    var filesFailed by remember(machineId, cwd) { mutableStateOf<String?>(null) }
    val lister = remember(session) { AgentCommands.Client { command, timeout -> session.awaitConnection().run(command, timeout) } }

    // The clock the turns are timed by: ticking each second while the agent works.
    var now by remember { mutableLongStateOf(container.clock()) }
    LaunchedEffect(status) {
        now = container.clock()
        while (status == AgentStatus.Working) {
            delay(1_000)
            now = container.clock()
        }
    }
    // When the chat was last on screen, read each time it comes back; written when it goes.
    var since by remember { mutableLongStateOf(container.looked.at(machineId, paneId)) }
    var back by remember { mutableLongStateOf(container.clock()) }
    var awayHidden by remember { mutableStateOf(false) }
    LifecycleStartEffect(machineId, paneId) {
        since = container.looked.at(machineId, paneId)
        back = container.clock()
        awayHidden = false
        onStopOrDispose { container.looked.mark(machineId, paneId, container.clock()) }
    }

    fun keys(k: List<String>) {
        scope.launch {
            runCatching { AgentInput.keys(session.awaitAgent(paneId), paneId, k, named = agent != null) }.onFailure { context.toast(it.message ?: "Couldn't send keys") }
            session.refresh()
        }
    }

    // The question docked over the composer: an answer on its way, a "No, tell it…" being written,
    // the reply after Amend, and whether it stays open while the keyboard is up.
    val guard = LocalGuard.current
    val view = LocalView.current
    val composerFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var answering by remember { mutableStateOf(false) }
    var telling by remember { mutableStateOf<Telling?>(null) }
    var amending by remember { mutableStateOf(false) }
    var cardOpen by remember { mutableStateOf(false) }
    val prompt = state.prompt
    // A new question (or none): what was begun for the last one is over.
    LaunchedEffect(prompt?.question, status) {
        if (status != AgentStatus.Blocked || telling?.prompt?.same(prompt) == false) telling = null
        if (status != AgentStatus.Blocked) amending = false
        cardOpen = false
    }

    fun reply() {
        composerFocus.requestFocus()
        keyboard?.show()
    }

    /** Carries out [block] on the question shown, which it checks is still on the agent's screen. */
    fun answer(block: suspend (com.makefunstuff.herdr.core.chat.AgentPort) -> Unit) {
        if (answering) return
        answering = true
        // A light confirmation under the thumb.
        view.confirmTap()
        scope.launch {
            runCatching { block(session.awaitAgent(paneId)) }.onFailure { context.toast(it.message ?: "Couldn't answer") }
            answering = false
            session.refresh()
        }
    }

    fun press(p: PromptPress) {
        val asked = prompt
        val named = agent != null
        when (p) {
            is PromptPress.Option -> {
                if (asked == null) return
                if (!asked.complete || asked.fullRequest) {
                    context.toast("Review the full request in the terminal menu before choosing")
                    panes.open(nav, Routes.terminal(machineId, paneId))
                    return
                }
                if (asked.requiresExplicitReview(p.index)) {
                    context.toast("Review the full permission scope in the terminal before choosing")
                    panes.open(nav, Routes.terminal(machineId, paneId))
                    return
                }
                val choose = { answer { api -> AgentInput.choose(api, paneId, asked, p.index, named) } }
                when {
                    // Scoped and permanent grants use the same guard as the Decision Deck.
                    shouldGuardAlways(asked, p.index) -> guard.run(
                        Guarded.AlwaysAllow, "${asked.shortLabel(p.index)}?",
                        listOfNotNull(
                            asked.options[p.index].description?.takeIf { it.isNotBlank() }, asked.evidenceSummary(),
                        ).joinToString("; "), choose,
                    )
                    isAmbiguousApproval(asked, p.index) -> {
                        context.toast("Review the full request in the terminal menu before choosing")
                        panes.open(nav, Routes.terminal(machineId, paneId))
                    }
                    else -> choose()
                }
            }
            is PromptPress.Tell -> if (asked != null) { telling = Telling(asked, p.index); reply() }
            is PromptPress.Ticks -> if (asked != null) {
                if (p.indices.any { asked.needsGuard(it) || asked.requiresExplicitReview(it) }) {
                    context.toast("Review every selected permission scope in the terminal before choosing")
                    panes.open(nav, Routes.terminal(machineId, paneId))
                } else answer { api -> AgentInput.tick(api, paneId, asked, p.indices, named) }
            }
            is PromptPress.Key -> {
                keys(listOf(p.key))
                if (p.reply) { amending = true; reply() }
            }
            is PromptPress.Keys -> keys(p.keys)
        }
    }

    /** Sends what is typed, or a quick [reply] (the draft and its pictures stay as they are).
     * [onSent] runs only when the send succeeded, [onFailed] only when it failed, so a composer
     * can clear or restore its own state then. */
    fun send(reply: String? = null, onSent: (() -> Unit)? = null, onFailed: (() -> Unit)? = null) {
        val typed = reply ?: draft
        val pictures = if (reply == null) tray.images else emptyList()
        // The pictures are named in front of what you typed.
        val text = if (reply == null) tray.message(typed) else reply
        if (text.isEmpty() || sending || (reply == null && tray.waiting)) return
        // A follow-up (recovered after a denial, or handed over from Inspect diff & steer) was written
        // as the next prompt, not as an answer. While the agent asks something it stays in the box:
        // typed into that menu, its Enter would pick whatever is highlighted there.
        val recovered = reply == null && container.drafts.hasFollowUp(chatKey)
        // An explicit "No, tell it…" (telling) sends No first and then the words as the next prompt
        // (AgentInput.refuseAndTell), which is safe with a follow-up draft; only a raw send or an
        // implicit "Type something" answer would be typed into the menu.
        if (recovered && status == AgentStatus.Blocked && telling == null) {
            context.toast("Answer the agent's question first. Your message stays here.")
            return
        }
        // You wrote: what happened while you were away is behind you.
        awayHidden = true
        val at = container.clock()
        // While it works, the words wait above the composer rather than land in the middle of its turn.
        if (Held.holds(status, named = agent != null)) {
            container.composer.hold(chatKey, text, at)
            if (reply == null) {
                draft = DraftStore.afterSend(draft, typed)
                tray.sent(pictures)
                // Held, it goes only as a prompt ([sendHeld]).
                container.drafts.clearFollowUp(chatKey)
            }
            onSent?.invoke()
            return
        }
        sending = true
        val blocked = status == AgentStatus.Blocked
        // What the words answer: "No, tell it…" (the no, then the words as the next prompt), the question's own
        // "Type something." row, or (after Amend, or for a question with neither) typed into its screen.
        val tell = telling?.takeIf { blocked }
        val own = prompt?.takeIf { blocked && tell == null && !amending && it.customIndex != null && !it.multiSelect }
        // Counted before the send, so a transcript that is quicker than this call still confirms it.
        if (!blocked || tell != null) chat.addPending(text)
        // What you just said is the newest line: bring the chat to its end, also if you had scrolled up.
        stick.sent()
        scope.launch {
            runCatching {
                val api = session.awaitAgent(paneId)
                when {
                    tell != null -> AgentInput.refuseAndTell(api, paneId, tell.prompt, tell.index, text, named = agent != null)
                    own != null -> AgentInput.typeAnswer(api, paneId, own, text, named = agent != null)
                    // Only as a prompt: if the agent started asking meanwhile, the message is kept, not typed.
                    recovered -> AgentInput.sendPromptOnly(api, paneId, text)
                    else -> AgentInput.send(api, paneId, text, named = agent != null, blocked = blocked)
                }
            }.onSuccess {
                if (reply == null) {
                    draft = DraftStore.afterSend(draft, typed)
                    tray.sent(pictures)
                    if (recovered) container.drafts.clearFollowUp(chatKey)
                }
                telling = null
                amending = false
                onSent?.invoke()
            }.onFailure {
                if (!blocked || tell != null) chat.dropPending(text)
                context.toast(it.message ?: "Couldn't send")
                onFailed?.invoke()
            }
            sending = false
            session.refresh()
        }
    }

    /**
     * A voice message copied to the machine ([remote]), to the agent: its path as an `@` mention, the
     * way a file goes to a herdr agent, which its program (Claude Code, Codex, pi) reads itself. While
     * the agent works it is held like typed words, and also while it asks something: typed into its
     * question, the path would answer it. Refused, it throws, and the message waits to retry.
     */
    suspend fun deliverVoice(remote: String) {
        val text = Attachments.mention(remote)
        if (Held.holds(status, named = agent != null) || status == AgentStatus.Blocked) {
            container.composer.hold(chatKey, text, container.clock())
            return
        }
        chat.addPending(text)
        stick.sent()
        try {
            AgentInput.send(session.awaitAgent(paneId), paneId, text, named = agent != null, blocked = false)
        } catch (t: Throwable) {
            chat.dropPending(text)
            throw t
        }
        session.refresh()
    }
    val voice = rememberVoiceMessages(
        chatKey,
        online = host.online,
        upload = { file, name -> file.inputStream().use { session.upload(name, it) } },
        deliver = { remote, _ -> deliverVoice(remote) },
        fetch = { remote -> session.fetchImage(remote) },
        machine = machineId,
        board = { session.workBoardOrNull() },
    )

    /** A held message, now: sent as typed then (Claude Code and Codex take words mid-turn as their next). */
    fun sendHeld(m: HeldMessage) {
        if (heldSending || sending || !Held.canSend(status, false)) return
        // Claimed first: Start work's first message on herdr-core may be going by itself at this moment.
        val claimed = container.composer.take(chatKey, m.id) ?: return
        heldSending = true
        awayHidden = true
        chat.addPending(m.text)
        stick.sent()
        scope.launch {
            runCatching {
                // A held message waits while the agent asks ([Held.canSend]); it is never typed into a
                // question that came up between the tap and the send.
                val api = session.awaitAgent(paneId)
                if (agent != null) AgentInput.sendPromptOnly(api, paneId, m.text)
                else AgentInput.send(api, paneId, m.text, named = false, blocked = false)
            }
                .onFailure {
                    container.composer.restore(chatKey, claimed)
                    chat.dropPending(m.text)
                    context.toast(it.message ?: "Couldn't send")
                }
            heldSending = false
            session.refresh()
        }
    }

    // Turns folded or opened by hand stay as they were left, also once the turn settles.
    val opened = remember(machineId, paneId) { mutableStateMapOf<String, Boolean>() }
    val zone = remember { container.briefWork.zone() }
    val turns = remember(state.items, state.turns) { ChatTurns.of(state.items, state.turns) }
    val steps = remember(state.turns) { ChatTurns.Steps(state.turns) }
    // The turns are timed on the machine's clock: one running ahead of the phone's shows as steps from the future.
    var ahead by remember(machineId) { mutableLongStateOf(0L) }
    LaunchedEffect(state.turns) { ahead = maxOf(ahead, ChatTurns.ahead(state.turns, container.clock())) }
    val machineNow = now + ahead
    // The newest turn runs while the agent works or asks; not once a message was sent over it and the transcript hasn't shown it yet.
    val live = when {
        state.pending.isNotEmpty() -> null
        status == AgentStatus.Working -> ChatRow.Live.Working
        status == AgentStatus.Blocked -> ChatRow.Live.Blocked
        else -> null
    }
    // Voice messages still on the phone (on their way, or not sent) come after what the agent has.
    // One whose `@path` is on its way already shows as that.
    val waitingVoice = voice.notes.filter { n -> !n.sent && state.pending.none { p -> n.remote != null && VoiceNotes.mentioned(p.text) == n.remote } }
    val rows = remember(turns, steps, live, opened.toMap(), machineNow, state.pending, state.source, state.screen, state.truncated, state.thinking, state.fxLive, waitingVoice) {
        buildList {
            if (state.truncated) add(ChatRow.Info("truncated", "Earlier messages aren't loaded"))
            when (state.source) {
                AgentChat.Source.Transcript -> addAll(
                    chatRows(turns, steps, live, opened, machineNow, state.thinking, state.fxLive) { at -> clock(at - ahead, now, zone) },
                )
                AgentChat.Source.Screen -> {
                    add(ChatRow.Info("screen-note", "No transcript for this agent, so this is its screen"))
                    // TUIs pad with blank rows; one blank line is enough on a phone.
                    val screen = state.screen.lines().takeLast(200).joinToString("\n").replace(Regex("\n\\s*\n(\\s*\n)+"), "\n\n")
                    if (screen.isNotBlank()) add(ChatRow.Screen(screen))
                }
                AgentChat.Source.Loading -> {}
            }
            state.pending.forEachIndexed { i, p ->
                add(ChatRow.User(ChatItem.User("$i", p.text), pending = true))
            }
            waitingVoice.forEach { add(ChatRow.Voice(it)) }
        }
    }
    val liveHead = rows.any { it is ChatRow.Head && it.live != null }
    // Whether any tool call in the chat produced a file diff worth inspecting.
    // All tool calls across every turn (including folded/settled ones) plus live fx tools.
    // Reading from rows would miss tools in folded turns. A tool can appear in both the turns
    // and the live fx, so every list derived from these keeps its position in the key.
    val allTools = remember(turns, state.fxLive) { turns.flatMap { it.work.filterIsInstance<ChatItem.Tool>() } + state.fxLive.filterIsInstance<ChatItem.Tool>() }
    // Each tool's resolved line: repo-relative paths from the steps, and no diff for a failed
    // edit (it changed nothing). The raw call diffs are absolute and can outlive a failure.
    val toolLines = remember(allTools, steps) { allTools.map { tool -> tool to ChatTurns.line(tool, steps) } }
    val hasDiffs = remember(toolLines, steps) {
        toolLines.any { (tool, line) ->
            tool.state != ToolState.Failed && steps.of(tool.id).none { it.failed } && line.diffs.isNotEmpty()
        }
    }
    val typing = typingInShortWindow()
    // The newest turn's header says it works; with the strip hidden for the keyboard and no such header, a line under the chat does.
    val thinking = rows.any { it is ChatRow.Thinking || (it is ChatRow.Thought && it.live) }
    val workingLine = status == AgentStatus.Working && typing && !liveHead && !thinking
    // At the newest message, and brought down to every new one: the rules every chat shares.
    stick.Follow(remember(rows) { rows.filter { it.isMessage }.map { it.key } }, content = rows to workingLine)
    stick.SentWith(voice.notes.map { it.id })
    // What happened since the chat was last on screen, until hidden or until you write.
    val away = remember(state.turns, since, back, ahead, live) {
        // Never looked at (0) stays 0: a machine clock ahead of the phone's must not make it a time in 1970.
        AwaySummary.of(state.turns, if (since > 0) since + ahead else 0, back + ahead, live != null)
    }?.takeIf { !awayHidden && state.source == AgentChat.Source.Transcript }

    val imeUp = WindowInsets.isImeVisible
    // The quick replies, when on: for an empty box, while the agent isn't asking something.
    val chips = replies.on && replies.shown.isNotEmpty() && agent != null && draft.isEmpty() && tray.isEmpty && status != AgentStatus.Blocked && !typing
    val guardState by container.guard.state.collectAsStateWithLifecycle()
    // The session's mode: Chat, Diff, Steps or Term, switched from the mode bar under the header.
    // Chat, Diff and Steps render in-session; Term opens the live terminal screen in one tap and
    // stays selected, so returning lands on Term's in-session home below.
    var sessionMode by rememberSaveable(machineId, paneId) { mutableStateOf(SessionMode.Chat) }
    // Steering draft for the Diff mode's composer (reuses ChatComposer's voice/dictation lifecycle).
    var steeringDraft by rememberSaveable(machineId, paneId) { mutableStateOf("") }
    BackHandler(enabled = sessionMode != SessionMode.Chat) {
        sessionMode = SessionMode.Chat
    }
    Scaffold(
        containerColor = Herdr.colors.ground,
        topBar = {
            if (!typing) Column {
                SessionHeader(
                    title = heading,
                    subtitle = contextLine.ifEmpty { null },
                    statusColor = status.color(),
                    statusWord = when {
                        // A plain pane with no agent and no known state says nothing; an agent
                        // with an unknown state shows its own label when it has one.
                        agent == null && status == AgentStatus.Unknown -> null
                        status == AgentStatus.Unknown -> agent?.statusLabel?.takeIf { it.isNotBlank() && it != "unknown" } ?: status.title()
                        else -> status.title()
                    },
                    onBack = if (inBubble) null else ({ nav.popBackStack() }),
                    onFleet = if (inBubble || inTab) null else ({
                        // Fleet opens the Spaces drawer; in a tab the header's own Spaces icon
                        // is already there. Without a drawer, fall back to the tasks screen.
                        val open = barDrawer
                        if (open != null) open() else nav.navigate(Routes.TASKS) {
                            popUpTo(nav.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }),
                    onTitle = openPlace,
                    titleAction = placeAction,
                    onMore = { menu = true },
                )
                SessionModeBar(
                    selected = sessionMode,
                    onSelect = { mode ->
                        sessionMode = mode
                        // Term opens the pane's live terminal in one tap, pushed over this screen
                        // like the screen's other terminal entries, so Back returns here. The mode
                        // stays selected, so coming back lands on Term's in-session home.
                        if (mode == SessionMode.Term) nav.navigate(Routes.terminal(machineId, paneId))
                    },
                    modifier = Modifier.padding(vertical = Space.s),
                )
            }
        },
    ) { padding ->
        // The top bar's inset comes from the scaffold; the bottom follows the keyboard or the nav bar.
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().imePadding().navigationBarsPadding()) {
            // Only an offline banner here; the status itself is in the header's dot and word.
            if (!typing && !host.online) {
                StatusStrip(status, agent?.statusLabel, null, online = false)
            }
            away?.let { a -> AwayCard(a, onHide = { awayHidden = true }, modifier = Modifier.padding(horizontal = Space.screen).padding(top = Space.s)) }
            val sizes by container.textSizes.state.collectAsStateWithLifecycle()
            // fx's helpers, over the chat and clear of the composer: one chip each, the session's own first.
            if (state.fxOpen != null || state.subagents.isNotEmpty()) FxSubagents(state) { chat.openSubagent(it) }
            when (sessionMode) {
                SessionMode.Chat -> ChatSurface(
                    Modifier.weight(1f).fillMaxWidth(),
                    textScale = sizes.chat,
                    composer = {
                        ChatComposer(
                            draft = draft,
                            onDraft = { draft = it },
                            placeholder = when {
                                status == AgentStatus.Blocked && telling != null -> "Tell it what to do instead…"
                                status == AgentStatus.Blocked && amending -> "Add to your answer…"
                                status == AgentStatus.Blocked && prompt?.customIndex != null && !prompt.multiSelect -> "Type your own answer…"
                                status == AgentStatus.Blocked -> "Type an answer…"
                                agent != null -> "Message ${agent.name?.takeIf { it.isNotBlank() } ?: agent.displayName}"
                                else -> "Type into the pane…"
                            },
                        onSend = ::send,
                        sending = sending,
                        holdSend = attach.uploading || tray.waiting,
                        status = when {
                            sending -> "Sending…"
                            !host.online -> "Not connected"
                            attach.uploading -> "Uploading file…"
                            tray.waiting -> "Copying pictures…"
                            else -> null
                        },
                        leading = {
                            ComposerIconButton(HerdrIcons.Plus, "Attach files", enabled = !attach.uploading, onClick = { attachMenu = true })
                            pill?.let { ModelPillButton(it) { modelSheet = true } }
                        },
                        attachments = { ComposerTray(tray) },
                        voice = voice.recorder,
                        dictation = voice.dictation,
                        attached = !tray.isEmpty,
                        stop = if (status == AgentStatus.Working) ({ keys(listOf("esc")) }) else null,
                        floating = true,
                        focusRequester = composerFocus,
                        completion = if (agent != null && status != AgentStatus.Blocked) ({ query, accept ->
                            Completion(
                                query, kind, cwd, commands, files, if (query.kind == Completions.Kind.Command) commandsFailed else filesFailed,
                                load = {
                                    scope.launch {
                                        if (query.kind == Completions.Kind.Command) {
                                            runCatching { commands = lister.commands(kind.orEmpty(), cwd.orEmpty()) }
                                                .onFailure { commandsFailed = it.message ?: "Couldn't read the machine" }
                                        } else if (cwd != null) {
                                            runCatching { files = lister.files(cwd) }
                                                .onFailure { filesFailed = it.message ?: "Couldn't read the machine" }
                                        }
                                    }
                                },
                                onPick = { accept(it.insert) },
                            )
                        }) else null,
                        above = if (showKeys || status == AgentStatus.Blocked || held.isNotEmpty() || chips) ({
                            Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                                if (held.isNotEmpty()) {
                                    HeldList(
                                        held, status, kind ?: name,
                                        canSend = Held.canSend(status, heldSending || sending),
                                        onSendNow = ::sendHeld,
                                        onDiscard = { container.composer.drop(chatKey, it.id) },
                                        // While it asks something, the question comes first: the rows fold into their caption.
                                        folded = status == AgentStatus.Blocked && !heldOpen,
                                        onUnfold = { heldOpen = true },
                                    )
                                }
                                if (status == AgentStatus.Blocked) {
                                    // Docked over the composer, so it can't scroll away; folded to a line while you write.
                                    val fold = telling != null || (imeUp && !cardOpen)
                                    if (fold) {
                                        PromptBar(
                                            prompt?.question ?: "Waiting for your answer",
                                            telling = telling != null,
                                            onOpen = { if (telling == null) cardOpen = true },
                                            onCancelTell = { telling = null },
                                        )
                                    } else {
                                        PromptCard(
                                            prompt, state.screen, answering = answering,
                                            alwaysGuarded = guardState.asks(Guarded.AlwaysAllow) && container.guard.unlock.canAsk(),
                                            onPress = ::press,
                                            onInspectDiff = if (hasDiffs) ({ sessionMode = SessionMode.Diff }) else null,
                                        )
                                    }
                                }
                                if (showKeys) KeyRow(onKeys = ::keys)
                                if (chips) QuickReplyRow(
                                    replies.shown, onReply = { send(it) },
                                    onEdit = if (inBubble) null else ({ nav.navigate(Routes.COMPOSER) }),
                                )
                            }
                        }) else null,
                    )
                },
            ) { bottom ->
                when {
                    agent == null && pane == null && snapshot != null -> Box(Modifier.padding(bottom = bottom)) {
                        EmptyState("This agent is gone", "Its pane closed, or the agent exited.", icon = HerdrIcons.Bot)
                    }
                    rows.isEmpty() && state.source == AgentChat.Source.Loading -> Box(Modifier.fillMaxSize().padding(bottom = bottom)) {
                        if (host.online) LoadingState("Loading the conversation", Modifier.align(Alignment.Center))
                        else EmptyState("Not connected", host.machine.label, icon = HerdrIcons.Monitor)
                    }
                    rows.isEmpty() -> Box(Modifier.padding(bottom = bottom)) {
                        EmptyState("No messages yet", "Send a prompt to get started.", icon = HerdrIcons.MessagesSquare)
                    }
                    else -> CompositionLocalProvider(LocalChatImages provides ChatImages(machineId, session, container.images, host.online), LocalVoiceMessages provides voice) { LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        // The composer floats over the list's end: its height stays free under the newest entry.
                        contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.m, bottom = bottom + Space.xs),
                        verticalArrangement = Arrangement.spacedBy(Space.m, Alignment.Bottom),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (workingLine) item(key = "working") { WorkingLine(activity) }
                        items(rows.asReversed(), key = { it.key }) { row ->
                            Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                                if (row.key == stick.unread) NewLine()
                                ChatRowView(row, onToggle = { head -> opened[head.turn] = !head.open }, onThought = { t -> opened[t.key] = !t.open })
                            }
                        }
                    } }
                }
                NewestButton(stick, bottom)
            }
                SessionMode.Diff -> {
                    // Diff inspection: every file change the agent has made, with a steer console.
                    // The diffs are the resolved ones (ChatTurns.line): repo-relative paths, and a
                    // failed edit changed nothing so it shows none. Each pair gets a unique key
                    // (tool id + both positions) so the same file edited twice, or a tool listed in
                    // both the turns and the live fx, can't collide in LazyColumn or EditDiff.
                    val allDiffs = remember(toolLines, steps) {
                        buildList {
                            toolLines.forEachIndexed { toolIndex, (tool, line) ->
                                val failed = tool.state == ToolState.Failed || steps.of(tool.id).any { it.failed }
                                if (!failed) line.diffs.forEachIndexed { diffIndex, diff ->
                                    add("${tool.id}/$toolIndex/$diffIndex" to diff)
                                }
                            }
                        }
                    }
                    // Sends steering words safely. While the agent is blocked on a question,
                    // send() itself routes the safe cases: after Amend (Tab already sent) or on a
                    // question that takes your own words it types into the right place; a "No,
                    // tell it…" option goes through refuseAndTell (the denial first, then the
                    // words as the next prompt). Anything else would type into the agent's menu,
                    // where Enter picks the highlighted option by accident — those words stay in
                    // the box. The box clears only when nothing was typed since the send, so
                    // later edits survive.
                    fun sendSteering(text: String) {
                        val trimmed = text.trim()
                        if (trimmed.isBlank()) return
                        val clearIfUnchanged = { if (steeringDraft == text) steeringDraft = "" }
                        if (status == AgentStatus.Blocked) {
                            val asked = prompt
                            val ownAnswer = amending || (asked?.customIndex != null && !asked.multiSelect)
                            val tellIndex = asked?.options?.indices?.firstOrNull { asked.role(it) == OptionRole.TellInstead }
                            when {
                                ownAnswer -> send(trimmed, onSent = clearIfUnchanged)
                                asked != null && tellIndex != null && !sending -> {
                                    telling = Telling(asked, tellIndex)
                                    send(trimmed, onSent = clearIfUnchanged, onFailed = { telling = null })
                                }
                                // A send is in flight: send() would no-op, and telling must not
                                // be left set with nothing on screen to cancel it.
                                sending -> {}
                                else -> context.toast("Answer the agent's question first. Your steering stays here.")
                            }
                        } else {
                            send(trimmed, onSent = clearIfUnchanged)
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        if (allDiffs.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth().padding(Space.screen), contentAlignment = Alignment.Center) {
                                Text("No pending diff to inspect", style = MaterialTheme.typography.bodyMedium, color = Herdr.colors.muted)
                            }
                        } else {
                            LazyColumn(
                                Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = Space.screen, vertical = Space.s),
                                verticalArrangement = Arrangement.spacedBy(Space.m),
                            ) {
                                items(allDiffs, key = { it.first }) { (key, diff) ->
                                    EditDiff(diff, key = key)
                                }
                            }
                        }
                        // The steering console: the ChatComposer carries the question card (folded
                        // to a bar while telling or typing), the held messages and the quick steering
                        // chips in its above slot, so they share the composer's insets and height cap
                        // exactly as in Chat mode.
                        val steerChips = replies.on && replies.shown.isNotEmpty() && agent != null && steeringDraft.isEmpty() && !typing
                        ChatComposer(
                            draft = steeringDraft,
                            onDraft = { steeringDraft = it },
                            placeholder = if (status == AgentStatus.Blocked) "Answer, or steer what happens next…" else "Steer the next edit…",
                            onSend = { sendSteering(steeringDraft) },
                            sending = sending,
                            status = when {
                                sending -> "Sending…"
                                !host.online -> "Not connected"
                                else -> null
                            },
                            voice = voice.recorder,
                            dictation = voice.dictation,
                            voiceLabel = "Hold to steer",
                            focusRequester = composerFocus,
                            modifier = Modifier.fillMaxWidth(),
                            above = if (held.isNotEmpty() || status == AgentStatus.Blocked || steerChips) ({
                                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                                    if (held.isNotEmpty()) {
                                        HeldList(
                                            held, status, kind ?: name,
                                            canSend = Held.canSend(status, heldSending || sending),
                                            onSendNow = ::sendHeld,
                                            onDiscard = { container.composer.drop(chatKey, it.id) },
                                            folded = status == AgentStatus.Blocked && !heldOpen,
                                            onUnfold = { heldOpen = true },
                                        )
                                    }
                                    if (status == AgentStatus.Blocked) {
                                        // While the agent waits on a question, its card stays here:
                                        // Run now and the other choices go through press() with their
                                        // guards intact; folded to a bar while telling or typing.
                                        val fold = telling != null || (imeUp && !cardOpen)
                                        if (fold) {
                                            PromptBar(
                                                prompt?.question ?: "Waiting for your answer",
                                                telling = telling != null,
                                                onOpen = { if (telling == null) cardOpen = true },
                                                onCancelTell = { telling = null },
                                            )
                                        } else {
                                            PromptCard(
                                                prompt, state.screen, answering = answering,
                                                alwaysGuarded = guardState.asks(Guarded.AlwaysAllow) && container.guard.unlock.canAsk(),
                                                modifier = Modifier.weight(1f, fill = false),
                                                onPress = ::press,
                                                runNow = true,
                                            )
                                        }
                                    }
                                    // Quick steering replies, even while a question waits: one tap
                                    // puts the words in the box — never sent straight into the
                                    // agent's menu. Send routes them through sendSteering.
                                    if (steerChips) QuickReplyRow(replies.shown, onReply = { steeringDraft = it }, onEdit = null)
                                }
                            }) else null,
                        )
                    }
                }
                SessionMode.Steps -> {
                    // Steps ledger: every tool call the agent has made, with its state. The key
                    // carries the position, so a tool listed in both the turns and the live fx
                    // can't collide.
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        if (allTools.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth().padding(Space.screen), contentAlignment = Alignment.Center) {
                                Text("No steps yet", style = MaterialTheme.typography.bodyMedium, color = Herdr.colors.muted)
                            }
                        } else {
                            LazyColumn(
                                Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(horizontal = Space.screen, vertical = Space.s),
                                verticalArrangement = Arrangement.spacedBy(Space.xs),
                            ) {
                                items(toolLines.mapIndexed { i, pair -> "${pair.first.id}#$i" to pair }, key = { it.first }) { (_, pair) ->
                                    val (tool, line) = pair
                                    // A tool whose recorded step failed counts as failed here too,
                                    // so Diff and Steps report the same state.
                                    val failed = tool.state == ToolState.Failed || steps.of(tool.id).any { it.failed }
                                    StepLedgerRow(tool, line, failed)
                                }
                            }
                        }
                    }
                }
                SessionMode.Term -> {
                    // Term's in-session home, shown when returning from the live terminal screen
                    // (the mode bar kept Term selected). The full screen has the key bar, scrollback
                    // find and text selection; embedding it inline would need TerminalScreen's
                    // stream/grid/key lifecycle extracted - out of this phase.
                    val dir = (pane?.foregroundCwd ?: pane?.cwd)?.ifBlank { null }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        EmptyState(
                            title = "Terminal · ${pane?.displayName ?: paneId}",
                            body = buildString {
                                append("The full terminal screen has the key bar, scrollback find and text selection.")
                                if (dir != null) append("\n\nWorking directory: $dir")
                            },
                            icon = HerdrIcons.Terminal,
                            action = {
                                PrimaryButton("Open terminal", onClick = { nav.navigate(Routes.terminal(machineId, paneId)) })
                            },
                        )
                    }
                }
            }
        }
    }

    if (menu) {
        AgentActionsSheet(
            task = task,
            session = session,
            agent = agent,
            paneLabel = pane?.displayName ?: paneId,
            onDismiss = { menu = false },
            screenMenu = true,
            // Back from the chat, unless the person has gone elsewhere while it closed.
            onClosed = if (inBubble) null else nav.currentBackStackEntry.let { entry -> { if (nav.currentBackStackEntry == entry) nav.popBackStack() } },
            tabRows = tab?.takeIf { !inBubble }?.let { (space, t) ->
                {
                    TabMenuRows(tabMenu, machineId, space, t, onPicked = { menu = false }) { label, icon, destructive, onClick ->
                        ManageRow(label, icon = icon, destructive = destructive, onClick = onClick)
                    }
                }
            },
            onTerminal = { menu = false; nav.navigate(Routes.terminal(machineId, paneId)) },
            onToggleKeys = { menu = false; showKeys = !showKeys },
            showKeys = showKeys,
            onKey = { menu = false; keys(it) },
            onFloat = float?.let { f -> { menu = false; f() } },
            onOpenApp = if (inBubble) ({ menu = false; container.bubbles.openApp(bubbleChat) }) else null,
            onCode = (agent?.cwd ?: pane?.foregroundCwd ?: pane?.cwd)?.ifBlank { null }?.takeIf { !inBubble }?.let { dir ->
                { menu = false; nav.navigate(Routes.codeAt(CodeSpot(machineId, dir, pane = paneId))) }
            },
            // herdr-core reports no session to follow.
            onActivity = if (inBubble || onCore) null else ({ menu = false; nav.navigate(Routes.activity(machineId, pane = paneId)) }),
        )
    }
    if (modelSheet) pill?.let { p ->
        val latest by container.usage.latest.collectAsStateWithLifecycle()
        val left = kind?.let { UsageRules.leftFor(it, latest[machineId]?.report, container.usage.nowSeconds(), container.usage.zone()) }
        ModelSheet(
            p, agent = listOfNotNull(kind ?: name, host.machine.label).joinToString(" on "),
            stateLabel = agent?.stateLabels?.get(agent.agentStatusRaw)?.takeIf { it != agent.agentStatusRaw },
            reported = agent?.tokens.orEmpty().filterKeys { it != "model" && it != "context" },
            limit = left?.let { "${it.provider.name}: ${it.words}" },
            onUsage = if (inBubble) null else ({ modelSheet = false; nav.navigate(Routes.usage(machineId)) }),
            onDismiss = { modelSheet = false },
            onChange = tab?.takeIf { (_, t) -> TabMenus.Row.Model in TabMenus.rows(t) && !inBubble }?.let { (space, t) ->
                { modelSheet = false; tabMenu.show(TabMenuOpen(machineId, space, t, TabMenus.Row.Model)) }
            },
        )
    }
    TabMenuDialogs(tabMenu)
    if (attachMenu) AttachMenu(attach, tray, online = host.online, onDismiss = { attachMenu = false })
}

/** When a turn started: `10:05` today, `Oct 16, 09:12` before, on the phone's clock. */
internal fun clock(at: Long, now: Long, zone: ZoneId): String {
    val day = Instant.ofEpochMilli(at).atZone(zone).toLocalDate() != Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return DateTimeFormatter.ofPattern(if (day) "MMM d, HH:mm" else "HH:mm", Locale.getDefault()).withZone(zone).format(Instant.ofEpochMilli(at))
}

/** "No, tell it…" being written: the option to press once the words go, on this question. */
private class Telling(val prompt: BlockedPrompt, val index: Int)

/** Under the bar: the agent's state in its colour, and what it is doing. */
@Composable
private fun StatusStrip(status: AgentStatus, label: String?, activity: String?, online: Boolean) {
    val c = Herdr.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().background(c.card).padding(horizontal = Space.screen, vertical = Space.s),
    ) {
        StatusDot(status.color())
        Spacer(Modifier.width(Space.s))
        Text(
            when (status) {
                AgentStatus.Unknown -> label?.takeIf { it != "unknown" } ?: "Status unknown"
                else -> status.title()
            },
            style = MaterialTheme.typography.labelLarge,
            color = status.color(),
        )
        if (activity != null && status != AgentStatus.Blocked) {
            Text(
                " · $activity",
                style = MaterialTheme.typography.bodySmall,
                color = c.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        Spacer(Modifier.weight(1f))
        if (!online) Text("offline", style = MaterialTheme.typography.labelMedium, color = c.faint)
    }
}

@Composable
private fun KeyRow(onKeys: (List<String>) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        listOf(
            "Enter" to "enter", "Esc" to "esc", "↑" to "up", "↓" to "down", "Tab" to "tab", "⇧Tab" to "shift+tab",
            "1" to "1", "2" to "2", "3" to "3", "y" to "y", "n" to "n", "Ctrl+C" to "ctrl+c",
        ).forEach { (label, key) -> KeyButton(label) { onKeys(listOf(key)) } }
    }
}

/**
 * The menu for the word being completed: the agent's commands for `/`, its folder's files for `@`.
 * Each list is read once ([load]) and then filtered on the phone as you type.
 */
@Composable
private fun Completion(
    query: Completions.Query,
    kind: String?,
    cwd: String?,
    commands: List<AgentCommand>?,
    files: List<String>?,
    failed: String?,
    load: () -> Unit,
    onPick: (CompletionRow) -> Unit,
) {
    when (query.kind) {
        Completions.Kind.Command -> {
            val known = AgentCommands.knows(kind)
            LaunchedEffect(known, commands == null) { if (known && commands == null && failed == null) load() }
            // The built-in ones at once, the machine's own when they come.
            val all = commands ?: AgentCommands.builtins(kind)
            val rows = commandRows(Completions.commands(all, query.text))
            CompletionMenu(
                "${kind ?: "Agent"} commands", rows,
                note = when {
                    !known -> "The app doesn't know ${kind ?: "this agent"}'s commands"
                    rows.isEmpty() -> "No command matches /${query.text}"
                    else -> null
                },
                onPick = onPick,
            )
        }
        Completions.Kind.File -> {
            LaunchedEffect(cwd, files == null) { if (cwd != null && files == null && failed == null) load() }
            val rows = fileRows(Completions.files(files.orEmpty(), query.text, limit = 30))
            CompletionMenu(
                "Files in ${cwd?.substringAfterLast('/') ?: "its folder"}", rows,
                note = when {
                    cwd == null -> "Its folder isn't known"
                    failed != null && files == null -> failed
                    files == null -> "Listing the files…"
                    rows.isEmpty() -> "No file matches ${query.text}"
                    else -> null
                },
                onPick = onPick,
            )
        }
    }
}

/** fx's helpers (`<id>/<name>`), as chips over the chat: the session's own first, then those it started. */
@Composable
private fun FxSubagents(state: AgentChat.State, onOpen: (String?) -> Unit) {
    val subs = remember(state.subagents) { fxSubs(state.subagents) }
    if (subs.isEmpty() && state.fxOpen == null) return
    val options = listOf<String?>(null) + subs.map { it.first }
    val labels = listOf("Session") + subs.map { it.second }
    val selected = options.indexOf(state.fxOpen).coerceAtLeast(0)
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.screen),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        options.forEachIndexed { i, address ->
            HerdrChip(labels[i], selected = i == selected, onClick = { onOpen(address) })
        }
    }
}

/** The helpers a session started, depth-first, each as its address and the chip's words. */
private fun fxSubs(list: List<FxSessions.Sub>, depth: Int = 0, out: MutableList<Pair<String, String>> = mutableListOf()): List<Pair<String, String>> {
    for (s in list) {
        val name = (if (depth == 0) "" else "· ".repeat(depth)) + s.name
        out += s.address to name
        fxSubs(s.agents, depth + 1, out)
    }
    return out
}

/** One step in the ledger: the tool's name, its state, and a one-line summary. */
@Composable
private fun StepLedgerRow(tool: ChatItem.Tool, line: ToolLine?, failed: Boolean = tool.state == ToolState.Failed) {
    val c = Herdr.colors
    val stateColor = when {
        failed -> c.red
        tool.state == ToolState.Running -> c.working
        else -> c.done
    }
    val stateWord = when {
        failed -> "failed"
        tool.state == ToolState.Running -> "running"
        else -> "done"
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(Radius.m))
            .background(c.card)
            .hairline(RoundedCornerShape(Radius.m), c.line)
            .padding(horizontal = Space.m, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(stateColor, RoundedCornerShape(Radius.pill)))
        Spacer(Modifier.width(Space.s))
        Column(Modifier.weight(1f)) {
            Text(
                displayName(tool.name),
                style = MaterialTheme.typography.labelLarge,
                color = c.strong,
            )
            Text(
                line?.text ?: tool.summary.lineSequence().firstOrNull().orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = c.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val added = line?.added
        val removed = line?.removed
        if (added != null && removed != null) {
            Spacer(Modifier.width(Space.m))
            AddedRemoved(added, removed)
            Spacer(Modifier.width(Space.m))
        }
        Text(
            stateWord,
            style = MaterialTheme.typography.labelSmall,
            color = stateColor,
        )
    }
}
