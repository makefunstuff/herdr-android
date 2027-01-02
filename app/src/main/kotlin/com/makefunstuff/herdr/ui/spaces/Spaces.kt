package com.makefunstuff.herdr.ui.spaces

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.makefunstuff.herdr.Routes
import com.makefunstuff.herdr.core.api.AgentInfo
import com.makefunstuff.herdr.core.api.AgentStatus
import com.makefunstuff.herdr.core.api.PaneInfo
import com.makefunstuff.herdr.core.api.WorkspaceInfo
import com.makefunstuff.herdr.core.board.TabMenus
import com.makefunstuff.herdr.core.board.WorkOverview
import com.makefunstuff.herdr.core.board.WorkSpace
import com.makefunstuff.herdr.core.board.WorkStatus
import com.makefunstuff.herdr.core.board.WorkTab
import com.makefunstuff.herdr.core.hc.HcMapping
import com.makefunstuff.herdr.core.hc.HcStart
import com.makefunstuff.herdr.core.host.HostState
import com.makefunstuff.herdr.core.push.Notify
import com.makefunstuff.herdr.ui.agents.AgentScreen
import com.makefunstuff.herdr.ui.board.rememberNeedsYou
import com.makefunstuff.herdr.ui.board.rememberWorkBoards
import com.makefunstuff.herdr.ui.common.EmptyState
import com.makefunstuff.herdr.ui.common.LocalContainer
import com.makefunstuff.herdr.ui.common.label
import com.makefunstuff.herdr.ui.common.color
import com.makefunstuff.herdr.ui.coordinator.CoordinatorScreen
import com.makefunstuff.herdr.ui.design.BarIcon
import com.makefunstuff.herdr.ui.design.ChipIcon
import com.makefunstuff.herdr.ui.design.CircuitBackdrop
import com.makefunstuff.herdr.ui.design.HerdrIcons
import com.makefunstuff.herdr.ui.design.HerdrMenu
import com.makefunstuff.herdr.ui.design.HerdrShapes
import com.makefunstuff.herdr.ui.design.DashedBorderBox
import com.makefunstuff.herdr.ui.health.RememberHealthPolling
import com.makefunstuff.herdr.ui.design.HerdrTopBar
import com.makefunstuff.herdr.ui.design.Led
import com.makefunstuff.herdr.ui.design.ListRow
import com.makefunstuff.herdr.ui.design.LocalBarDrawer
import com.makefunstuff.herdr.ui.design.LocalBarMore
import com.makefunstuff.herdr.ui.design.LocalInTab
import com.makefunstuff.herdr.ui.design.MenuRow
import com.makefunstuff.herdr.ui.design.MenuSection
import com.makefunstuff.herdr.ui.design.Toasts
import com.makefunstuff.herdr.ui.design.chipFor
import com.makefunstuff.herdr.ui.theme.CodeStyle
import com.makefunstuff.herdr.ui.theme.Herdr
import com.makefunstuff.herdr.ui.theme.Space
import com.makefunstuff.herdr.ui.theme.color
import com.makefunstuff.herdr.ui.theme.title

/*
 * The Live Fleet Pulse: a drawer of the fleet's health (each machine as a chip with its status
 * light and load) and a live agent bento grid (blocked heroes, working tiles, ready/questions
 * summaries, idle spaces, and a dispatch CTA). On wide screens it stays docked as the sidebar;
 * on a phone it opens from the top bar. The shown space's chat is the Chat tab, and its ⋯ holds
 * the space's tabs and the + menu's rows.
 */

/**
 * A space as the drawer shows it: every workspace of that name on its machine (classic herdr's and
 * herdr-core's, one row), its agents, and its Shepherdr space when it has one (its Assistant).
 */
