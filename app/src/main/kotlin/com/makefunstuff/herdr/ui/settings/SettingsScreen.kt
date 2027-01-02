package com.makefunstuff.herdr.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import kotlinx.coroutines.delay
import com.makefunstuff.herdr.BuildConfig
import com.makefunstuff.herdr.Routes
import com.makefunstuff.herdr.core.health.HealthClient
import com.makefunstuff.herdr.core.health.HealthSample
import com.makefunstuff.herdr.core.host.HostState
import com.makefunstuff.herdr.core.host.HostStatus
import com.makefunstuff.herdr.core.push.QuietHours
import com.makefunstuff.herdr.core.usage.UsageLimit
import com.makefunstuff.herdr.core.usage.UsageRules
import com.makefunstuff.herdr.data.IdentityStore
import com.makefunstuff.herdr.data.UsageStore
import com.makefunstuff.herdr.ui.common.LocalContainer
import com.makefunstuff.herdr.ui.common.StatusDot
import com.makefunstuff.herdr.ui.common.copyToClipboard
import com.makefunstuff.herdr.ui.common.label
import com.makefunstuff.herdr.ui.usage.limitColor
import com.makefunstuff.herdr.ui.design.ErrorMessage
import com.makefunstuff.herdr.ui.design.HerdrIcons
import com.makefunstuff.herdr.ui.design.HerdrShapes
import com.makefunstuff.herdr.ui.design.HerdrSwitch
import com.makefunstuff.herdr.ui.design.HerdrTopBar
import com.makefunstuff.herdr.ui.design.LoadingState
import com.makefunstuff.herdr.ui.design.MonoBlock
import com.makefunstuff.herdr.ui.design.QuietButton
import com.makefunstuff.herdr.ui.design.QuietCard
import com.makefunstuff.herdr.ui.design.SecondaryButton
import com.makefunstuff.herdr.ui.machines.answeredAgo
import com.makefunstuff.herdr.ui.theme.Herdr
import com.makefunstuff.herdr.ui.theme.Space

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(nav: NavHostController) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val keyState by container.identity.state.collectAsStateWithLifecycle()
    val hosts by container.hosts.hosts.collectAsStateWithLifecycle()
    val usageLatest by container.usage.latest.collectAsStateWithLifecycle()
    val pushState by container.push.state.collectAsStateWithLifecycle()
    val health by container.health.latest.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    // Take a quick health look for every online enabled host while Settings is shown,
    // so the SSH Hosts rows show live load.
    LaunchedEffect(hosts) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                hosts.filter { it.online && it.machine.enabled }.forEach { host ->
                    runCatching {
                        val session = container.hosts.session(host.machine.id) ?: return@forEach
                        val conn = session.awaitConnection()
                        container.health.add(host.machine.id, HealthClient { cmd, t -> conn.run(cmd, t) }.quick())
                    }
                }
                delay(30_000)
            }
        }
    }
    var dialog by remember { mutableStateOf<KeyDialog?>(null) }
    // The key is not the first thing to change on most visits: it rests at the foot, folded until asked for.
    var keyOpen by rememberSaveable { mutableStateOf(false) }

    val c = Herdr.colors
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = c.ground,
        topBar = { HerdrTopBar("Settings", onBack = { nav.popBackStack() }) },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen).padding(top = Space.xs, bottom = Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            // ---- Machines & Limits (Decision Deck Scope 3) ----
            MachinesLimitsSection(
                hosts = hosts,
                health = health,
                usageLatest = usageLatest,
                usageStore = container.usage,
                quiet = pushState.quiet,
                notificationsOn = pushState.on,
                onMachine = { nav.navigate(Routes.machine(it)) },
                onUsage = { nav.navigate(Routes.usage(it)) },
                onReconnect = { machineId -> container.hosts.session(machineId)?.retry() },
                onQuietHours = { nav.navigate(Routes.QUIET) },
                onToggleQuiet = { on ->
                    container.push.change { push ->
                        val q = push.quiet
                        push.copy(quiet = if (on) q.on() else q.off())
                    }
                },
                onAddMachine = { nav.navigate(Routes.edit()) },
            )

            QuietCard(padded = true) { GuardRow(onOpen = { nav.navigate(Routes.GUARD) }) }
            QuietCard(padded = true) { NotificationsCard(onQuietHours = { nav.navigate(Routes.QUIET) }, onRules = { nav.navigate(Routes.RULES) }) }
            QuietCard(padded = true) { BriefCard(onOpen = { nav.navigate(Routes.BRIEF) }, onSchedule = { nav.navigate(Routes.BRIEF_SETTINGS) }) }
            AutopilotCard(onOpen = { nav.navigate(Routes.autopilot(it)) })
            QuietCard(padded = true) { TextSizeCard() }
            QuietCard(padded = true) { VoiceCard() }
            QuietCard(padded = true) { QuickRepliesRow(onOpen = { nav.navigate(Routes.COMPOSER) }) }
            ChangeAppCard(onOpen = { nav.navigate(Routes.CHANGE_APP) })
            QuietCard(padded = true) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { keyOpen = !keyOpen },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("SSH key", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                        Text("The key this phone signs in with", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    Icon(if (keyOpen) HerdrIcons.ChevronUp else HerdrIcons.ChevronDown, if (keyOpen) "Hide" else "Show", tint = c.muted, modifier = Modifier.size(18.dp))
                }
                if (keyOpen) Column(verticalArrangement = Arrangement.spacedBy(Space.m), modifier = Modifier.padding(top = Space.m)) {
                    Text(
                        "The private half stays in the phone's secure hardware. Back it up to keep it when you reinstall the app or move to a new phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted,
                    )
                    when (val state = keyState) {
                        IdentityStore.State.Loading -> LoadingState("Reading the key")
                        is IdentityStore.State.Ready -> {
                            MonoBlock(state.publicKey)
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                                SecondaryButton(onClick = { context.copyToClipboard("public key", state.publicKey, "Public key copied") }) {
                                    Icon(HerdrIcons.Copy, null, Modifier.size(18.dp)); Text("Copy")
                                }
                                SecondaryButton(onClick = { dialog = KeyDialog.Export }) {
                                    Icon(HerdrIcons.Upload, null, Modifier.size(18.dp)); Text("Back up")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                                QuietButton(onClick = { dialog = KeyDialog.Import(replacing = true) }) { Text("Restore or import") }
                                QuietButton(onClick = { dialog = KeyDialog.New(replacing = true) }) { Text("New key") }
                            }
                        }
                        IdentityStore.State.Missing, is IdentityStore.State.Unreadable -> {
                            val unreadable = (state as? IdentityStore.State.Unreadable)?.reason
                            if (unreadable != null) ErrorMessage("The saved key can't be read ($unreadable). It is kept until you restore or replace it.")
                            else Text("No key yet.", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                                SecondaryButton("Restore or import") { dialog = KeyDialog.Import(replacing = unreadable != null) }
                                QuietButton(onClick = { dialog = KeyDialog.New(replacing = unreadable != null) }) { Text("New key") }
                            }
                        }
                    }
                }
            }
            QuietCard(padded = true) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("About", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text("Herdr for Android ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Talks to herdr over SSH using its socket API. Machines stay connected while the app is open.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted,
                    )
                }
            }
        }
    }

    when (val d = dialog) {
        null -> Unit
        KeyDialog.Export -> ExportKeyDialog(onDismiss = { dialog = null })
        is KeyDialog.Import -> ImportKeyDialog(replacing = d.replacing, onDismiss = { dialog = null })
        is KeyDialog.New -> NewKeyDialog(replacing = d.replacing, onDismiss = { dialog = null })
    }
}

