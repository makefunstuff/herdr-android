package com.makefunstuff.herdr.ui.agents

import androidx.compose.ui.graphics.Color

import com.makefunstuff.herdr.core.hc.HcMapping
import com.makefunstuff.herdr.core.chat.OptionRole

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.makefunstuff.herdr.core.api.AgentStatus
import com.makefunstuff.herdr.core.board.WorkCard
import com.makefunstuff.herdr.core.chat.Markdown
import com.makefunstuff.herdr.core.board.WorkStatus
import com.makefunstuff.herdr.core.board.WorkTask
import com.makefunstuff.herdr.core.shepherdr.V2Board
import com.makefunstuff.herdr.ui.board.prNumberOf
import com.makefunstuff.herdr.core.chat.BlockedPrompt
import com.makefunstuff.herdr.core.home.AgentRow
import com.makefunstuff.herdr.core.home.HomeAgent
import com.makefunstuff.herdr.core.home.Waiting
import com.makefunstuff.herdr.ui.board.BusyLine
import com.makefunstuff.herdr.ui.board.Progress
import com.makefunstuff.herdr.ui.board.color
import com.makefunstuff.herdr.ui.common.LocalContainer
import com.makefunstuff.herdr.ui.common.StatusDot
import com.makefunstuff.herdr.ui.design.AgentMark
import com.makefunstuff.herdr.ui.design.HerdrIcons
import com.makefunstuff.herdr.ui.design.HerdrShapes
import com.makefunstuff.herdr.ui.design.PrimaryButton
import com.makefunstuff.herdr.ui.design.QuietCard
import com.makefunstuff.herdr.ui.design.SecondaryButton
import com.makefunstuff.herdr.ui.design.StatusBadge
import com.makefunstuff.herdr.ui.theme.CodeStyle
import com.makefunstuff.herdr.ui.theme.statusWord
import com.makefunstuff.herdr.ui.theme.Herdr
import com.makefunstuff.herdr.ui.theme.Space
import com.makefunstuff.herdr.ui.theme.color

/** Bumped when a submission is rejected as stale, so every prompt cache re-reads the screen. */
object PromptInvalidation { var nonce: Int by androidx.compose.runtime.mutableIntStateOf(0) }

/** What a blocked agent asks, read off its screen: the question, and the menu when the app could read one. */
data class Asked(val question: String, val prompt: BlockedPrompt?, val screen: String = "")

/** What [agent] asks now, read once per state change; null until read (or when nothing could be). */
@Composable
fun rememberAsked(agent: HomeAgent): Asked? {
    val container = LocalContainer.current
    val cache = remember { mutableStateMapOf<String, Asked>() }
    val key = "${agent.key}/${agent.agent.stateChangeSeq}/${PromptInvalidation.nonce}"
    LaunchedEffect(key) {
        val session = container.hosts.session(agent.machineId) ?: return@LaunchedEffect
        runCatching {
            val text = session.awaitAgent(agent.agent.paneId, 5_000).read(agent.agent.paneId, lines = 40, visible = true)
            val prompt = BlockedPrompt.parse(text)
            // herdr-core's agents also say what they ask (OSC 7501's msg): the question when the screen shows none we know.
            val said = agent.agent.title?.takeIf { HcMapping.address(agent.agent.paneId) != null }
            cache[key] = Asked(prompt?.question ?: PromptGuess.question(text) ?: said ?: return@runCatching, prompt, text)
            val identityKey = "${agent.key}/${agent.agent.stateChangeSeq}"
            if (prompt != null) container.promptIdentities[identityKey] = prompt.identity()
            else container.promptIdentities.remove(identityKey)
        }
    }
    return cache[key]
}