data class SpaceSlot(
    val machineId: String,
    val name: String,
    val workspaces: List<WorkspaceInfo>,
    val agents: List<AgentInfo>,
    val panes: List<PaneInfo>,
    val board: WorkSpace?,
) {
    val key: String get() = Notify.key(machineId, name)

    /** The space's one status: what needs you first, then work, then a finish; none at rest. */
    val status: AgentStatus?
        get() = listOf(AgentStatus.Blocked, AgentStatus.Working, AgentStatus.Done).firstOrNull { s ->
            agents.any { it.agentStatus == s } || (s == AgentStatus.Blocked && board?.needsYou == true)
        }

    /** The agent the Chat tab opens when the space has no Assistant: the one that needs you, else at work, else the first. */
    val lead: AgentInfo?
        get() = agents.firstOrNull { it.agentStatus == AgentStatus.Blocked }
            ?: agents.firstOrNull { it.agentStatus == AgentStatus.Working } ?: agents.firstOrNull()

    companion object {
        /**
         * [host]'s spaces in its order, workspaces of one name (classic herdr's and herdr-core's) as one,
         * with its Shepherdr spaces ([work]) tied by their Assistant's label or their name; a Shepherdr
         * space with no terminals open here is a slot of its own.
         */
        fun of(host: HostState, work: WorkOverview?): List<SpaceSlot> {
            val view = host.view
            val byName = LinkedHashMap<String, MutableList<WorkspaceInfo>>()
            view?.workspaces.orEmpty().forEach { ws -> byName.getOrPut(ws.label.ifBlank { ws.workspaceId }.lowercase()) { mutableListOf() } += ws }
            val boardSpaces = work?.spaces.orEmpty()
            val used = HashSet<String>()
            val slots = byName.values.map { list ->
                val ids = list.map { it.workspaceId }.toSet()
                val agents = view?.agents.orEmpty().filter { it.workspaceId in ids }
                val name = list.first().label.ifBlank { list.first().workspaceId }
                val board = agents.firstNotNullOfOrNull { a -> a.shepherdrSpace?.let { id -> boardSpaces.firstOrNull { it.id == id } } }
                    ?: boardSpaces.firstOrNull { it.name.equals(name, ignoreCase = true) && it.id !in used }
                board?.let { used += it.id }
                // A space only its Assistant's terminal is in carries just its id there: Shepherdr's name for it.
                val shown = board?.takeIf { b -> name == b.id || name.endsWith("/" + b.id) }?.let { if (it.home) "Home" else it.name } ?: name
                SpaceSlot(host.machine.id, shown, list, agents, view?.panes.orEmpty().filter { it.workspaceId in ids }, board)
            }
            // A board space of its own (no terminal here) needs a chat to open: Shepherdr has its Assistant;
            // simple-herdr-projects has none, and its spaces are in the Tasks tab instead.
            val alone = boardSpaces.filter { host.onShepherdr && it.id !in used && !it.unreachable }.map {
                SpaceSlot(host.machine.id, if (it.home) "Home" else it.name, emptyList(), emptyList(), emptyList(), it)
            }
            return alone.filter { it.board?.home == true } + slots + alone.filter { it.board?.home != true }
        }
    }
}

/** The space the Chat tab shows, by [SpaceSlot.key]; kept through rotation and a restart of the activity. */
@Stable
class SpaceChoice(key: String? = null) {
    var key by mutableStateOf(key)

    companion object {
        val Saver = listSaver<SpaceChoice, String?>({ listOf(it.key) }, { SpaceChoice(it[0]) })
    }
}

val LocalSpaceChoice = compositionLocalOf { SpaceChoice() }

/** Every machine's spaces, in the machines' order. */
@Composable
fun rememberSpaces(): List<Pair<HostState, List<SpaceSlot>>> {
    val container = LocalContainer.current
    val hosts by container.hosts.hosts.collectAsStateWithLifecycle()
    val work = rememberWorkBoards()
    return remember(hosts, work) { hosts.map { h -> h to SpaceSlot.of(h, work[h.machine.id]) } }
}

/** The space shown: the one chosen, else the first with an Assistant on a machine that answers, else the first with an agent, else the first. */
fun shownSpace(spaces: List<Pair<HostState, List<SpaceSlot>>>, chosen: String?): SpaceSlot? {
    val all = spaces.filter { it.first.online }.flatMap { it.second }
    return all.firstOrNull { it.key == chosen }
        // A board space with a chat (Shepherdr's Assistant, or an agent): shp's have none.
        ?: all.firstOrNull { it.board != null && (it.board.chat.isNotEmpty() || it.agents.isNotEmpty()) }
        ?: all.firstOrNull { it.agents.isNotEmpty() } ?: all.firstOrNull()
}

/**
 * The Live Fleet Pulse drawer: a header ("Fleet Pulse", fleet summary, waiting pill),
 * a host health bar (filter chips with status and load), and a live agent bento grid
 * (blocked heroes, working tiles, summary tiles, idle row, dispatch CTA).
 * Long-press on any space opens its Notify sheet.
 */