/**
 * The Decision Deck "Machines & Limits" hub (Scope 3): a Plan Usage card with segmented meters,
 * an SSH Hosts grouped card with live status and reconnect, and a Quiet hours inline toggle.
 */
@Composable
private fun MachinesLimitsSection(
    hosts: List<HostState>,
    health: Map<String, HealthSample>,
    usageLatest: Map<String, UsageStore.Entry>,
    usageStore: UsageStore,
    quiet: QuietHours,
    notificationsOn: Boolean,
    onMachine: (String) -> Unit,
    onUsage: (String) -> Unit,
    onReconnect: (String) -> Unit,
    onQuietHours: () -> Unit,
    onToggleQuiet: (Boolean) -> Unit,
    onAddMachine: () -> Unit,
) {
    val c = Herdr.colors
    val onlineCount = hosts.count { it.online }
    val now = usageStore.nowSeconds()

    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Text(
            "Machines & Limits",
            style = MaterialTheme.typography.titleMedium,
            color = c.strong,
            modifier = Modifier.padding(horizontal = Space.xs).semantics { heading() },
        )

        PlanUsageCard(
            hosts = hosts,
            usageLatest = usageLatest,
            now = now,
            onUsage = onUsage,
        )

        SshHostsCard(
            hosts = hosts,
            health = health,
            onlineCount = onlineCount,
            onMachine = onMachine,
            onReconnect = onReconnect,
        )

        QuietHoursToggleCard(
            quiet = quiet,
            notificationsOn = notificationsOn,
            onToggle = onToggleQuiet,
            onOpenSettings = onQuietHours,
        )

        AddMachineButton(onClick = onAddMachine)
    }
}

