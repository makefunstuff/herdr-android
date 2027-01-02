package com.makefunstuff.herdr.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.makefunstuff.herdr.BuildConfig
import com.makefunstuff.herdr.Routes
import com.makefunstuff.herdr.core.host.HostSession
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
                usageLatest = usageLatest,
                quiet = pushState.quiet,
                notificationsOn = pushState.on,
                onMachine = { nav.navigate(Routes.machine(it)) },
                onUsage = { nav.navigate(Routes.usage(it)) },
                onReconnect = { machineId -> container.hosts.session(machineId)?.retry() },
                onQuietHours = { nav.navigate(Routes.QUIET) },
                onToggleQuiet = { on ->
                    container.push.change { it.copy(quiet = it.quiet.copy(schedule = on)) }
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
            AddMachineButton(onClick = { nav.navigate(Routes.edit()) })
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
    usageLatest: Map<String, UsageStore.Entry>,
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
            onUsage = onUsage,
        )

        SshHostsCard(
            hosts = hosts,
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
    onUsage: (String) -> Unit,
) {
    val c = Herdr.colors
    val allLimits = usageLatest.values.flatMap { entry ->
        entry.report.providers.flatMap { p ->
            p.limits.map { limit -> Pair(p.short, limit) }
        }
    }.sortedByDescending { it.second.percent }.take(3)

    val tightestReset = allLimits.firstOrNull()?.second?.resets
    val firstMachineId = hosts.firstOrNull()?.machine?.id

    QuietCard(
        padded = true,
        onClick = firstMachineId?.let { { onUsage(it) } },
        onClickLabel = "Open usage and limits",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(HerdrIcons.Gauge, null, tint = c.muted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Space.s))
                Text("Plan usage", style = MaterialTheme.typography.titleMedium, color = c.strong, modifier = Modifier.weight(1f))
                if (tightestReset != null) {
                    val now = System.currentTimeMillis() / 1000
                    val remaining = tightestReset - now
                    if (remaining > 0) {
                        val hours = remaining / 3600
                        val mins = (remaining % 3600) / 60
                        Text(
                            "Resets in ${hours}h ${mins}m",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.muted,
                        )
                    }
                }
            }
            if (allLimits.isEmpty()) {
                Text(
                    "No limits read yet. Open a machine's usage to read them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
            } else {
                allLimits.forEach { (providerName, limit) ->
                    SegmentedLimitMeter(providerName, limit)
                }            }
        }
    }
}

/** A segmented horizontal progress meter for one limit. */
@Composable
private fun SegmentedLimitMeter(providerName: String, limit: UsageLimit) {
    val c = Herdr.colors
    val percent = limit.percent.coerceIn(0.0, 100.0)
    val color = when (UsageRules.level(limit.percent)) {
        100 -> c.red
        95, 80 -> c.notice
        else -> c.accent
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                providerName,
                style = MaterialTheme.typography.bodySmall,
                color = c.text,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${UsageRules.percent(limit.percent)}%",
                style = MaterialTheme.typography.labelMedium,
                color = color,
            )
        }
        Box(
            Modifier.fillMaxWidth().height(6.dp).clip(HerdrShapes.Pill).background(c.hover)
        ) {
            Box(
                Modifier.fillMaxWidth((percent / 100).toFloat().coerceAtLeast(0.01f))
                    .height(6.dp).clip(HerdrShapes.Pill).background(color)
            )
        }
    }
}

/** SSH Hosts grouped card: every machine with its live status and reconnect for offline. */
@Composable
private fun SshHostsCard(
    hosts: List<HostState>,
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
                        isLast = index == hosts.lastIndex,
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
    isLast: Boolean,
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
    val now = System.currentTimeMillis()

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
            )
            val detail = when {
                host.online -> host.machine.target
                answeredAt != null -> "Last answered ${answeredAgo(now - answeredAt!!)}"
                else -> host.status.label()
            }
            Text(
                detail,
                style = MaterialTheme.typography.labelMedium,
                color = c.muted,
                maxLines = 1,
            )
        }
        if (!host.online) {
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
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onToggle(!quiet.on) },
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
                }
                HerdrSwitch(quiet.on)
            }
            if (quiet.on) {
                Text(
                    "Only wake on approvals. Tap to adjust schedule.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                    modifier = Modifier.clickable(onClick = onOpenSettings),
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