@Composable
fun SpacesDrawer(
    nav: NavController,
    onPick: (SpaceSlot) -> Unit,
    onClose: () -> Unit,
    active: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val c = Herdr.colors
    val container = LocalContainer.current
    val panes = com.makefunstuff.herdr.LocalPanes.current
    val spaces = rememberSpaces()
    val workBoards = rememberWorkBoards()
    val choice = LocalSpaceChoice.current
    val shown = shownSpace(spaces, choice.key)
    val push by container.push.state.collectAsStateWithLifecycle()
    val health by container.health.latest.collectAsStateWithLifecycle()
    // Take a quick health look for every online enabled host while the drawer is active,
    // so the Host Health Bar chips show live load instead of "—".
    val onlineIds = remember(spaces) { spaces.filter { it.first.online && it.first.machine.enabled }.map { it.first.machine.id }.toSet() }
    RememberHealthPolling(active = active, machineIds = onlineIds)
    var held by remember { mutableStateOf<Pair<SpaceSlot, String>?>(null) }
    var selectedHostId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    fun go(route: String) { onClose(); nav.navigate(route) }
    // Clear host filter when the selected host disappears from the spaces list.
    LaunchedEffect(spaces, selectedHostId) {
        if (selectedHostId != null && spaces.none { it.first.machine.id == selectedHostId }) {
            selectedHostId = null
        }
    }
    // Reset scroll to top when the host filter changes.
    LaunchedEffect(selectedHostId) { listState.scrollToItem(0) }
    held?.let { (slot, machine) -> SpaceSheet(slot, machine, onDismiss = { held = null }) }

    // Only online, enabled hosts contribute spaces and counts.
    val onlineSpaces = spaces.filter { it.first.online && it.first.machine.enabled }
    val slotted = onlineSpaces.flatMap { (host, slots) -> slots.map { host to it } }
    val visible = slotted.filter { selectedHostId == null || it.first.machine.id == selectedHostId }

    // Fleet summary from the same data the Tasks tab uses.
    val activeAgents = slotted.sumOf { (_, slot) ->
        slot.agents.count { it.agentStatus == AgentStatus.Working }
    }
    val onlineHosts = onlineSpaces.size
    // Waiting: blocked agents, assistant questions, secret asks, and Need/Ready board tasks.
    val waiting = rememberNeedsYou().size

    // Bento grid data. Blocked and working are per-agent so each card opens its own agent chat.
    val blocked = visible.flatMap { (host, slot) ->
        slot.agents.filter { it.agentStatus == AgentStatus.Blocked }.map { Triple(host, slot, it) }
    }
    val working = visible.flatMap { (host, slot) ->
        slot.agents.filter { it.agentStatus == AgentStatus.Working }.map { Triple(host, slot, it) }
    }
    // Ready: (machineId, spaceId) pairs whose board has at least one task with status Ready (not Need).
    val readySpaces = workBoards.entries.flatMap { (machineId, board) ->
        board.tasks.filter { it.status == WorkStatus.Ready }.map { machineId to it.space }
    }.toSet()
    val ready = visible.filter { (host, slot) ->
        slot.board?.let { host.machine.id to it.id }?.let { it in readySpaces } == true
    }
    val questions = visible.filter { (_, slot) -> slot.board?.asks == true }
    val idle = visible.filter { (_, slot) -> slot.status == null }
    val offlineHosts = spaces.filter { !it.first.online || !it.first.machine.enabled }

    Column(modifier.fillMaxHeight().background(c.panel).statusBarsPadding().navigationBarsPadding()) {
        // Header: Fleet Pulse title, fleet summary, waiting pill, search.
        FleetPulseHeader(
            activeAgents = activeAgents,
            onlineHosts = onlineHosts,
            waitingCount = waiting,
            onWaiting = {
                onClose()
                panes.link(nav, Routes.TASKS)
            },
            onSearch = { go(Routes.search()) },
        )

        // Host health bar: filter chips with status, load, selection. Tap again to clear.
        HostHealthBar(
            spaces = spaces,
            health = health,
            selectedHostId = selectedHostId,
            onHost = { host ->
                selectedHostId = if (selectedHostId == host.machine.id) null else host.machine.id
            },
            onOpenMachine = { host -> go(Routes.machine(host.machine.id)) },
        )

        // Live agent bento grid (primary layout, no flat space list duplicating content).
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            contentPadding = PaddingValues(start = Space.l, end = Space.l, bottom = Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            // Permanent top anchor so LazyListState stays anchored at the top as cards load.
            item(key = "top") { Spacer(Modifier.height(0.dp)) }
            // Blocked hero cards first.
            blocked.forEach { (host, slot, agent) ->
                item(key = "blocked/${slot.key}/${agent.paneId}") {
                    BlockedHeroCard(
                        slot = slot, agent = agent, machineLabel = host.machine.label,
                        off = push.rules.notifyOf(slot.key) == Notify.Off,
                        onClick = { onClose(); panes.openAgent(nav, host.machine.id, agent, host.onShepherdr) },
                        onHold = { held = slot to host.machine.label },
                    )
                }
            }

            // Working agent tiles (2-column).
            if (working.isNotEmpty()) {
                item(key = "working-header") {
                    Text(
                        "Working", style = MaterialTheme.typography.titleSmall, color = c.muted,
                        modifier = Modifier.padding(top = Space.s, bottom = Space.xs).semantics { heading() },
                    )
                }
                item(key = "working-grid") {
                    WorkingAgentGrid(
                        working = working,
                        isOff = { slot -> push.rules.notifyOf(slot.key) == Notify.Off },
                        onPick = { (host, _, agent) -> onClose(); panes.openAgent(nav, host.machine.id, agent, host.onShepherdr) },
                        onHold = { (host, slot, _) -> held = slot to host.machine.label },
                    )
                }
            }

            // Ready & questions summary tiles.
            if (ready.isNotEmpty() || questions.isNotEmpty()) {
                item(key = "summary-grid") {
                    SummaryTiles(
                        ready = ready, questions = questions,
                        isOff = { slot -> push.rules.notifyOf(slot.key) == Notify.Off },
                        onPick = { (_, slot) -> onPick(slot); onClose() },
                        onHold = { (host, slot) -> held = slot to host.machine.label },
                    )
                }
            }

            // Remaining spaces: all visible spaces not already surfaced as ready/questions cards.
            // Blocked and working agents stay here too so their spaces remain pickable for Chat/Artifacts.
            val shownKeys = ready.take(1).map { it.second.key }.toSet() +
                questions.take(1).map { it.second.key }.toSet()
            val remaining = visible.filter { (_, slot) -> slot.key !in shownKeys }
            if (remaining.isNotEmpty()) {
                item(key = "remaining-header") {
                    Text(
                        "Spaces · ${remaining.size}", style = MaterialTheme.typography.titleSmall, color = c.muted,
                        modifier = Modifier.padding(top = Space.s, bottom = Space.xs).semantics { heading() },
                    )
                }
                items(remaining, key = { (_, slot) -> "remaining/${slot.key}" }) { (host, slot) ->
                    SpaceRow(
                        slot = slot,
                        machineLabel = host.machine.label,
                        on = slot.key == shown?.key,
                        off = push.rules.notifyOf(slot.key) == Notify.Off,
                        onHold = { held = slot to host.machine.label },
                        onClick = { onPick(slot); onClose() },
                    )
                }
            }

            // Empty state when host filter yields nothing.
            if (visible.isEmpty() && selectedHostId != null) {
                item(key = "empty") {
                    Text(
                        "No spaces on this host", style = MaterialTheme.typography.bodyMedium, color = c.muted,
                        modifier = Modifier.padding(Space.l),
                    )
                }
            }

            // Idle spaces & offline hosts row.
            if (idle.isNotEmpty() || offlineHosts.isNotEmpty()) {
                item(key = "idle-row") {
                    IdleSpacesRow(
                        idleCount = idle.size,
                        offlineCount = offlineHosts.size,
                        onClick = {
                            // Route to Machines & Limits in Settings, which shows SSH hosts.
                            go(Routes.SETTINGS)
                        },
                    )
                }
            }

            // Dispatch CTA.
            item(key = "dispatch-cta") {
                DispatchCta(onClick = { go(Routes.start()) })
            }
        }

        // Foot: Settings and Add machine.
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.xs, vertical = Space.xs),
        ) {
            FootButton(HerdrIcons.Settings, "Settings", Modifier.weight(1f)) { go(Routes.SETTINGS) }
            FootButton(HerdrIcons.Plus, "Add machine", Modifier.weight(1f)) { go(Routes.edit()) }
        }
    }
}

