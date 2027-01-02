package com.makefunstuff.herdr.ui.start

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.makefunstuff.herdr.LocalPanes
import com.makefunstuff.herdr.Routes
import com.makefunstuff.herdr.core.chat.Dictation
import com.makefunstuff.herdr.core.hc.HcStart
import com.makefunstuff.herdr.core.host.HostSession
import com.makefunstuff.herdr.core.start.AgentLaunch
import com.makefunstuff.herdr.core.start.Folder
import com.makefunstuff.herdr.core.start.StartWork
import com.makefunstuff.herdr.ui.board.rememberWorkBoards
import com.makefunstuff.herdr.ui.board.ADD_THROUGH_COORDINATOR
import com.makefunstuff.herdr.core.board.BoardApi
import com.makefunstuff.herdr.core.board.WorkSpace
import com.makefunstuff.herdr.ui.common.EmptyState
import com.makefunstuff.herdr.ui.common.LocalContainer
import com.makefunstuff.herdr.ui.common.rememberAttacher
import com.makefunstuff.herdr.ui.common.rememberPhoneEars
import com.makefunstuff.herdr.ui.common.toast
import com.makefunstuff.herdr.ui.images.ComposerTray
import com.makefunstuff.herdr.ui.images.rememberImageTray
import com.makefunstuff.herdr.ui.design.BarIcon
import com.makefunstuff.herdr.ui.design.ErrorMessage
import com.makefunstuff.herdr.ui.design.FieldLabel
import com.makefunstuff.herdr.ui.design.HerdrChip
import com.makefunstuff.herdr.ui.design.HerdrField
import com.makefunstuff.herdr.ui.design.HerdrIcons
import com.makefunstuff.herdr.ui.design.HerdrShapes
import com.makefunstuff.herdr.ui.design.HerdrSheet
import com.makefunstuff.herdr.ui.design.HerdrSwitch
import com.makefunstuff.herdr.ui.design.ListRow
import com.makefunstuff.herdr.ui.design.LoadingState
import com.makefunstuff.herdr.ui.design.Notice
import com.makefunstuff.herdr.ui.design.PrimaryButton
import com.makefunstuff.herdr.ui.design.QuietButton
import com.makefunstuff.herdr.ui.design.QuietCard
import com.makefunstuff.herdr.ui.design.RowDivider
import com.makefunstuff.herdr.ui.design.SegmentedPills
import com.makefunstuff.herdr.ui.design.SheetTitle
import com.makefunstuff.herdr.ui.theme.CodeStyle
import com.makefunstuff.herdr.ui.theme.Herdr
import com.makefunstuff.herdr.ui.theme.Space
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Start work from a sentence: what you want first, then how (a board task, which a space's Assistant
 * makes on Shepherdr; or an agent now) and where (the machine, then a
 * recent folder or one found with the folder browser). [machineId] and [text] start it there. The
 * agent is started as herdr starts it: no mode that skips its permission prompts is offered here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartWorkScreen(nav: NavController, machineId: String? = null, text: String = "", boardMode: Boolean? = null) {
    val container = LocalContainer.current
    val panes = LocalPanes.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hosts by container.hosts.hosts.collectAsStateWithLifecycle()
    val starts by container.starts.state.collectAsStateWithLifecycle()
    var words by rememberSaveable { mutableStateOf(text) }
    var board by rememberSaveable { mutableStateOf(boardMode ?: starts.board) }
    var chosen by rememberSaveable { mutableStateOf(machineId ?: starts.machine) }
    var folder by rememberSaveable { mutableStateOf<String?>(null) }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var startNow by rememberSaveable { mutableStateOf(starts.startNow) }

    // Track every dispatch tray key used in this visit so they can all be cleared on real dismissal.
    var dispatchKeys by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    /** Clear every dispatch tray used in this visit. */
    fun clearTrays() {
        dispatchKeys.forEach { key ->
            container.images.current(key).forEach { container.images.remove(key, it.id) }
        }
        dispatchKeys = emptyList()
    }
    /** Dismiss the sheet: clear all dispatch trays used in this visit, then pop. Guarded against double-pop and dismissal while busy. */
    fun dismiss() {
        if (busy) return
        clearTrays()
        if (nav.currentBackStackEntry?.destination?.route == Routes.START) nav.popBackStack()
    }

    // Where each way can run: a board task on a machine with a board, an agent on any machine online.
    val online = hosts.filter { it.online && it.machine.enabled }
    // An agent starts in classic herdr, else in herdr-core (the desktop app's `hc run`).
    val able = online.filter { if (board) it.onShepherdr || it.boardApi is BoardApi.Shp else it.classic || it.herdrCore != null }
    val host = able.firstOrNull { it.machine.id == chosen }
        ?: able.firstOrNull { !board || it.onShepherdr }
        ?: able.firstOrNull()
    val session = host?.let { container.hosts.session(it.machine.id) }
    val mid = host?.machine?.id
    // Shepherdr 3 makes a task through a space's coordinator: the spaces take the repos' place.
    val v2 = board && host?.onShepherdr == true
    val shpBoard = board && host?.boardApi is BoardApi.Shp
    val works = rememberWorkBoards()
    val spaces by key(mid, v2) {
        produceState(works[mid ?: ""]?.spaces, mid, v2) {
            if (!v2 || session == null) return@produceState
            if (value == null) value = runCatching { session.awaitWorkBoard().overview().spaces }.getOrNull()
        }
    }
    var spaceId by rememberSaveable { mutableStateOf<String?>(null) }
    val space = spaces?.let { l -> l.firstOrNull { it.id == spaceId } ?: l.firstOrNull { !it.home } ?: l.firstOrNull() }
    // The folders used and the workspaces'.
    val places = remember(host?.snapshot, host?.herdrCore, starts, mid) {
        mid?.let { StartWork.recentFolders(if (host.classic) host.snapshot else host.view, container.starts.folders(it)) }.orEmpty()
    }
    val place = folder?.takeIf { it.isNotEmpty() } ?: places.firstOrNull()
    // The agents installed there, as herdr's integrations and the machine's programs say; the usual list when it can't say.
    val kinds by produceState<List<String>?>(null, mid, board) {
        value = null
        if (session == null || board) return@produceState
        value = StartWork.installedOn(session)
    }
    // Single selection: "Auto" (first installed) or a specific installed kind. Preserves other runners.
    // When kind is null (fresh open), fall back to the persisted kind for this machine.
    val installedKinds = kinds.orEmpty()
    val effectiveKind = kind ?: mid?.let { starts.kinds[it] }
    val agentKind = when {
        effectiveKind == "Auto" || effectiveKind == null -> installedKinds.firstOrNull()
        installedKinds.contains(effectiveKind) -> effectiveKind
        else -> installedKinds.firstOrNull()
    }

    // Screenshot attach: use rememberImageTray for proper upload handling, keyed by session machine id.
    val draftKey = "dispatch-${mid ?: "none"}"
    LaunchedEffect(draftKey) { dispatchKeys = dispatchKeys + draftKey }
    val attachState = if (session != null) {
        key(session.machine.id) {
            val tray = rememberImageTray(draftKey, session.machine.id, session, host?.online == true)
            val attach = rememberAttacher(session, onAttached = { path ->
                words = com.makefunstuff.herdr.core.host.Attachments.withMention(words, path)
            }, onImage = tray::add)
            Pair(attach, tray)
        }
    } else null
    val attach = attachState?.first
    val tray = attachState?.second
    // Dictate: talk to type into the brief field. State derived from Dictation.state.
    // Dictation is keyed only on phoneEars (not session) so it survives host switches and
    // permission prompts; it is always created, never orphaned.
    val phoneEars = rememberPhoneEars()
    val askMic = com.makefunstuff.herdr.voice.rememberVoiceMic()
    val dictation = remember(phoneEars) {
        Dictation(container.clock, scope) {
            phoneEars.recogniser?.invoke()
        }
    }
    val dictState by dictation.state.collectAsStateWithLifecycle()
    val dictating = dictState is Dictation.State.Listening || dictState is Dictation.State.Writing
    val listening = dictState is Dictation.State.Listening
    val dictError = (dictState as? Dictation.State.Failed)?.message

    // Tick dictation while listening so timeout and errors transition out of Listening.
    // Key on the listening boolean, not the full state (which changes every tick).
    LaunchedEffect(dictation, listening) {
        if (listening) {
            while (dictation.state.value is Dictation.State.Listening) {
                dictation.tick()
                kotlinx.coroutines.delay(150)
            }
        }
    }

    // Dispose dictation on exit or host switch; cancel on lifecycle stop.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(dictation, lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) dictation.cancel()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            dictation.cancel()
        }
    }

    val uploading = attach?.uploading == true || tray?.uploading != null
    // Locked while busy or uploading. The Stop dictation button stays enabled while Listening.
    val locked = busy || uploading
    // Fully locked: also while dictating, for the CTA, brief field, chips, and mode pills.
    val fullyLocked = locked || dictating

    fun askCoordinator(s: HostSession, m: String, words: String, to: WorkSpace) {
        val (title, desc) = StartWork.task(words)
        // When startNow is on, ask the coordinator to start the worktree right away.
        // Use desc (from StartWork.task) as the body, with tray images prepended if any.
        val base = tray?.message(desc) ?: desc
        val brief = listOfNotNull(
            base.takeIf { it.isNotBlank() },
            "Start the worktree now — begin working on this task immediately.".takeIf { startNow },
        ).joinToString("\n\n")
        val pictures = tray?.images.orEmpty()
        busy = true
        scope.launch {
            runCatching { s.awaitWorkBoard().addTask(to.id, title, brief) }
                .onSuccess {
                    tray?.sent(pictures)
                    clearTrays()
                    container.starts.started(m, null, board = true, startNow = startNow)
                    context.toast(it)
                    nav.popBackStack()
                    panes.openBoard(nav, m)
                }
                .onFailure { context.toast(it.message ?: "Shepherdr refused") }
            busy = false
        }
    }

    fun startAgent(s: HostSession, m: String, words: String, body: String, k: String, dir: String) {
        val classic = host?.classic == true
        val snapshot = if (classic) host?.snapshot else host?.view
        val pictures = tray?.images.orEmpty()
        busy = true
        scope.launch {
            runCatching {
                val taken = snapshot?.agents?.mapNotNull { it.name }.orEmpty()
                val name = StartWork.agentName(words, k, taken)
                if (classic) AgentLaunch.inFolder(s.awaitApi(10_000), snapshot, dir, k, name, body).also { s.refresh() }
                else {
                    // herdr-core alone: `hc run` in the folder, in the desktop app's space that sits there (else Other terminals).
                    val ws = HcStart.spaceIn(snapshot, dir)
                    val space = ws?.let { id -> snapshot?.workspaces?.firstOrNull { it.workspaceId == id } }
                    val place = ws?.let { HcStart.place(it, space?.label.orEmpty(), name) } ?: HcStart.Place(null, null, emptyMap())
                    val client = s.awaitHerdrCore(10_000, ws)
                    // A Windows machine (Git Bash) runs hc's lines with cmd.exe: asked once, as the health page asks.
                    val windows = runCatching { HcStart.windows(s.awaitConnection(10_000).run("uname -s", timeoutSeconds = 10).stdout) }.getOrDefault(false)
                    val pane = HcStart.launch(client, place, dir, StartWork.STARTABLE[k] ?: k, name, windows)
                    container.starts.started(m, dir, board = false, startNow = startNow, kind = effectiveKind ?: "Auto")
                    // The chat opens now, the sentence held above its box (to send or discard by hand meanwhile). It goes
                    // in once the agent says it waits, on the app's scope so leaving the chat doesn't lose it, and only
                    // while it is still held there; else it stays held, and a toast says why.
                    if (body.isNotBlank()) {
                        val key = com.makefunstuff.herdr.data.DraftStore.agent(m, pane)
                        val held = container.composer.hold(key, body, container.clock())
                        container.scope.launch {
                            var claimed = false
                            val why = HcStart.deliver(
                                client, pane, body,
                                wanted = { container.composer.held(key).any { it.id == held.id } },
                                // Taken off the list as it goes, so Send now can't send it as well.
                                claim = { (container.composer.take(key, held.id) != null).also { claimed = it } },
                            )
                            // Claimed and refused: back above the box.
                            if (why != null && claimed) container.composer.restore(key, held)
                            if (why != null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                com.makefunstuff.herdr.ui.design.Toasts.show("What you said didn't go in to $k ($why): it waits above its chat's box")
                            }
                        }
                    }
                    kotlinx.coroutines.withTimeoutOrNull(10_000) { s.state.first { st -> st.view?.panes?.any { it.paneId == pane } == true } }
                    pane
                }
            }
                .onSuccess { pane ->
                    tray?.sent(pictures)
                    clearTrays()
                    // herdr-core's start was recorded as soon as it ran.
                    if (classic) container.starts.started(m, dir, board = false, startNow = startNow, kind = effectiveKind ?: "Auto")
                    nav.popBackStack()
                    panes.open(nav, Routes.agent(m, pane))
                }
                .onFailure { context.toast(it.message ?: "Couldn't start $k") }
            busy = false
        }
    }

    fun go() {
        if (fullyLocked || tray?.waiting == true) return
        val s = session ?: return
        val m = mid ?: return
        val wordsTrimmed = words.trim()
        val body = tray?.message(wordsTrimmed) ?: wordsTrimmed
        if (body.isBlank()) return
        if (v2) {
            askCoordinator(s, m, wordsTrimmed, space ?: return)
        }
        else if (shpBoard) {
            context.toast("simple-herdr-projects boards can't be dispatched from here. Use the board directly.")
        }
        else if (!board) {
            startAgent(s, m, wordsTrimmed, body, agentKind ?: return, place ?: return)
        }
    }

    val focus = remember { FocusRequester() }
    var focusRequested by rememberSaveable { mutableStateOf(false) }
    val c = Herdr.colors
    // The browser opens beside the folder chosen (in the folder it is in), else at home.
    val near = place?.takeIf { it.startsWith("/") || it.startsWith("~") }?.let { Folder(it.trimEnd('/'), emptyList()).parent }
    // Dispatch as a modal bottom sheet: bottom-aligned, scrim behind, standard drag handle.
    HerdrSheet(
        onDismissRequest = {
            if (browsing) browsing = false else dismiss()
        },
        confirmDismiss = !busy && !browsing,
        shouldDismissOnBackPress = false,
    ) label@ {
        BackHandler {
            when {
                browsing -> browsing = false
                busy -> { /* do nothing while sending */ }
                else -> dismiss()
            }
        }
        if (browsing && session != null) {
            FolderBrowser(session, start = near, onDismiss = { browsing = false }) {
                browsing = false
                folder = it
            }
            return@label
        }
        // Title.
        Column(Modifier.fillMaxWidth().padding(top = Space.s)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Dispatch task", style = MaterialTheme.typography.headlineMedium, color = c.strong,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        when {
                            board && v2 -> "Board task · Shepherdr"
                            shpBoard -> "Board task · simple-herdr-projects"
                            board -> "Board task"
                            else -> "Agent now"
                        },
                        style = CodeStyle, color = c.muted,
                    )
                }
                BarIcon(HerdrIcons.X, "Close", { dismiss() }, enabled = !busy)
            }
        }
        if (online.isEmpty()) {
            EmptyState(
                if (hosts.isEmpty()) "No machines yet" else "No machine online",
                if (hosts.isEmpty()) "Add a machine that runs herdr, and work can start there from here." else "Work starts once one of your machines answers.",
                icon = HerdrIcons.Monitor,
            )
            return@label
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Space.screen),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            // Machine picker chips. Locked while busy/uploading/dictating.
            if (able.isNotEmpty()) {
                Text("Machine", style = MaterialTheme.typography.titleSmall, color = c.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    able.forEach { h ->
                        HerdrChip(
                            selected = h.machine.id == mid,
                            onClick = { if (!fullyLocked) { chosen = h.machine.id; folder = null; kind = null; spaceId = null } },
                            label = { Text(h.machine.label, maxLines = 1) },
                            enabled = !fullyLocked,
                        )
                    }
                }
            }
            if (able.isEmpty()) {
                Notice("None of the machines online has a work board. An agent now can start on any of them.")
            }

            // Brief input field with attach and dictate buttons.
            Row(verticalAlignment = Alignment.Top) {
                HerdrField(
                    words, { words = it }, modifier = Modifier.weight(1f).focusRequester(focus), minLines = 3,
                    placeholder = { Text("What should be done?") },
                    enabled = !fullyLocked,
                )
                LaunchedEffect(Unit) {
                    if (!focusRequested && text.isEmpty()) {
                        focusRequested = true
                        runCatching { focus.requestFocus() }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    // Screenshot attach button with visible label.
                    Row(
                        Modifier.clickable(
                            enabled = attach != null && !uploading && !fullyLocked,
                            onClick = { attach?.screenshot() },
                            role = Role.Button,
                        )
                        .semantics { contentDescription = "Attach screenshot" }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = Space.xs, vertical = Space.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(HerdrIcons.Camera, null, tint = if (attach != null && !uploading && !fullyLocked) c.text else c.faint, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(Space.xxs))
                        Text("Screenshot", style = MaterialTheme.typography.labelSmall, color = if (attach != null && !uploading && !fullyLocked) c.text else c.faint)
                    }
                    // Dictate button with visible label. State from Dictation.state.
                    Row(
                        Modifier.clickable(
                            enabled = !locked && dictState !is Dictation.State.Writing,
                            onClick = {
                                when (dictState) {
                                    is Dictation.State.Listening -> dictation.done()
                                    is Dictation.State.Writing -> { /* already done */ }
                                    else -> {
                                        askMic { allowed ->
                                            if (allowed) dictation.start { said ->
                                                words = if (words.isBlank()) said else "$words $said"
                                            }
                                            else context.toast("Microphone permission is needed to dictate.")
                                        }
                                    }
                                }
                            },
                            role = Role.Button,
                        )
                        .semantics { contentDescription = when (dictState) {
                            is Dictation.State.Listening -> "Stop dictating"
                            is Dictation.State.Writing -> "Writing…"
                            else -> "Dictate"
                        } }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = Space.xs, vertical = Space.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            when (dictState) {
                                is Dictation.State.Listening, is Dictation.State.Writing -> HerdrIcons.Square
                                else -> HerdrIcons.Mic
                            },
                            null, tint = if (!locked && dictState !is Dictation.State.Writing) c.text else c.faint, modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(Space.xxs))
                        Text(
                            when (dictState) {
                                is Dictation.State.Listening -> "Stop"
                                is Dictation.State.Writing -> "Writing…"
                                else -> "Dictate"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!locked && dictState !is Dictation.State.Writing) c.text else c.faint,
                        )
                    }
                }
            }
            // Attached screenshot thumbnails with remove controls.
            tray?.let { ComposerTray(it) }
            // Dictation error notice (dismissible).
            dictError?.let { err ->
                com.makefunstuff.herdr.ui.design.DictationNotice(err, dictation::dismiss)
            }
            // Upload in progress notice.
            if (uploading) {
                Notice("Uploading attachment…", icon = HerdrIcons.Clock)
            }

            // How: board task vs agent now.
            FieldLabel("How")
            SegmentedPills(
                listOf("Board task", "Agent now"),
                if (board) 0 else 1,
                { if (!fullyLocked) { board = it == 0; folder = null; kind = null } },
            )
            Text(
                when {
                    v2 -> ADD_THROUGH_COORDINATOR
                    shpBoard -> "simple-herdr-projects boards are managed from the board screen directly. Dispatch isn't supported here."
                    board -> "Select a machine with a work board to dispatch a board task."
                    else -> "Starts an agent in the folder now and gives it what you said. It asks before it acts, as it does at the desk."
                },
                style = MaterialTheme.typography.bodySmall, color = c.muted,
            )

            // Space picker (Shepherdr board mode) or folder + agent picker (agent mode).
            if (host != null && v2) {
                Text("Space", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                val l = spaces
                if (l == null) LoadingState("Reading ${host.machine.label}'s spaces")
                else FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    l.forEach { sp ->
                        HerdrChip(
                            selected = sp.id == space?.id,
                            onClick = { if (!fullyLocked) spaceId = sp.id },
                            label = { Text(sp.name, maxLines = 1) },
                            leadingIcon = { Icon(HerdrIcons.MessagesSquare, null, Modifier.size(16.dp)) },
                            enabled = !fullyLocked,
                        )
                    }
                }
            } else if (host != null && !board) {
                Text("Recent folders", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    places.forEach { p ->
                        HerdrChip(
                            selected = p == place,
                            onClick = { if (!fullyLocked) folder = p },
                            label = { Text(StartWork.folderName(p), maxLines = 1) },
                            leadingIcon = { Icon(HerdrIcons.FolderGit2, null, Modifier.size(16.dp)) },
                            enabled = !fullyLocked,
                        )
                    }
                    HerdrChip(
                        selected = false,
                        onClick = { if (!fullyLocked) browsing = true },
                        label = { Text("Browse…") },
                        leadingIcon = { Icon(HerdrIcons.FolderOpen, null, Modifier.size(16.dp)) },
                        enabled = !fullyLocked,
                    )
                }
                place?.takeIf { it.startsWith("/") || it.startsWith("~") }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                }
                // Single runner/agent picker: installed kinds + Auto. Preserves other installed runners.
                FieldLabel("Runner")
                val list = kinds
                if (list == null) LoadingState("Asking ${host.machine.label} which agents it has")
                else {
                    val options = listOf("Auto") + list
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        options.forEach { k ->
                            val isSelected = if (k == "Auto") effectiveKind == "Auto" || effectiveKind == null || effectiveKind !in list else effectiveKind == k
                            HerdrChip(
                                selected = isSelected,
                                onClick = { if (!fullyLocked) kind = if (k == "Auto") "Auto" else k },
                                label = { Text(k, maxLines = 1) },
                                enabled = !fullyLocked,
                            )
                        }
                    }
                }
            }

            // Start worktree immediately toggle (Shepherdr board mode only).
            if (v2) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clip(HerdrShapes.Tile).background(c.card)
                        .toggleable(
                            value = startNow,
                            enabled = !fullyLocked,
                            role = Role.Switch,
                            onValueChange = { startNow = it },
                        )
                        .padding(horizontal = Space.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Start worktree immediately", style = MaterialTheme.typography.bodyMedium,
                        color = if (fullyLocked) c.muted else c.text, modifier = Modifier.weight(1f),
                    )
                    HerdrSwitch(startNow, enabled = !fullyLocked)
                }
                Text(
                    "When on, the Assistant is asked to begin working on the task right away.",
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                    modifier = Modifier.padding(horizontal = Space.m),
                )
            } else if (shpBoard) {
                Notice(
                    "Immediate start isn't supported on simple-herdr-projects boards. Dispatch isn't available for these boards.",
                    icon = HerdrIcons.Info,
                )
            }
        }

        // Full-width vermilion CTA.
        Box(Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.m)) {
            val hasImages = tray?.images?.isNotEmpty() == true
            val ready = !fullyLocked && tray?.waiting != true && host != null && when {
                v2 -> space != null && words.isNotBlank()
                shpBoard -> false // ShpBoard dispatch is not supported
                else -> (words.isNotBlank() || hasImages) && place != null && agentKind != null
            }
            val target = if (board) space?.name ?: host?.machine?.label ?: "space" else place?.let { StartWork.folderName(it) } ?: "folder"
            PrimaryButton(
                when {
                    busy && board -> "Sending…"
                    busy -> "Starting…"
                    uploading -> "Uploading…"
                    dictating -> "Dictating…"
                    else -> "Dispatch to $target"
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = ready, onClick = ::go,
            )
        }
    }
}