/** Plan Usage card: the tightest limits across all machines, with segmented meters and reset countdown. */
@Composable
private fun PlanUsageCard(
    hosts: List<HostState>,
    usageLatest: Map<String, UsageStore.Entry>,
    now: Long,
    onUsage: (String) -> Unit,
) {
    val c = Herdr.colors
    val machineLabels = hosts.associate { it.machine.id to it.machine.label }
    val enabledIds = hosts.filter { it.machine.enabled }.map { it.machine.id }.toSet()
    // Collect all limits with their machine ID so we can open the correct machine's usage.
    // Only enabled machines, and skip providers that failed to read.
    data class LimitWithOwner(val machineId: String, val providerName: String, val limit: UsageLimit)
    val allLimits = usageLatest.entries
        .filter { (machineId, _) -> machineId in enabledIds }
        .flatMap { (machineId, entry) ->
            entry.report.providers
                .filter { p -> p.error.isEmpty() }
                .flatMap { p ->
                    p.limits.map { limit -> LimitWithOwner(machineId, p.short, limit.at(now)) }
                }
        }
        .sortedByDescending { it.limit.percent }
        .take(3)

    val tightestReset = allLimits.firstOrNull()?.limit?.resets

    QuietCard(padded = true) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(HerdrIcons.Gauge, null, tint = c.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Space.s))
                Text("Plan usage", style = MaterialTheme.typography.titleMedium, color = c.strong, modifier = Modifier.weight(1f))
                if (tightestReset != null && tightestReset > now) {
                    val remaining = tightestReset - now
                    val hours = remaining / 3600
                    val mins = (remaining % 3600) / 60
                    Text(
                        "Resets in ${hours}h ${mins}m",
                        style = MaterialTheme.typography.labelMedium,
                        color = c.muted,
                    )
                }
            }
            if (allLimits.isEmpty()) {
                Text(
                    "No limits read yet. Open a machine's usage to read them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
            } else {
                allLimits.forEach { (machineId, providerName, limit) ->
                    val machineLabel = machineLabels[machineId] ?: machineId
                    SegmentedLimitMeter(
                        label = "$providerName · ${limit.name} · $machineLabel",
                        percent = limit.percent,
                        onClick = { onUsage(machineId) },
                    )
                }
            }
        }
    }
}

/** A segmented horizontal progress meter: 10 segments, filled proportionally to percent. */
@Composable
private fun SegmentedLimitMeter(
    label: String,
    percent: Double,
    onClick: (() -> Unit)? = null,
) {
    val c = Herdr.colors
    val clamped = percent.coerceIn(0.0, 100.0)
    val color = limitColor(percent)
    val segments = 10
    val filledSegments = (clamped / 100.0 * segments).toInt().coerceAtLeast(if (clamped > 0) 1 else 0)

    Column(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = Space.xs),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = c.text,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                UsageRules.percent(percent),
                style = MaterialTheme.typography.labelMedium,
                color = if (UsageRules.level(percent) >= 80) color else c.muted,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(segments) { i ->
                Box(
                    Modifier.weight(1f).height(6.dp).clip(HerdrShapes.Pill)
                        .background(if (i < filledSegments) color else c.hover)
                )
            }
        }
    }
}