/** The Fleet Pulse header: title, fleet summary, vermilion waiting pill, search. */
@Composable
private fun FleetPulseHeader(
    activeAgents: Int,
    onlineHosts: Int,
    waitingCount: Int,
    onWaiting: () -> Unit,
    onSearch: () -> Unit,
) {
    val c = Herdr.colors
    Column(Modifier.fillMaxWidth().padding(start = Space.l, end = Space.xs, top = Space.m, bottom = Space.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Fleet Pulse", style = MaterialTheme.typography.headlineMedium, color = c.strong,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    "$activeAgents active agent${if (activeAgents == 1) "" else "s"} across $onlineHosts host${if (onlineHosts == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
            }
            if (waitingCount > 0) {
                Surface(
                    onClick = onWaiting,
                    shape = HerdrShapes.Pill,
                    color = c.primary,
                    contentColor = c.onPrimary,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = Space.m),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("$waitingCount waiting", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(Space.xxs))
                        Icon(HerdrIcons.ChevronRight, null, modifier = Modifier.size(14.dp))
                    }
                }
            }
            Spacer(Modifier.width(Space.xs))
            BarIcon(HerdrIcons.Search, "Search", onSearch)
        }
    }
}

/** The host health bar: filter chips with status, load, selection. Tap to filter, long-press to open machine. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HostHealthBar(
    spaces: List<Pair<HostState, List<SpaceSlot>>>,
    health: Map<String, com.makefunstuff.herdr.core.health.HealthSample>,
    selectedHostId: String?,
    onHost: (HostState) -> Unit,
    onOpenMachine: (HostState) -> Unit,
) {
    val c = Herdr.colors
    LazyRow(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Space.l, vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        items(spaces.size, key = { spaces[it].first.machine.id }) { i ->
            val (host, _) = spaces[i]
            val online = host.online && host.machine.enabled
            val selected = selectedHostId == host.machine.id
            val sample = health[host.machine.id]
            val load = sample?.let { (it.cpuBusy ?: it.loadPercent).coerceIn(0.0, 100.0) }
            val dotColor = host.status.color()
            val loadColor = when {
                !online -> c.muted
                load != null && load >= 80 -> c.red
                load != null && load >= 60 -> c.working
                else -> c.muted
            }
            Box(
                Modifier.clip(HerdrShapes.Tile)
                    .combinedClickable(
                        onClick = { onHost(host) },
                        onLongClick = { onOpenMachine(host) },
                        onClickLabel = "Filter by ${host.machine.label}",
                        onLongClickLabel = "Open ${host.machine.label}",
                    )
                    .background(if (selected) c.selected else c.card)
                    .border(1.dp, if (selected) c.accent else c.lineStrong, HerdrShapes.Tile)
                    .heightIn(min = 48.dp)
                    .semantics { this.selected = selected },
            ) {
                Column(Modifier.padding(horizontal = Space.s, vertical = Space.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Led(dotColor, size = 6.dp)
                        Spacer(Modifier.width(Space.xxs))
                        Text(
                            host.machine.label, style = MaterialTheme.typography.labelMedium,
                            color = if (online) c.text else c.muted, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        when {
                            !host.machine.enabled -> "Off"
                            host.status == com.makefunstuff.herdr.core.host.HostStatus.Stopped -> "Off"
                            online && load != null -> "${load.toInt()}%"
                            online -> "—"
                            else -> host.status.label()
                        },
                        style = MaterialTheme.typography.labelSmall, color = loadColor,
                    )
                }
            }
        }
    }
}

/** A single space row with long-press and TalkBack custom action for Notify. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SpaceRow(
    slot: SpaceSlot,
    machineLabel: String,
    on: Boolean,
    off: Boolean,
    onHold: () -> Unit,
    onClick: () -> Unit,
) {
    val c = Herdr.colors
    val status = slot.status
    Row(
        Modifier.fillMaxWidth().background(if (on) c.selected else androidx.compose.ui.graphics.Color.Transparent)
            .heightIn(min = 56.dp)
            .combinedClickable(onClickLabel = "Show its chat", onLongClickLabel = "Notify", onLongClick = onHold, onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected = on
                contentDescription = listOfNotNull(slot.name, machineLabel, status?.let { it.name.lowercase() }, "notify off".takeIf { off }).joinToString(", ")
            }
            .padding(horizontal = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                slot.name, style = MaterialTheme.typography.titleMedium,
                color = if (on) c.accent else if (off) c.muted else c.strong,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                machineLabel, style = MaterialTheme.typography.bodySmall,
                color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (off) {
            Icon(HerdrIcons.BellOff, contentDescription = "Notifications off", tint = c.muted, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(Space.s))
        }
        val program = slot.lead?.let { it.agent ?: it.displayName }
        if (program != null) ChipIcon(chipFor(program), size = 16.dp)
        Spacer(Modifier.width(Space.s))
        Led(status?.color() ?: c.line)
    }
}

/** The dispatch CTA with a dashed border. */
@Composable
private fun DispatchCta(onClick: () -> Unit) {
    val c = Herdr.colors
    DashedBorderBox(
        color = c.lineStrong,
        shapeRadius = com.makefunstuff.herdr.ui.theme.Radius.m,
        modifier = Modifier.fillMaxWidth().padding(top = Space.s)
            .clip(HerdrShapes.Tile)
            .background(c.card)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = Space.m),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(HerdrIcons.Plus, null, tint = c.text, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Space.s))
            Text("Dispatch new agent task", style = MaterialTheme.typography.labelLarge, color = c.text)
        }
    }
}