/** The machine's folders, one level at a time from [start] (the home folder when null); the chosen one goes to [onPick]. */
@Composable
private fun FolderBrowser(session: HostSession, start: String?, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var at by rememberSaveable { mutableStateOf(start) }
    val listing by produceState<Result<Folder?>?>(null, at) {
        value = null
        value = runCatching { Folder.parse(session.awaitConnection(10_000).run(Folder.command(at), timeoutSeconds = 15).stdout) }
    }
    val f = listing?.getOrNull()
    BackHandler(onBack = onDismiss)
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(f?.path?.let(StartWork::folderName)?.let { "Folder: $it" } ?: "Choose a folder")
        val l = listing
        when {
            l == null -> LoadingState("Reading ${at ?: "the home folder"}")
            l.isFailure -> ErrorMessage(
                l.exceptionOrNull()?.message ?: "The machine didn't answer",
                Modifier.padding(horizontal = Space.xl),
            )
            f == null -> {
                ErrorMessage("Couldn't open ${at ?: "the home folder"}", Modifier.padding(horizontal = Space.xl))
                if (at != null) QuietButton(onClick = { at = null }, modifier = Modifier.padding(horizontal = Space.xl)) { Text("Open the home folder") }
            }
            else -> {
                Text(f.path, style = MaterialTheme.typography.bodySmall, color = Herdr.colors.muted, modifier = Modifier.padding(horizontal = Space.xl))
                QuietCard(Modifier.padding(horizontal = Space.xl)) {
                    f.parent?.let { up ->
                        ListRow("Up", subtitle = up, leading = { Icon(HerdrIcons.ArrowUp, null, tint = Herdr.colors.muted) }, onClick = { at = up })
                        if (f.folders.isNotEmpty()) RowDivider()
                    }
                    if (f.folders.isEmpty()) Text(
                        "No folders in here", style = MaterialTheme.typography.bodyMedium, color = Herdr.colors.muted,
                        modifier = Modifier.padding(Space.l),
                    )
                    f.folders.forEachIndexed { i, e ->
                        if (i > 0) RowDivider()
                        ListRow(
                            e.name,
                            subtitle = if (e.repo) "Git repository" else null,
                            leading = { Icon(if (e.repo) HerdrIcons.FolderGit2 else HerdrIcons.Folder, null, tint = if (e.repo) Herdr.colors.accent else Herdr.colors.muted) },
                            chevron = true,
                            onClick = { at = f.child(e.name) },
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = Space.l, end = Space.l, top = Space.l, bottom = Space.m),
            horizontalArrangement = Arrangement.spacedBy(Space.s, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuietButton(onClick = onDismiss) { Text("Cancel") }
            PrimaryButton("Use this folder", enabled = f != null) { f?.let { onPick(it.path) } }
        }
    }
}