/** A board task's short key, in the board's mono face. */
@Composable
fun KeyTag(name: String, modifier: Modifier = Modifier) {
    val c = Herdr.colors
    Text(
        name, style = CodeStyle.copy(fontSize = 12.sp, lineHeight = 16.sp), color = c.strong, maxLines = 1,
        modifier = modifier.clip(HerdrShapes.Badge).background(c.hover).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** The line under a card's or row's title: the task's key, then the rest joined by dots. */
@Composable
private fun MetaLine(key: String?, parts: List<String>, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = Space.xxs), verticalAlignment = Alignment.CenterVertically) {
        if (key != null) {
            KeyTag(key)
            Spacer(Modifier.width(Space.s))
        }
        Text(
            parts.filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = Herdr.colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Where an agent works, for a meta line: the agent, its workspace (its task's list when it works on one:
 * the workspace is named after the task, which the line already shows) with its tab for an agent on no task, so two
 * in one space read apart (an Assistant's own name says its space), and its machine when there are several.
 */
private fun where(a: HomeAgent, task: WorkTask?, showMachine: Boolean) =
    listOfNotNull(
        a.agent.displayName,
        task?.listName?.ifEmpty { null }
            ?: (if (task == null && a.agent.shepherdrSpace == null && a.agent.shepherdrTask == null) a.location.ifEmpty { null } else null)
            ?: a.workspace.ifEmpty { a.location },
        a.machineLabel.takeIf { showMachine },
    )

/**
 * A card of the Needs you list: hairline card, chosen on a wide window when it is open beside the
 * list. [actions]: its buttons and what its long-press sheet offers, as TalkBack's actions on it.
 */
@Composable
private fun WaitingCard(
    selected: Boolean,
    onOpen: () -> Unit,
    onMenu: (() -> Unit)?,
    label: String,
    actions: List<CustomAccessibilityAction>,
    content: @Composable () -> Unit,
) {
    val c = Herdr.colors
    QuietCard(
        Modifier.padding(horizontal = Space.screen, vertical = Space.xs).semantics {
            this.selected = selected
            if (actions.isNotEmpty()) customActions = actions
        },
        padded = true, onClick = onOpen, onLongClick = onMenu, onClickLabel = label,
        color = if (selected) c.selected else Color.Transparent, edge = if (selected) c.accent else c.lineStrong,
    ) { content() }
}

/** The title row of a card: its mark, the title over its meta line, a status badge. */
@Composable
private fun CardHead(mark: @Composable () -> Unit, title: String, key: String?, meta: List<String>, badge: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 1.dp)) { mark() }
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Herdr.colors.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
            MetaLine(key, meta)
        }
        Spacer(Modifier.width(Space.s))
        badge()
    }
}

/** A card's button: an icon and a word, the card's main answer filled. */
@Composable
private fun AnswerButton(text: String, icon: ImageVector?, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val body: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp))
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    // A little narrower than other buttons: Yes, No, Reply and Open fit one row on a phone.
    val padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    if (primary) PrimaryButton(onClick = onClick, enabled = enabled, contentPadding = padding, content = body)
    else SecondaryButton(onClick = onClick, enabled = enabled, contentPadding = padding, content = body)
}