/** A full-width blocked hero card with long-press support. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun BlockedHeroCard(
    slot: SpaceSlot,
    agent: AgentInfo,
    machineLabel: String,
    off: Boolean = false,
    onClick: () -> Unit,
    onHold: () -> Unit,
) {
    val c = Herdr.colors
    val command = agent.subtitle ?: agent.cwd?.substringAfterLast('/') ?: "Needs your attention"
    Box(
        Modifier.clip(HerdrShapes.Card)
            .combinedClickable(onClick = onClick, onLongClick = onHold, onLongClickLabel = "Notify")
            .background(c.dangerFill)
            .border(1.dp, c.red.copy(alpha = 0.35f), HerdrShapes.Card),
    ) {
        Column(Modifier.padding(Space.m)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    slot.name, style = MaterialTheme.typography.titleMedium, color = c.strong,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(Space.s))
                Surface(shape = HerdrShapes.Pill, color = c.red.copy(alpha = 0.16f)) {
                    Text(
                        "BLOCKED", style = MaterialTheme.typography.labelSmall, color = c.red,
                        modifier = Modifier.padding(horizontal = Space.s, vertical = 2.dp),
                    )
                }
                if (off) {
                    Spacer(Modifier.width(Space.xs))
                    Icon(HerdrIcons.BellOff, contentDescription = "Notifications off", tint = c.muted, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.height(Space.xxs))
            Text(command, style = CodeStyle, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(Space.xxs))
            Text(
                listOfNotNull(agent.agent, machineLabel).joinToString(" · ") + " · Tap to answer",
                style = MaterialTheme.typography.bodySmall, color = c.muted,
            )
        }
    }
}

/** A 2-column grid of working agent tiles. */
@Composable
private fun WorkingAgentGrid(
    working: List<Triple<HostState, SpaceSlot, AgentInfo>>,
    isOff: (SpaceSlot) -> Boolean,
    onPick: (Triple<HostState, SpaceSlot, AgentInfo>) -> Unit,
    onHold: (Triple<HostState, SpaceSlot, AgentInfo>) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        working.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                row.forEach { triple ->
                    WorkingAgentTile(
                        slot = triple.second, agent = triple.third, machineLabel = triple.first.machine.label,
                        modifier = Modifier.weight(1f),
                        off = isOff(triple.second),
                        onClick = { onPick(triple) },
                        onHold = { onHold(triple) },
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** One working agent tile. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun WorkingAgentTile(
    slot: SpaceSlot,
    agent: AgentInfo,
    machineLabel: String,
    modifier: Modifier = Modifier,
    off: Boolean = false,
    onClick: () -> Unit,
    onHold: () -> Unit,
) {
    val c = Herdr.colors
    val statusColor = agent.agentStatus.color()
    val activity = agent.subtitle ?: agent.cwd?.substringAfterLast('/') ?: "Working…"
    Box(
        modifier
            .heightIn(min = 120.dp)
            .clip(HerdrShapes.Card)
            .combinedClickable(onClick = onClick, onLongClick = onHold, onLongClickLabel = "Notify")
            .background(c.card)
            .border(1.dp, c.line, HerdrShapes.Card),
        propagateMinConstraints = true,
    ) {
        Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Led(statusColor, size = 8.dp)
                Spacer(Modifier.weight(1f))
                Text(
                    agent.agentStatus.title().lowercase(), style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                )
                if (off) {
                    Spacer(Modifier.width(Space.xxs))
                    Icon(HerdrIcons.BellOff, contentDescription = "Notifications off", tint = c.muted, modifier = Modifier.size(12.dp))
                }
            }
            Column {
                Text(
                    slot.name, style = MaterialTheme.typography.titleMedium, color = c.strong,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    activity, style = CodeStyle, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                listOfNotNull(agent.agent, machineLabel).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = c.text,
            )
        }
    }
}

/** Ready PR & Questions summary tiles in a 2-column row. */
@Composable
private fun SummaryTiles(
    ready: List<Pair<HostState, SpaceSlot>>,
    questions: List<Pair<HostState, SpaceSlot>>,
    isOff: (SpaceSlot) -> Boolean,
    onPick: (Pair<HostState, SpaceSlot>) -> Unit,
    onHold: (Pair<HostState, SpaceSlot>) -> Unit,
) {
    val c = Herdr.colors
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        if (ready.isNotEmpty()) {
            SummaryTile(
                label = "${ready.size} READY", color = c.done,
                title = ready.first().second.name,
                detail = "PR ready · open chat",
                modifier = Modifier.weight(1f),
                off = isOff(ready.first().second),
                onClick = { onPick(ready.first()) },
                onHold = { onHold(ready.first()) },
            )
        }
        if (questions.isNotEmpty()) {
            SummaryTile(
                label = "${questions.size} QUESTION${if (questions.size == 1) "" else "S"}", color = c.working,
                title = questions.first().second.name,
                detail = "Waiting for your input",
                modifier = Modifier.weight(1f),
                off = isOff(questions.first().second),
                onClick = { onPick(questions.first()) },
                onHold = { onHold(questions.first()) },
            )
        }
        if (ready.isEmpty() || questions.isEmpty()) Spacer(Modifier.weight(1f))
    }
}

/** One summary tile. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SummaryTile(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    off: Boolean = false,
    onClick: () -> Unit,
    onHold: () -> Unit,
) {
    val c = Herdr.colors
    Box(
        modifier
            .heightIn(min = 100.dp)
            .clip(HerdrShapes.Card)
            .combinedClickable(onClick = onClick, onLongClick = onHold, onLongClickLabel = "Notify")
            .background(color.copy(alpha = if (c.dark) 0.08f else 0.06f))
            .border(1.dp, color.copy(alpha = 0.25f), HerdrShapes.Card),
        propagateMinConstraints = true,
    ) {
        Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = color)
                if (off) {
                    Spacer(Modifier.width(Space.xxs))
                    Icon(HerdrIcons.BellOff, contentDescription = "Notifications off", tint = c.muted, modifier = Modifier.size(12.dp))
                }
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = c.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A compact row for idle spaces and offline SSH hosts. */
@Composable
private fun IdleSpacesRow(idleCount: Int, offlineCount: Int, onClick: () -> Unit) {
    val c = Herdr.colors
    Surface(
        onClick = onClick,
        shape = HerdrShapes.Tile,
        color = c.card,
        border = BorderStroke(1.dp, c.line),
    ) {
        Row(
            Modifier.padding(horizontal = Space.m, vertical = Space.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Idle spaces & SSH hosts", style = MaterialTheme.typography.bodyMedium,
                    color = c.text, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
                Text(
                    buildList {
                        if (idleCount > 0) add("$idleCount idle")
                        if (offlineCount > 0) add("$offlineCount offline")
                    }.joinToString(" · "),
                    style = CodeStyle, color = c.muted,
                )
            }
            Icon(HerdrIcons.ChevronRight, null, tint = c.muted, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun FootButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val c = Herdr.colors
    Row(
        modifier.heightIn(min = 48.dp).clickable(onClick = onClick).padding(horizontal = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = c.muted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(Space.s))
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.text, maxLines = 1)
    }
}

/**
 * The Chat tab: the shown space's chat, as 3.1's phone shows it. A space with an Assistant shows
 * its Assistant's chat; another its agent's (the one that needs you first); one with no agent its
 * terminals to open. Its bar's leading button opens the drawer, and its ⋯ holds the space's tabs
 * and the + menu's rows.
 */
@Composable
fun ChatTab(nav: NavController) {
    val openDrawer = LocalBarDrawer.current
    val spaces = rememberSpaces()
    val choice = LocalSpaceChoice.current
    val slot = shownSpace(spaces, choice.key)
    val host = spaces.firstOrNull { it.first.machine.id == slot?.machineId }?.first
    var menu by remember { mutableStateOf(false) }
    val tabMenu = rememberTabMenu()
    val terminals = rememberNewTerminal(nav)
    val more: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        if (slot != null) BarIcon(HerdrIcons.Layers, "Tabs and new", { menu = true })
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalInTab provides (openDrawer != null), LocalBarMore provides more) {
        when {
            slot == null || host == null -> Column(Modifier.fillMaxSize()) {
                HerdrTopBar("Chat")
                Box(Modifier.weight(1f)) {
                    CircuitBackdrop(Modifier.fillMaxSize())
                    if (spaces.isEmpty()) EmptyState("No machines yet", "Add a machine that runs herdr: its spaces show in the drawer.", icon = HerdrIcons.Server)
                    else EmptyState("No space open", "Open the drawer to pick a space. Its Assistant, or its agent, shows here.", icon = HerdrIcons.MessagesSquare)
                }
            }
            slot.board != null && host.onShepherdr -> androidx.compose.runtime.key(slot.key) { CoordinatorScreen(nav, slot.machineId, slot.board.id) }
            slot.lead != null -> androidx.compose.runtime.key(slot.key) { AgentScreen(nav, slot.machineId, slot.lead!!.paneId) }
            else -> Column(Modifier.fillMaxSize()) {
                HerdrTopBar(slot.name, subtitle = host.machine.label)
                Box(Modifier.weight(1f)) {
                    CircuitBackdrop(Modifier.fillMaxSize())
                    if (slot.panes.isEmpty()) EmptyState("No agent here", "Nothing runs in ${slot.name} yet.", icon = HerdrIcons.Terminal)
                    else LazyColumn(Modifier.fillMaxSize().background(Herdr.colors.ground)) {
                        item { com.makefunstuff.herdr.ui.design.SectionHeading("Terminals", Modifier.padding(horizontal = Space.screen), top = Space.m) }
                        items(slot.panes, key = { it.paneId }) { p ->
                            ListRow(
                                p.displayName, subtitle = p.foregroundCwd ?: p.cwd,
                                leading = { ChipIcon(chipFor(p.agent ?: "shell"), size = 20.dp) },
                                chevron = true, onClick = { nav.navigate(Routes.terminal(slot.machineId, p.paneId)) },
                            )
                        }
                    }
                }
            }
        }
    }
    if (menu && slot != null && host != null) SpaceMenu(nav, slot, host, tabMenu, terminals) { menu = false }
    TabMenuDialogs(tabMenu)
}

/** The tab the Chat tab shows, as Shepherdr's tab bar knows it: a Shepherdr space's chat is its Assistant's tab. */
fun SpaceSlot.shownTab(host: HostState): WorkTab? = board?.takeIf { host.onShepherdr }?.tabs?.firstOrNull { it.assistant }

/** The terminal the Chat tab's chat reads: the shown space's Assistant's, else its agent's. */
fun SpaceSlot.shownTerminal(host: HostState): String? =
    board?.takeIf { host.onShepherdr }?.let { TabMenus.assistantTerminal(host.view, it.id) } ?: lead?.paneId

/**
 * The + menu's Terminal: a shell as a new tab of a space, then its terminal. Shepherdr opens it in the space's folder
 * (`tab-new`); on classic herdr it is a new tab of the space's workspace; on herdr-core (the desktop app) a new terminal
 * (`hc run`) in the space's folder, labelled into the space as a tab of its own.
 */
@Stable
class NewTerminal internal constructor(
    private val container: com.makefunstuff.herdr.AppContainer,
    private val scope: kotlinx.coroutines.CoroutineScope,
) {
    var opening by mutableStateOf(false)
        private set

    /** The terminal it opened, on its machine, for the screen to show: navigation moves on the UI's own thread. */
    internal var opened by mutableStateOf<Pair<String, String>?>(null)

    /** The space's workspace classic herdr has, where a new tab can open; null on herdr-core alone. */
    private fun SpaceSlot.classic(): WorkspaceInfo? = workspaces.firstOrNull { !it.workspaceId.startsWith(HcMapping.PREFIX) }

    /** The space's herdr-core space, where `hc run` can start a terminal; null where it has none. */
    private fun SpaceSlot.core(): WorkspaceInfo? = workspaces.firstOrNull { it.workspaceId.startsWith(HcMapping.PREFIX) }

    fun can(slot: SpaceSlot, host: HostState): Boolean = (slot.board != null && host.onShepherdr) || slot.classic() != null || slot.core() != null

    fun open(slot: SpaceSlot, host: HostState) {
        if (opening) return
        opening = true
        scope.launch {
            runCatching {
                val session = container.hosts.session(slot.machineId) ?: error("This machine isn't in the app any more")
                val board = slot.board?.takeIf { host.onShepherdr }
                if (board != null) {
                    val before = session.state.value.view
                    session.awaitWorkBoard().newTerminal(board.id)
                    session.refresh()
                    // It shows once the machine lists it; Shepherdr names its space as the board does.
                    withTimeoutOrNull(10_000) {
                        session.state.map { s -> TabMenus.newShell(before, s.view, slot.name) ?: TabMenus.newShell(before, s.view, board.name) }.filterNotNull().first()
                    }
                } else if (slot.classic() != null) {
                    val ws = slot.classic()!!
                    session.awaitApi(10_000).openShell(ws.workspaceId, "shell", slot.panes.firstOrNull()?.cwd).also { session.refresh() }
                } else {
                    // herdr-core alone: a shell in the space's folder, as a tab of its own; it shows once its core says so.
                    val ws = slot.core() ?: error("This space has nowhere to open a terminal")
                    val place = HcStart.place(ws.workspaceId, ws.label.ifBlank { slot.name }, "Terminal") ?: error("This space has nowhere to open a terminal")
                    val cwd = slot.panes.firstOrNull { it.workspaceId == ws.workspaceId }?.cwd
                    val pane = HcStart.shell(session.awaitHerdrCore(10_000, ws.workspaceId), place, cwd)
                    withTimeoutOrNull(10_000) { session.state.map { s -> s.view?.panes?.any { it.paneId == pane } }.first { it == true } }
                    pane
                }
            }.onSuccess { pane ->
                if (pane != null) opened = slot.machineId to pane else Toasts.show("A terminal opened in ${slot.name}")
            }.onFailure { Toasts.show(it.message ?: "The terminal didn't open") }
            opening = false
        }
    }
}

@Composable
fun rememberNewTerminal(nav: NavController): NewTerminal {
    val container = LocalContainer.current
    val scope = rememberCoroutineScope()
    val terminals = remember(container, scope) { NewTerminal(container, scope) }
    terminals.opened?.let { (machine, pane) ->
        LaunchedEffect(machine, pane) {
            terminals.opened = null
            nav.navigate(Routes.terminal(machine, pane))
        }
    }
    return terminals
}

/**
 * The shown space's ⋯ on a phone (3.1's header menu): the shown tab's menu and its terminal (Show), its tabs (each
 * agent's chat, each terminal), then a new Terminal, New task, the Assistant and Start an agent, and its machine.
 */
@Composable
private fun SpaceMenu(nav: NavController, slot: SpaceSlot, host: HostState, tabMenu: TabMenuState, terminals: NewTerminal, onDismiss: () -> Unit) {
    fun go(route: String) { onDismiss(); nav.navigate(route) }
    HerdrMenu(expanded = true, onDismissRequest = onDismiss, title = slot.name, subtitle = host.machine.label) {
        val board = slot.board
        slot.shownTab(host)?.let { tab -> if (board != null) TabMenuRows(tabMenu, slot.machineId, board, tab, onPicked = onDismiss) }
        slot.shownTerminal(host)?.let { pane ->
            MenuSection("Show")
            MenuRow("Terminal", HerdrIcons.SquareTerminal, { go(Routes.terminal(slot.machineId, pane)) })
        }
        if (slot.panes.isNotEmpty()) {
            MenuSection("Tabs")
            slot.panes.forEach { p ->
                val agent = slot.agents.firstOrNull { it.paneId == p.paneId }
                val name = agent?.let { a -> a.displayName + (a.agentStatus.takeIf { it == AgentStatus.Blocked }?.let { " · needs you" } ?: "") } ?: p.displayName
                MenuRow(name, if (agent != null) HerdrIcons.MessageSquare else HerdrIcons.Terminal, {
                    go(if (agent != null) Routes.agent(slot.machineId, p.paneId) else Routes.terminal(slot.machineId, p.paneId))
                })
                if (agent != null) MenuRow("Terminal · ${agent.displayName}", HerdrIcons.Terminal, { go(Routes.terminal(slot.machineId, p.paneId)) })
            }
        }
        MenuSection("New")
        if (terminals.can(slot, host)) {
            MenuRow("Terminal", HerdrIcons.SquareTerminal, { onDismiss(); terminals.open(slot, host) }, enabled = host.online && !terminals.opening)
        }
        if (host.onShepherdr) MenuRow("New task", HerdrIcons.SquarePen, { go(Routes.start(slot.machineId)) })
        if (host.onShepherdr && slot.board != null) MenuRow("Assistant", HerdrIcons.MessagesSquare, { go(Routes.coordinator(slot.machineId, slot.board.id)) })
        MenuRow("Start an agent", HerdrIcons.Bot, { go(Routes.start(slot.machineId)) }, enabled = host.online)
        MenuSection("Machine")
        MenuRow(host.machine.label, HerdrIcons.Server, { go(Routes.machine(slot.machineId)) })
        com.makefunstuff.herdr.ui.change.ChangeScreenRow(onDismiss)
    }
}

/**
 * The Artifacts tab: the shown space's artifacts, as 3.1's phone's third tab. Artifacts are
 * Shepherdr's: a space on a machine without it shows the machine's docs (herdr.doc) instead.
 */
@Composable
fun ArtifactsTab(nav: NavController) {
    val spaces = rememberSpaces()
    val slot = shownSpace(spaces, LocalSpaceChoice.current.key)
    val host = spaces.firstOrNull { it.first.machine.id == slot?.machineId }?.first
    if (slot != null && host != null && host.onShepherdr) {
        androidx.compose.runtime.key(slot.key) {
            com.makefunstuff.herdr.ui.artifacts.ArtifactsScreen(nav, slot.machineId, slot.board?.id, inTab = true)
        }
        return
    }
    // No Shepherdr to keep artifacts: the machine's docs are its write-ups (herdr.doc, the desktop's Docs panel).
    // Not before the board look answers, so a Shepherdr machine doesn't show its docs for a moment first.
    if (slot != null && host != null && (host.boardChecked || !host.online)) {
        androidx.compose.runtime.key(slot.machineId) { com.makefunstuff.herdr.ui.docs.DocsScreen(nav, slot.machineId, inTab = true) }
        return
    }
    Column(Modifier.fillMaxSize()) {
        HerdrTopBar("Artifacts")
        Box(Modifier.weight(1f)) {
            CircuitBackdrop(Modifier.fillMaxSize())
            EmptyState(
                "No artifacts here",
                if (slot == null) "Pick a space in the drawer: its artifacts show here."
                else "Looking for Shepherdr on ${host?.machine?.label ?: "this machine"}…",
                icon = HerdrIcons.LayoutDashboard,
            )
        }
    }
}