/** SSH Hosts grouped card: every machine with its live status and reconnect for offline. */
@Composable
private fun SshHostsCard(
    hosts: List<HostState>,
    health: Map<String, HealthSample>,
    onlineCount: Int,
    onMachine: (String) -> Unit,
    onReconnect: (String) -> Unit,
) {
    val c = Herdr.colors
    if (hosts.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "SSH Hosts (${hosts.size})",
                style = MaterialTheme.typography.labelMedium,
                color = c.muted,
                modifier = Modifier.weight(1f),
            )
            Text(
                "$onlineCount online",
                style = MaterialTheme.typography.labelMedium,
                color = if (onlineCount > 0) c.done else c.muted,
            )
        }

        QuietCard(padded = false) {
            Column {
                hosts.forEachIndexed { index, host ->
                    HostRow(
                        host = host,
                        sample = health[host.machine.id],
                        onClick = { onMachine(host.machine.id) },
                        onReconnect = { onReconnect(host.machine.id) },
                    )
                    if (index < hosts.lastIndex) {
                        Box(Modifier.padding(start = Space.card).fillMaxWidth().height(1.dp).background(c.line))
                    }
                }
            }
        }
    }
}

/** One host row in the SSH Hosts card. */
@Composable
private fun HostRow(
    host: HostState,
    sample: HealthSample?,
    onClick: () -> Unit,
    onReconnect: () -> Unit,
) {
    val c = Herdr.colors
    val container = LocalContainer.current
    val session = container.hosts.session(host.machine.id)
    val answeredAt by session?.answeredAt?.collectAsStateWithLifecycle() ?: remember { mutableStateOf<Long?>(null) }

    val statusColor = when (host.status) {
        HostStatus.Online -> c.done
        HostStatus.Connecting -> c.notice
        is HostStatus.Reconnecting -> c.notice
        is HostStatus.Attention -> c.red
        HostStatus.Stopped -> c.off
    }
    val now = container.clock()

    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick)
            .padding(horizontal = Space.card, vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(statusColor, Modifier.padding(end = Space.s))
        Column(Modifier.weight(1f)) {
            Text(
                host.machine.label,
                style = MaterialTheme.typography.bodyMedium,
                color = if (host.online) c.strong else c.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = when {
                host.online -> {
                    val load = sample?.let { (it.cpuBusy ?: it.loadPercent).coerceIn(0.0, 100.0) }
                    if (load != null) "Load ${load.toInt()}%" else host.machine.target
                }
                answeredAt != null -> "Last answered ${answeredAgo(now - answeredAt!!)}"
                else -> host.status.label()
            }
            Text(
                detail,
                style = MaterialTheme.typography.labelMedium,
                color = c.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!host.online && host.machine.enabled) {
            QuietButton(onClick = onReconnect, modifier = Modifier.heightIn(min = 36.dp)) {
                Text("Reconnect", style = MaterialTheme.typography.labelMedium)
            }
        } else {
            Icon(HerdrIcons.ChevronRight, null, tint = c.faint, modifier = Modifier.size(18.dp))
        }
    }
}

/** Quiet hours inline toggle card with link to detailed settings. */
@Composable
private fun QuietHoursToggleCard(
    quiet: QuietHours,
    notificationsOn: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = Herdr.colors
    QuietCard(padded = true) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(
                    value = quiet.on,
                    role = Role.Switch,
                    onValueChange = onToggle,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(HerdrIcons.Moon, null, tint = c.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Space.s))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Quiet hours · Blockers only",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.strong,
                    )
                    Text(
                        if (quiet.on) quiet.label else "Off",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    if (!notificationsOn) {
                        Text(
                            "Closed-app notifications are off.",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.notice,
                        )
                    }
                }
                HerdrSwitch(quiet.on)
            }
            // Always show a link to detailed settings, even when off.
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onOpenSettings),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Tap to adjust schedule and rules.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
            }
        }
    }
}

/** Dashed "+ Add machine over SSH" button. */
@Composable
private fun AddMachineButton(onClick: () -> Unit) {
    val c = Herdr.colors
    Surface(
        onClick = onClick,
        shape = HerdrShapes.Tile,
        color = c.card,
        border = BorderStroke(1.dp, c.lineStrong),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.m),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(HerdrIcons.Plus, null, tint = c.text, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Space.s))
            Text("Add machine over SSH", style = MaterialTheme.typography.labelLarge, color = c.text)
        }
    }
}

private sealed interface KeyDialog {
    data object Export : KeyDialog
    data class Import(val replacing: Boolean) : KeyDialog
    data class New(val replacing: Boolean) : KeyDialog
}