/**
 * A blocked agent as a card that answers it: the question, and Yes and No (or the menu's two
 * choices), Reply and Open. A menu of more than that is answered in the chat. [busy] while an answer is sent.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionCard(
    q: Waiting.Question,
    showMachine: Boolean,
    selected: Boolean,
    busy: String?,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    onChoose: (BlockedPrompt, Int) -> Unit,
    onReply: (com.makefunstuff.herdr.core.chat.BlockedPrompt?, ReplyMode) -> Unit,
    /** The rest of its long-press sheet (terminal, why this state, mute, …), for TalkBack after its answers. */
    more: List<CustomAccessibilityAction> = emptyList(),
) {
    val c = Herdr.colors
    val a = q.agent.agent
    val asked = rememberAsked(q.agent)
    val prompt = asked?.prompt
    // What its buttons do, first: TalkBack offers the answers without finding each button.
    val answers = if (busy != null) emptyList() else when {
        prompt != null && prompt.yesNo -> buildList {
            prompt.directApproveIndex?.let { i ->
                add(CustomAccessibilityAction("Answer yes") { onChoose(prompt, i); true })
            }
            prompt.denyIndex?.let { i ->
                add(CustomAccessibilityAction("Answer no") { onChoose(prompt, i); true })
            }
        }
        prompt != null && prompt.options.size <= 2 -> prompt.options.indices.map { i ->
            CustomAccessibilityAction("Answer: ${prompt.shortLabel(i)}") { onChoose(prompt, i); true }
        }
        else -> emptyList()
    } + CustomAccessibilityAction("Reply…") { onReply(asked?.prompt, ReplyMode.Deny); true }
    WaitingCard(selected, onOpen, onMenu, "Open chat", answers + more) {
        CardHead(
            mark = { AgentMark(a.agent ?: a.displayName) },
            title = q.task?.title ?: a.subtitle ?: a.displayName,
            key = q.task?.name,
            meta = where(q.agent, q.task, showMachine),
            // Its section says it needs you; the card doesn't say it again.
            badge = {},
        )
        Column(Modifier.padding(start = 34.dp, top = Space.s), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Text(
                asked?.question ?: "Waiting for your answer",
                style = MaterialTheme.typography.bodyLarge, color = if (asked == null) c.muted else c.text,
                maxLines = 3, overflow = TextOverflow.Ellipsis,
            )
            // The command or file it asks about, as the chat's prompt card shows it.
            asked?.prompt?.details?.takeIf { it.isNotEmpty() }?.let { d ->
                Text(
                    d.take(2).joinToString("\n"), style = CodeStyle.copy(fontSize = 12.sp, lineHeight = 17.sp), color = c.muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (busy != null) {
            Box(Modifier.padding(start = 22.dp, top = Space.s)) { BusyLine(busy) }
            return@WaitingCard
        }
        FlowRow(
            Modifier.padding(start = 34.dp, top = Space.m),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            when {
                prompt != null && prompt.yesNo -> {
                    prompt.directApproveIndex?.let { i ->
                        AnswerButton("Yes", HerdrIcons.Check, primary = true, enabled = true) { onChoose(prompt, i) }
                    }
                    prompt.denyIndex?.let { i ->
                        AnswerButton("No", HerdrIcons.X, primary = false, enabled = true) { onChoose(prompt, i) }
                    }
                    if (prompt.directApproveIndex == null) AnswerButton("Open", null, primary = false, enabled = true) { onOpen() }
                }
                prompt != null && prompt.options.size <= 2 -> prompt.options.forEachIndexed { i, o ->
                    // A permanent allow carries the fingerprint, as it asks for one first.
                    val always = prompt.role(i) == OptionRole.Always
                    AnswerButton(
                        prompt.shortLabel(i).let { if (it.length <= 24) it else it.take(23).trimEnd() + "…" },
                        if (always) HerdrIcons.FingerprintPattern else null, primary = i == 0 && !always, enabled = true,
                    ) { onChoose(prompt, i) }
                }
            }
            AnswerButton("Reply", HerdrIcons.Reply, primary = false, enabled = true, onClick = { onReply?.invoke(asked?.prompt, if (asked?.prompt?.options?.indices?.any { asked.prompt.role(it) == OptionRole.TellInstead } == true) ReplyMode.Deny else ReplyMode.Custom) })
            // Always there at the end of the row, as on a task's card: a tap on the card's blank space isn't found.
            AnswerButton("Open", null, primary = false, enabled = true, onClick = onOpen)
        }
    }
}

/** A Shepherdr 3 space whose coordinator asks you something, as a card: Open goes to its chat, where the question is. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CoordinatorCard(w: Waiting.Coordinator, showMachine: Boolean, onOpen: () -> Unit) {
    val c = Herdr.colors
    WaitingCard(false, onOpen, null, "Open the Assistant chat", emptyList()) {
        CardHead(
            mark = { Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Icon(HerdrIcons.MessagesSquare, null, tint = c.text, modifier = Modifier.size(20.dp)) } },
            title = "${w.space.name}'s Assistant asks you",
            key = null,
            meta = listOfNotNull("Answer it in the Assistant chat", w.machineLabel.takeIf { showMachine }),
            badge = {},
        )
        FlowRow(Modifier.padding(start = 34.dp, top = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            AnswerButton("Open", null, primary = true, enabled = true, onClick = onOpen)
        }
    }
}

/**
 * An agent that asks for a secret by name, as 3.1's Needs you row says it ("Wants the secret GITHUB_TOKEN"): who
 * asks (its task, else its space's Assistant) and why. Give it opens the masked box ([SecretSheet]); Open its chat.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecretCard(w: Waiting.Secret, showMachine: Boolean, onGive: () -> Unit, onOpen: () -> Unit) {
    val c = Herdr.colors
    WaitingCard(false, onOpen, null, "Open chat", listOf(CustomAccessibilityAction("Give it") { onGive(); true })) {
        CardHead(
            mark = { Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Icon(HerdrIcons.KeyRound, null, tint = c.text, modifier = Modifier.size(20.dp)) } },
            title = w.task?.title ?: "${w.space?.name ?: "A space"}'s Assistant",
            key = w.task?.name,
            meta = listOfNotNull("Wants the secret ${w.ask.name}", w.machineLabel.takeIf { showMachine }),
            badge = {},
        )
        w.ask.why?.takeIf { it.isNotBlank() }?.let {
            Text(
                it, style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 34.dp, top = Space.s),
            )
        }
        FlowRow(Modifier.padding(start = 34.dp, top = Space.m), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            AnswerButton("Give it", HerdrIcons.KeyRound, primary = true, enabled = true, onClick = onGive)
            AnswerButton("Open", null, primary = false, enabled = true, onClick = onOpen)
        }
    }
}

/**
 * A Shepherdr 3 task waiting for you as a card, as its task screen has it: the question its agent asks
 * ([card], once read) with a button per answer, or Merge when it is ready; and Open, its chat. A
 * question that needs more than a tap (several picks, a note, words of your own) is answered there.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkWaitingCard(
    w: Waiting.Task,
    work: WorkTask,
    space: String,
    showMachine: Boolean,
    selected: Boolean,
    busy: String?,
    card: WorkCard?,
    onOpen: () -> Unit,
    onMerge: () -> Unit,
    onChoose: (WorkCard, Int) -> Unit,
) {
    val c = Herdr.colors
    val q = card?.question
    // A tap answers it only where the task screen would send that pick as it is.
    // A plan, or choices that explain themselves, are read on the task screen first.
    val taps = q != null && !q.multi && card.replyTo.isEmpty() && q.choices.size in 1..3 && q.kind != "Plan" && q.parts.isNullOrEmpty() && q.plan.isNullOrBlank() && q.steps.isNullOrEmpty()
    fun tap(i: Int) = if (q?.noteRequiredFor == i) onOpen() else onChoose(card!!, i)
    val actions = if (busy != null) emptyList() else when {
        work.status == WorkStatus.Ready -> listOf(CustomAccessibilityAction("Accept") { onMerge(); true })
        taps -> q!!.choices.mapIndexed { i, ch -> CustomAccessibilityAction("Answer: ${ch.label}") { tap(i); true } }
        else -> emptyList()
    }
    WaitingCard(selected, onOpen, null, "Open chat", actions) {
        CardHead(
            mark = {
                if (work.agent.isNotEmpty()) AgentMark(V2Board.agentKind(work.agent))
                else Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Icon(HerdrIcons.SquareKanban, null, tint = c.text, modifier = Modifier.size(20.dp)) }
            },
            title = work.title,
            key = work.name,
            meta = listOfNotNull(
                work.line.takeIf { it.isNotEmpty() && q == null },
                prNumberOf(work.pr)?.let { "PR #$it" },
                space.takeIf { it.isNotEmpty() },
                w.machineLabel.takeIf { showMachine },
            ),
            // Needs you or Ready: its section says which, and its button (Accept) too.
            badge = {},
        )
        if (q != null) Text(
            Markdown.plain(q.title.ifEmpty { q.asks ?: "Waiting for your answer" }),
            style = MaterialTheme.typography.bodyLarge, color = c.text, maxLines = 3, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 34.dp, top = Space.s),
        )
        if (busy != null) {
            Box(Modifier.padding(start = 22.dp, top = Space.s)) { BusyLine(busy) }
            return@WaitingCard
        }
        FlowRow(
            Modifier.padding(start = 34.dp, top = Space.m),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            when {
                work.status == WorkStatus.Ready -> AnswerButton("Accept", HerdrIcons.Check, primary = true, enabled = true, onClick = onMerge)
                taps -> q!!.choices.forEachIndexed { i, ch ->
                    AnswerButton(ch.label.let { if (it.length <= 24) it else it.take(23).trimEnd() + "…" }, null, primary = false, enabled = true) { tap(i) }
                }
            }
            // A question it can't answer here is answered in the chat: Open says so by being the main one.
            AnswerButton("Open", null, primary = work.status != WorkStatus.Ready && !taps && q != null, enabled = true, onClick = onOpen)
        }
    }
}

/**
 * An agent below Needs you as one line: its mark, what it works on over its key and where, and on the
 * right how far along it is (working), a dot for a finish not seen yet (done). A working one has a
 * thin bar under it: its task's progress when the board knows it, else one that only says it works.
 * Last, a crossed bell when its space's Notify is Off, and a pin.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AgentLine(
    row: AgentRow,
    showMachine: Boolean,
    selected: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    /** Its long-press sheet (triage, terminal, why this state, …) as TalkBack offers it. */
    actions: List<CustomAccessibilityAction> = emptyList(),
) {
    val c = Herdr.colors
    val a = row.agent.agent
    val t: WorkTask? = row.task
    val status = a.agentStatus
    val working = status == AgentStatus.Working
    val quiet = status == AgentStatus.Done && !row.new || status == AgentStatus.Idle || status == AgentStatus.Unknown
    val title = t?.title ?: a.subtitle ?: a.displayName
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .background(if (selected) c.hover else androidx.compose.ui.graphics.Color.Transparent)
            .combinedClickable(onClickLabel = "Open chat", onClick = onOpen, onLongClickLabel = "show more actions", onLongClick = onMenu)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = listOfNotNull(
                    title, t?.name, a.displayName, if (row.new) "finished, new" else a.statusWord(),
                    "pinned".takeIf { row.pinned }, "notify off".takeIf { row.muted },
                ).joinToString(", ")
                if (actions.isNotEmpty()) customActions = actions
            }
            .padding(horizontal = Space.screen + Space.xs, vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AgentMark(a.agent ?: a.displayName, size = 20.dp)
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (quiet) c.muted else c.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MetaLine(null, listOfNotNull(t?.name) + where(row.agent, t, showMachine))
            if (working) {
                val p = t?.progress
                Box(Modifier.padding(top = Space.xs)) {
                    if (p != null) Progress(p, status.color(), Modifier.fillMaxWidth().height(3.dp))
                    else LinearProgressIndicator(
                        Modifier.fillMaxWidth().height(3.dp).clip(HerdrShapes.Pill),
                        color = status.color(), trackColor = c.line, gapSize = 0.dp,
                    )
                }
            }
        }
        val trailing = when {
            working -> listOfNotNull(t?.progress?.let { "$it%" }, t?.eta?.let { "${it}m left" }).joinToString(" · ")
            else -> ""
        }
        if (trailing.isNotEmpty()) {
            Spacer(Modifier.width(Space.m))
            Text(trailing, style = MaterialTheme.typography.labelMedium, color = c.muted, maxLines = 1)
        }
        if (row.new) {
            Spacer(Modifier.width(Space.m))
            Text("new", style = MaterialTheme.typography.labelMedium, color = c.done)
            Spacer(Modifier.width(Space.xs))
            StatusDot(c.done)
        }
        if (row.muted) {
            Spacer(Modifier.width(Space.s))
            Icon(HerdrIcons.BellOff, null, tint = c.muted, modifier = Modifier.size(16.dp))
        }
        if (row.pinned) {
            Spacer(Modifier.width(Space.s))
            Icon(HerdrIcons.Pin, null, tint = c.muted, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * A thing waiting for you as one row, the way 3.1's Needs you list has it: who asks, what it is, the
 * question in a line under it, and only its one action beside it (Accept a ready task, give a secret);
 * anything else opens where it is answered. The full answer card is in the task's own chat, so a phone
 * shows a screenful of what waits instead of one card at a time. A yes/no or two-choice question keeps
 * its answers here, as its card had them, so the shortest answer stays one tap.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun WaitingRow(
    w: Waiting,
    showMachine: Boolean,
    busy: String?,
    space: String = "",
    onOpen: () -> Unit,
    onGive: () -> Unit,
    onMerge: () -> Unit,
    onChoose: ((BlockedPrompt, Int) -> Unit)? = null,
    /** Reply in words, with the question quoted, without opening its chat. Carries the prompt as displayed. */
    onReply: ((com.makefunstuff.herdr.core.chat.BlockedPrompt?, ReplyMode) -> Unit)? = null,
    /** Its long-press sheet (Open terminal, why this state, the rest), or null where it has none. */
    onMenu: (() -> Unit)? = null,
    /** What its long-press sheet offers besides the row's own actions, as TalkBack's actions. */
    more: List<CustomAccessibilityAction> = emptyList(),
) {
    val c = Herdr.colors
    val mark: @Composable () -> Unit = when (w) {
        is Waiting.Question -> ({ AgentMark(w.agent.agent.agent ?: w.agent.agent.displayName) })
        is Waiting.Task -> ({
            if (w.task.agent.isNotEmpty()) AgentMark(V2Board.agentKind(w.task.agent))
            else Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Icon(HerdrIcons.SquareKanban, null, tint = c.text, modifier = Modifier.size(20.dp)) }
        })
        is Waiting.Secret -> ({ Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Icon(HerdrIcons.KeyRound, null, tint = c.text, modifier = Modifier.size(20.dp)) } })
        is Waiting.Coordinator -> ({ Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Icon(HerdrIcons.MessagesSquare, null, tint = c.text, modifier = Modifier.size(20.dp)) } })
    }
    val title: String
    val key: String?
    val meta: List<String>
    val question: String?
    val asked = if (w is Waiting.Question) rememberAsked(w.agent) else null
    // The answers its card could send in one tap: a yes/no, or a menu of two. More than that is read in the chat.
    val prompt = asked?.prompt?.takeIf { onChoose != null && busy == null && isSimplePrompt(it) && !isPermission(it) && (it.yesNo || it.options.size in 1..2) && it.grantIndex() == null }
    fun answerTap(i: Int) {
        val p = prompt ?: return
        when (p.role(i)) {
            OptionRole.TellInstead -> if (onReply != null) onReply?.invoke(p, ReplyMode.Deny) else onChoose?.invoke(p, i)
            OptionRole.Custom -> if (onReply != null) onReply?.invoke(p, ReplyMode.Custom) else onOpen()
            OptionRole.Chat -> onOpen()
            else -> if (p.isAffirmativeOption(i) && isPermission(p) && p.directApproveIndex != i) onOpen() else onChoose?.invoke(p, i)
        }
    }
    val answers = if (prompt == null) emptyList() else prompt.options.indices.map { i ->
        CustomAccessibilityAction("Answer: ${prompt.shortLabel(i)}") { answerTap(i); true }
    }
    when (w) {
        is Waiting.Question -> {
            title = w.task?.title ?: w.agent.agent.subtitle ?: w.agent.agent.displayName
            key = w.task?.name
            meta = where(w.agent, w.task, showMachine)
            question = asked?.question ?: "Waiting for your answer"
        }
        is Waiting.Task -> {
            title = w.task.title
            key = w.task.name
            // What it says of itself belongs on one line, not twice: as the question while it asks, else as the meta.
            val need = w.task.status == WorkStatus.Need
            meta = listOfNotNull(
                w.task.line.takeIf { !need && it.isNotEmpty() }, prNumberOf(w.task.pr)?.let { "PR #$it" },
                space.takeIf { it.isNotEmpty() }, w.machineLabel.takeIf { showMachine },
            )
            question = w.task.line.takeIf { need && it.isNotEmpty() }
        }
        is Waiting.Secret -> {
            title = w.task?.title ?: "${w.space?.name ?: "A space"}'s Assistant"
            key = w.task?.name
            meta = listOfNotNull("Wants the secret ${w.ask.name}", w.machineLabel.takeIf { showMachine })
            question = w.ask.why?.takeIf { it.isNotBlank() }
        }
        is Waiting.Coordinator -> {
            title = "${w.space.name}'s Assistant asks you"
            key = null
            meta = listOfNotNull("Answer it in the chat", w.machineLabel.takeIf { showMachine })
            question = "Its question is waiting in the Assistant chat."
        }
    }
    val tap = if (onMenu != null) {
        Modifier.combinedClickable(onClickLabel = "Open", onClick = onOpen, onLongClickLabel = "show more actions", onLongClick = onMenu)
    } else Modifier.clickable(onClickLabel = "Open", onClick = onOpen)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp)
            .then(tap)
            .padding(start = Space.screen, end = Space.screen, top = Space.s, bottom = Space.s)
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(title, key, question).joinToString(", ")
                val all = answers + more
                if (all.isNotEmpty()) customActions = all
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        mark()
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
            MetaLine(key, meta)
            if (busy != null) Text(busy, style = MaterialTheme.typography.bodySmall, color = c.accent, maxLines = 1)
            else question?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Space.xxs))
            }
            if (prompt != null) FlowRow(
                Modifier.padding(top = Space.s),
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                when {
                    prompt.yesNo -> {
                        prompt.directApproveIndex?.let { i ->
                            AnswerButton("Yes", HerdrIcons.Check, primary = true, enabled = true) { answerTap(i) }
                        }
                        prompt.denyIndex?.let { i ->
                            AnswerButton("No", HerdrIcons.X, primary = false, enabled = true) { answerTap(i) }
                        }
                        if (prompt.directApproveIndex == null) AnswerButton("Open", null, primary = false, enabled = true) { onOpen() }
                    }
                    else -> prompt.options.forEachIndexed { i, _ ->
                        when (prompt.role(i)) {
                            OptionRole.TellInstead -> if (onReply != null) AnswerButton(prompt.shortLabel(i), HerdrIcons.Reply, primary = false, enabled = true, onClick = { onReply?.invoke(prompt, ReplyMode.Deny) })
                            OptionRole.Custom -> if (onReply != null) AnswerButton("Reply", HerdrIcons.Reply, primary = false, enabled = true, onClick = { onReply?.invoke(prompt, ReplyMode.Custom) })
                            OptionRole.Chat -> AnswerButton("Open", null, primary = false, enabled = true, onClick = onOpen)
                            else -> {
                                val always = prompt.role(i) == OptionRole.Always
                                AnswerButton(
                                    prompt.shortLabel(i).let { if (it.length <= 24) it else it.take(23).trimEnd() + "…" },
                                    if (always) HerdrIcons.FingerprintPattern else null, primary = i == 0 && !always, enabled = true,
                                ) { onChoose?.invoke(prompt, i) }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(Space.s))
        when {
            busy != null -> Unit
            w is Waiting.Task && w.task.status == WorkStatus.Ready -> AnswerButton("Accept", HerdrIcons.Check, primary = true, enabled = true, onClick = onMerge)
            w is Waiting.Secret -> AnswerButton("Give it", HerdrIcons.KeyRound, primary = true, enabled = true, onClick = onGive)
            w is Waiting.Question && onReply != null && replyEligible(asked?.prompt) -> {
                // As the dock: a tell-instead row is a No, a custom row a "type something" answer; with both
                // the button opens the chat, so a generic Reply never sends No in place of an answer.
                val p = asked?.prompt
                val hasDeny = p?.options?.indices?.any { p.role(it) == OptionRole.TellInstead } == true
                val hasCustom = p?.customIndex != null
                AnswerButton("Reply", HerdrIcons.Reply, primary = false, enabled = true, onClick = {
                    if (hasDeny != hasCustom) onReply?.invoke(p, if (hasDeny) ReplyMode.Deny else ReplyMode.Custom) else onOpen()
                })
            }
            w is Waiting.Task && w.task.status == WorkStatus.Need && w.agent != null -> Text("Answer", style = MaterialTheme.typography.labelMedium, color = c.accent)
            else -> Icon(HerdrIcons.ChevronRight, null, tint = c.muted, modifier = Modifier.size(18.dp))
        }
    }
    Box(Modifier.fillMaxWidth().padding(start = Space.screen + 34.dp).height(1.dp).background(c.line))
}
