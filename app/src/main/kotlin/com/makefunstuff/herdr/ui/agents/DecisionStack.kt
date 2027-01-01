package com.makefunstuff.herdr.ui.agents

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.makefunstuff.herdr.core.board.WorkStatus
import com.makefunstuff.herdr.core.chat.BlockedPrompt
import com.makefunstuff.herdr.core.chat.EditCalls
import com.makefunstuff.herdr.core.chat.OptionRole
import com.makefunstuff.herdr.core.home.Waiting
import com.makefunstuff.herdr.core.github.PrRef
import com.makefunstuff.herdr.core.shepherdr.V2PrAnswer
import com.makefunstuff.herdr.core.shepherdr.Accept
import com.makefunstuff.herdr.core.shepherdr.V2Evidence
import com.makefunstuff.herdr.ui.board.prNumberOf
import com.makefunstuff.herdr.ui.design.HerdrIcons
import com.makefunstuff.herdr.ui.design.HerdrShapes
import com.makefunstuff.herdr.ui.design.DangerButton
import com.makefunstuff.herdr.ui.design.PrimaryButton
import com.makefunstuff.herdr.ui.design.SecondaryButton
import com.makefunstuff.herdr.ui.theme.CodeStyle
import com.makefunstuff.herdr.ui.theme.Herdr
import com.makefunstuff.herdr.ui.theme.Mono
import com.makefunstuff.herdr.ui.theme.Radius
import com.makefunstuff.herdr.ui.theme.Space

@Composable
private fun deckHeadingStyle() = MaterialTheme.typography.headlineLarge.copy(
    fontSize = 26.sp, lineHeight = 28.6.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp,
)

@Composable
private fun deckTitleStyle() = MaterialTheme.typography.titleLarge.copy(
    fontSize = 21.sp, lineHeight = 25.2.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp,
)

/** A Decision Deck badge: compact mono, tracked, on a tint of its state colour. */
@Composable
private fun DeckBadge(text: String, color: Color) {
    val c = Herdr.colors
    Text(
        text, style = MaterialTheme.typography.labelSmall.copy(fontFamily = Mono),
        color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.clip(HerdrShapes.Badge).background(c.tint(color)).padding(horizontal = Space.s, vertical = 3.dp),
    )
}

/** The top-bar Fleet pill: `● Fleet · N online · M active ▾`, opening the spaces list. */
@Composable
fun FleetPill(online: Int, active: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Herdr.colors
    // A 48dp touch target around the compact pill.
    Box(
        modifier.heightIn(min = 48.dp).clip(HerdrShapes.Pill)
            .clickable(onClickLabel = "Open spaces and fleet", role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.fillMaxWidth().clip(HerdrShapes.Pill).background(c.card)
                .padding(start = Space.m, end = Space.s, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(c.done))
            Text("Fleet", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = c.strong)
            Text("· $online online · $active active", style = MaterialTheme.typography.labelMedium, color = c.muted, maxLines = 1)
            Icon(HerdrIcons.ChevronDown, null, tint = c.muted, modifier = Modifier.size(16.dp))
        }
    }
}

/** The List / Stack view toggle beside the fleet pill. */
@Composable
fun StackToggle(stack: Boolean, onPick: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = Herdr.colors
    Row(
        modifier.clip(HerdrShapes.Pill).background(c.card).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(true to "Stack", false to "List").forEach { (isStack, label) ->
            val on = stack == isStack
            Box(
                Modifier.clip(HerdrShapes.Pill).background(if (on) c.selected else Color.Transparent)
                    .clickable(onClickLabel = "Show $label view", onClick = { onPick(isStack) })
                    .semantics { this.selected = on; this.role = Role.Tab; contentDescription = "Show $label view" }
                    .heightIn(min = 48.dp).padding(horizontal = Space.m),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) c.strong else c.muted)
            }
        }
    }
}

/** The most segments the progress bar draws: past it, a segment stands for several decisions. */
internal const val MAX_QUEUE_SEGMENTS = 12

/**
 * How the bar shows decision [current] (from 0) of [total]: how many segments it draws and how many
 * of them are filled. Up to [max] there is one a decision; a longer queue shares [max] segments, so
 * they keep their width on a phone (91 decisions would be gaps alone), and the counter beside them
 * stays exact.
 */
internal fun queueSegments(current: Int, total: Int, max: Int = MAX_QUEUE_SEGMENTS): Pair<Int, Int> {
    if (total <= 0) return 0 to 0
    val at = (current + 1).coerceIn(1, total)
    if (total <= max) return total to at
    return max to ((at * max + total - 1) / total).coerceIn(1, max)
}

/** The segmented queue progress bar under the top bar: one segment per waiting item, `1 OF N`. */
@Composable
fun QueueProgress(current: Int, total: Int, modifier: Modifier = Modifier, heading: String? = null, emptyLabel: String = "0 LEFT") {
    val c = Herdr.colors
    val counter = if (total == 0) emptyLabel else "${(current + 1).coerceIn(1, total)} OF $total"
    val (segments, filled) = queueSegments(current, total)
    Column(modifier.fillMaxWidth().padding(start = Space.screen, end = Space.screen, top = Space.s)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            if (heading != null) {
                Text(heading, style = deckHeadingStyle(), color = c.strong, modifier = Modifier.weight(1f))
            } else Spacer(Modifier.weight(1f))
            Text(counter, style = MaterialTheme.typography.labelMedium.copy(fontFamily = Mono), color = c.muted)
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.xs), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(segments) { i ->
                Box(
                    Modifier.weight(1f).height(4.dp).clip(HerdrShapes.Pill)
                        .background(if (i < filled) c.accent else c.line),
                )
            }
        }
    }
}

/**
 * The tactile stacked deck: the current card over peeking edges of the cards behind it, with
 * prev / next chevrons. The card itself is [content]; the deck only frames it.
 */
@Composable
fun DecisionDeck(
    total: Int,
    current: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    maxContentHeightDp: Float = 520f,
    scrollKey: Any? = null,
    onContentPosition: (Float) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val c = Herdr.colors
    Column(modifier.fillMaxWidth().padding(start = Space.screen, end = Space.screen, top = Space.m)) {
        Box(Modifier.fillMaxWidth()) {
            if (total > current + 2) {
                Box(
                    Modifier.align(Alignment.BottomCenter).offset(y = 20.dp).fillMaxWidth().height(26.dp)
                        .padding(horizontal = 18.dp).clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp))
                        .background(c.hover).border(1.dp, c.line, RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)),
                )
            }
            if (total > current + 1) {
                Box(
                    Modifier.align(Alignment.BottomCenter).offset(y = 10.dp).fillMaxWidth().height(26.dp)
                        .padding(horizontal = 10.dp).clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                        .background(c.card).border(1.dp, c.line, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)),
                )
            }
            androidx.compose.runtime.key(scrollKey) {
                androidx.compose.foundation.layout.Column(
                    Modifier.fillMaxWidth().heightIn(max = maxContentHeightDp.dp)
                        .verticalScroll(androidx.compose.foundation.rememberScrollState())
                        .onGloballyPositioned { onContentPosition(it.positionInRoot().y) },
                ) { content() }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeckNav(HerdrIcons.ChevronLeft, "Previous decision", enabled = current > 0, onClick = onPrev)
            Text(
                "Previous / next decision",
                style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1,
                modifier = Modifier.weight(1f).padding(horizontal = Space.m),
            )
            DeckNav(HerdrIcons.ChevronRight, "Next decision", enabled = current < total - 1, onClick = onNext)
        }
    }
}

@Composable
private fun DeckNav(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = Herdr.colors
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(40.dp).clip(HerdrShapes.Pill).background(c.card).border(1.dp, c.lineStrong, HerdrShapes.Pill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (enabled) c.text else c.off, modifier = Modifier.size(20.dp))
        }
    }
}

/** The one-thumb decision dock: Deny, a voice / reply button, and the primary vermilion CTA. */
@Composable
fun DecisionDock(
    denyLabel: String,
    onDeny: (() -> Unit)?,
    onVoice: () -> Unit,
    voiceLabel: String = "Reply",
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    primaryEnabled: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth().padding(start = Space.screen, end = Space.screen, top = Space.m, bottom = Space.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        if (onDeny != null) DangerButton(denyLabel, onClick = { onDeny() }, modifier = Modifier.weight(1f))
        else SecondaryButton(denyLabel, enabled = false, onClick = {}, modifier = Modifier.weight(1f))
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Herdr.colors.card)
                .border(1.dp, Herdr.colors.lineStrong, CircleShape)
                .clickable(onClickLabel = voiceLabel, onClick = onVoice)
                .semantics { contentDescription = voiceLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(HerdrIcons.Mic, null, tint = Herdr.colors.text, modifier = Modifier.size(20.dp))
        }
        PrimaryButton(
            primaryLabel, enabled = primaryEnabled,
            onClick = onPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

/** A rounded card surface for a decision. */
@Composable
private fun DeckCardSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = Herdr.colors
    val shape = RoundedCornerShape(Radius.xxl)
    Column(
        modifier.fillMaxWidth().clip(shape).background(c.card)
            .border(1.dp, c.lineStrong, shape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) { content() }
}

/** The inset command / diff preview block inside a permission card. */
@Composable
private fun CommandBlock(lines: List<String>) {
    val c = Herdr.colors
    Column(
        Modifier.fillMaxWidth().clip(HerdrShapes.Field).background(c.input)
            .border(1.dp, c.line, HerdrShapes.Field).padding(Space.m),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        lines.forEach { line ->
            Text(
                line, style = CodeStyle.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = if (line.startsWith("+")) c.done else if (line.startsWith("-")) c.red else c.text,
            )
        }
    }
}

/** A one-tap option card inside a question card. */
@Composable
private fun OptionCard(label: String, detail: String?, primary: Boolean, onClick: () -> Unit) {
    val c = Herdr.colors
    Column(
        Modifier.fillMaxWidth().clip(HerdrShapes.Field)
            .background(if (primary) c.accentTint else c.hover)
            .border(1.dp, if (primary) c.accent else c.lineStrong, HerdrShapes.Field)
            .clickable(onClickLabel = "Answer: $label", onClick = onClick)
            .padding(Space.m),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = c.strong)
        if (!detail.isNullOrBlank()) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
    }
}

/** Footer links under a decision card, each a 48dp touch target. */
@Composable
private fun DeckFooter(vararg links: Pair<String, () -> Unit>) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        links.forEach { (label, onClick) ->
            Box(
                Modifier.heightIn(min = 48.dp).clip(HerdrShapes.Pill)
                    .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
                    .padding(horizontal = Space.s),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = Herdr.colors.accent)
            }
        }
    }
}

private val TOOL_HEADER = Regex("^(bash command|(edit|create|write|read|update) file|fetch|web ?search|network request|tool use|notebook edit|mcp tool)$", RegexOption.IGNORE_CASE)
private val TARGET_HEADER = Regex("^(folder access|accessing workspace)$", RegexOption.IGNORE_CASE)
private val CONTEXT_LINE = Regex("^(environment|working directory|cwd)\\s*:.*", RegexOption.IGNORE_CASE)

/** A tool-permission prompt: a `$ ` command line or a tool header naming the tool, as PromptCard reads it. */
fun isPermission(prompt: BlockedPrompt?): Boolean = prompt?.isPermissionRequest() == true

/** A scoped choice, or a permission row whose own scope description must be confirmed. */
fun shouldGuardAlways(prompt: BlockedPrompt, index: Int): Boolean = prompt.needsGuard(index)

/** The only choice that may be submitted directly as an ordinary one-time approval. */
fun isOneTimeApproval(prompt: BlockedPrompt, index: Int): Boolean =
    prompt.directApproveIndex == index && !prompt.isScopedOption(index)

/** A yes-looking row whose scope is not explicit enough for a direct press. */
fun isAmbiguousApproval(prompt: BlockedPrompt, index: Int): Boolean =
    isPermission(prompt) && prompt.role(index) == OptionRole.Yes && !isOneTimeApproval(prompt, index)

enum class PrLookupState { Loading, Ready, Failed, Absent, Conflict }

/** GitHub's and the board's answers about a task's pull request as one; [conflict] when they name different ones. */
internal data class PrLookup(val answer: V2PrAnswer?, val conflict: Boolean)

/**
 * One answer from the two lookups of a task's pull request: GitHub's own record of the linked one
 * ([github]) and what the task's board says now ([board]). Both are kept only while they name the
 * same pull request: the board moving on to another (#143 where the link still says #142) is a
 * conflict, and neither one's checks or counts are shown with the other's task.
 */
internal fun combinePrLookups(github: com.makefunstuff.herdr.core.shepherdr.V2PullRequest?, board: V2PrAnswer?): PrLookup {
    val boardPr = board?.pr
    val aRef = github?.let { PrRef.parse(it.url) }
    val bRef = boardPr?.let { PrRef.parse(it.url) }
    fun inconsistent(pr: com.makefunstuff.herdr.core.shepherdr.V2PullRequest, ref: PrRef?): Boolean =
        (pr.number > 0 && ref != null && pr.number != ref.number) ||
            // A github.com address that isn't a pull-request link doesn't match any number it names.
            (pr.url.isNotBlank() && ref == null && pr.url.contains("github.com", ignoreCase = true))
    if ((github != null && inconsistent(github, aRef)) || (boardPr != null && inconsistent(boardPr, bRef))) {
        return PrLookup(null, conflict = true)
    }
    if (github != null && boardPr != null) {
        val an = github.number.takeIf { it > 0 } ?: aRef?.number
        val bn = boardPr.number.takeIf { it > 0 } ?: bRef?.number
        val differ = (an != null && bn != null && an != bn) ||
            (aRef != null && bRef != null && !aRef.repo.equals(bRef.repo, ignoreCase = true)) ||
            (aRef != null && bRef == null && boardPr.url.isNotBlank()) ||
            (bRef != null && aRef == null && github.url.isNotBlank())
        if (differ) return PrLookup(null, conflict = true)
    }
    return PrLookup((github ?: boardPr)?.let { V2PrAnswer(pr = it) } ?: board, conflict = false)
}

internal data class DecisionPrIdentity(val number: String?, val link: String, val conflict: Boolean)

/** Whether a Ready card must resolve its PR identity before offering an inspection. */
internal fun needsPrLookup(overview: String, body: com.makefunstuff.herdr.core.shepherdr.V2EvidenceBody?): Boolean {
    val numberedOnly = PrRef.parse(overview) == null && prNumberOf(overview) != null && !overview.startsWith("http")
    return overview.isBlank() || numberedOnly || body?.diff == null || body?.checks?.text.isNullOrBlank()
}

/** Why a Ready task's pull request cannot be confirmed against the board before accepting it. */
internal enum class PrAcceptProblem { Unverified, Missing, Conflict }

/**
 * Whether the board's pull-request answer still supports accepting the task whose card displayed
 * [expectedPr]. Null when the board agrees (or the card showed no PR to verify). A failed lookup,
 * a board that says the task has no pull request, and a different PR all block the Accept.
 */
internal fun prAcceptProblem(expectedPr: String, fresh: V2PrAnswer?): PrAcceptProblem? {
    if (expectedPr.isBlank()) return null
    if (fresh == null || fresh.error != null) return PrAcceptProblem.Unverified
    val pr = fresh.pr ?: return if (fresh.why != null) PrAcceptProblem.Missing else PrAcceptProblem.Unverified
    // A lookup whose own number and link disagree is no answer to rely on, whatever the card had.
    val ref = PrRef.parse(pr.url)
    if (pr.number > 0 && ref != null && pr.number != ref.number) return PrAcceptProblem.Conflict
    // A card that had only a number (`#142`, `pr:142`): the board's PR number is what can be compared.
    val numberOnly = expectedPr.trim().removePrefix("#").removePrefix("pr:").takeIf { expectedPr.startsWith("pr:") || expectedPr.trim().startsWith("#") }
    if (numberOnly != null && numberOnly.matches(Regex("""^\d+$"""))) {
        val freshNumber = pr.number.takeIf { it > 0 }?.toString() ?: PrRef.parse(pr.url)?.number?.toString()
        return if (freshNumber == numberOnly) null else PrAcceptProblem.Conflict
    }
    return if (resolveDecisionPr(expectedPr, fresh).conflict) PrAcceptProblem.Conflict else null
}

/** One PR identity for the badge, statistics and inspection; conflicting lookup data is not a fallback. */
internal fun resolveDecisionPr(overview: String, answer: V2PrAnswer?): DecisionPrIdentity {
    val lookup = answer?.pr
    val overviewNumber = prNumberOf(overview)
    val overviewRef = PrRef.parse(overview)
    val lookupRef = PrRef.parse(lookup?.url.orEmpty())
    val lookupNumber = lookup?.number?.takeIf { it > 0 }?.toString() ?: lookupRef?.number?.toString()
    val inconsistentLookup = lookup != null && lookup.number > 0 && lookupRef != null && lookup.number != lookupRef.number
    val bareOverviewNumber = overview.trim().removePrefix("#").matches(Regex("""^\d+$"""))
    val conflict = when {
        inconsistentLookup -> true
        overview.isBlank() || lookup == null -> false
        overviewNumber == null || lookupNumber == null -> true
        overviewNumber != lookupNumber -> true
        overviewRef != null && lookupRef != null && !overviewRef.repo.equals(lookupRef.repo, ignoreCase = true) -> true
        overviewRef != null && lookupRef == null && lookup.url.isNotBlank() -> true
        overviewRef == null && lookupRef == null && overview.trimEnd('/') != lookup.url.trimEnd('/') -> true
        overviewRef == null && !bareOverviewNumber && overview.trimEnd('/') != lookup.url.trimEnd('/') -> true
        else -> false
    }
    val useLookup = lookup != null && !conflict
    return DecisionPrIdentity(
        number = if (useLookup) lookupNumber else overviewNumber,
        link = when {
            useLookup && lookup.url.isNotBlank() -> lookup.url
            useLookup && (overviewRef != null || overview.startsWith("http")) -> overview
            useLookup && lookupNumber != null -> "pr:$lookupNumber"
            else -> overview
        },
        conflict = conflict,
    )
}

/** Checks words for a Ready card: known evidence states are explicit; unknown evidence falls through to PR data. */
fun decisionChecksText(evidence: V2Evidence?, prAnswer: com.makefunstuff.herdr.core.shepherdr.V2PrAnswer?): String {
    val checks = evidence?.evidence?.checks
    checks?.text?.takeIf { it.isNotBlank() }?.let { return it }
    when (checks?.state?.lowercase()) {
        "failed" -> return "Failed"
        "running" -> return "Running"
        "passed" -> return "Passed"
        "none" -> return "No checks"
    }
    val pr = prAnswer?.pr ?: return "\u2014"
    return when {
        !pr.checksError.isNullOrBlank() -> "Unavailable"
        pr.checks.isEmpty() -> "No checks"
        else -> com.makefunstuff.herdr.core.shepherdr.Worktree.checksLine(pr.checks).ifEmpty { "No checks" }
    }
}

/**
 * One decision as a Decision Deck card. Wiring mirrors the Needs you rows in TasksScreen:
 * [onChoose] answers a blocked prompt, [onMerge] accepts a ready task, [onGive] opens a secret box.
 */
@Composable
fun DecisionCard(
    w: Waiting,
    showMachine: Boolean,
    busy: String?,
    onOpen: () -> Unit,
    onInspect: (String?) -> Unit,
    onMerge: () -> Unit,
    onGive: () -> Unit,
    onChoose: ((BlockedPrompt, Int) -> Unit)?,
    onReply: ((ReplyMode) -> Unit)?,
    alwaysAllow: Boolean,
    onAlwaysAllowChange: (Boolean) -> Unit,
    asked: Asked?,
    evidence: V2Evidence?,
    needCard: com.makefunstuff.herdr.core.board.WorkCard?,
    onNeedChoose: ((com.makefunstuff.herdr.core.board.WorkCard, Int) -> Unit)?,
    prAnswer: com.makefunstuff.herdr.core.shepherdr.V2PrAnswer? = null,
    prLookupState: PrLookupState = PrLookupState.Ready,
) {
    val c = Herdr.colors
    when (w) {
        is Waiting.Question -> {
            val prompt = asked?.prompt
            val permission = isPermission(prompt)
            val alwaysIndex = prompt?.grantIndex()
            val patchText = prompt?.requestText?.ifEmpty { asked?.screen?.ifEmpty { prompt?.details?.joinToString("\n").orEmpty() }.orEmpty() }.orEmpty()
            val patchDiffs = remember(patchText) { EditCalls.patch(patchText) ?: EditCalls.applied(patchText) }
            val requestedTarget = prompt?.target?.lineSequence()?.firstOrNull()?.trim()
            val patchDiff = remember(patchDiffs, requestedTarget) {
                patchDiffs?.let { diffs ->
                    if (requestedTarget.isNullOrBlank()) diffs.firstOrNull()
                    else diffs.firstOrNull { it.path.endsWith(requestedTarget) || it.oldPath?.endsWith(requestedTarget) == true }
                }
            }
            val rawCommand = prompt?.command.orEmpty()
            val commandText = if (prompt?.fullRequest == true) rawCommand else if (patchDiff != null) {
                rawCommand.lineSequence().takeWhile { !it.contains("*** Begin Patch") }
                    .filter { it.contains("apply_patch") || it.trim().startsWith("$ ") }.joinToString("\n")
                    .ifEmpty { rawCommand.lineSequence().firstOrNull().orEmpty() }
            } else rawCommand
            val targetText = prompt?.target.orEmpty()
            val patchBody = patchText.substringAfter("*** Begin Patch", "").substringBefore("*** End Patch")
            val patchLines = patchBody.lines().map { it.trim() }.toSet()
            val commandLineSet = rawCommand.lines().map { it.trim() }.toSet()
            val targetLineSet = (targetText.lines() + prompt?.targetFragments.orEmpty()).map { it.trim() }.toSet()
            val summaryQuestion = prompt?.question?.trim().orEmpty()
            val contextText = prompt?.details?.filter { CONTEXT_LINE.matches(it.trim()) }?.joinToString("; ").orEmpty()
            val actionSummary = if (patchDiff != null) {
                patchText.lineSequence().takeWhile { !it.contains("*** Begin Patch") }?.map { it.trim() }?.filter { s ->
                    s.isNotBlank() && s !in commandLineSet && s !in targetLineSet &&
                        !s.contains("apply_patch") && !TOOL_HEADER.matches(s) && !TARGET_HEADER.matches(s) &&
                        s != summaryQuestion &&
                        !s.matches(Regex("^[─━═▔▁╌┄┈╍┅┉\\-–—·.]{6,}$"))
                }?.joinToString(" ")?.trim().orEmpty()
            } else prompt?.requestText?.lines().orEmpty().filter { line ->
                val s = line.trim()
                s !in commandLineSet && s !in targetLineSet && s !in patchLines &&
                    !TOOL_HEADER.matches(s) && !TARGET_HEADER.matches(s) && !s.contains(Regex("""(?i)^(environment|working directory|cwd)\s*:""")) &&
                    s != summaryQuestion && !s.matches(Regex("""^\d+\.\s+.*""")) &&
                    !s.startsWith("❯") && !s.startsWith("→") &&
                    !s.matches(Regex("""^[─━═▔▁╌┄┈╍┅┉\-–—·.]{6,}$"""))
            }.joinToString(" ").trim()
            DeckCardSurface {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                    DeckBadge(
                        if (permission) (prompt?.details?.firstOrNull()?.takeIf { TOOL_HEADER.matches(it) }?.uppercase()?.let { "$it PERMISSION" } ?: if (prompt?.details?.any { it.startsWith("$ ") } == true) "BASH PERMISSION" else "TOOL PERMISSION")
                        else "QUESTION · ${w.task?.name ?: w.agent.agent.displayName}",
                        if (permission) c.working else c.accent,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        listOfNotNull(w.task?.listName?.takeIf { it.isNotBlank() } ?: w.agent.workspace.takeIf { it.isNotBlank() }, w.agent.machineLabel.takeIf { showMachine }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1,
                    )
                }
                Text(
                    w.task?.title ?: w.agent.agent.subtitle ?: w.agent.agent.displayName,
                    style = deckTitleStyle(), color = c.strong, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    asked?.question ?: "Waiting for your answer",
                    style = MaterialTheme.typography.bodyMedium, color = if (asked == null) c.muted else c.text,
                )
                contextText.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                actionSummary.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                }
                val commandLines = listOfNotNull(commandText.takeIf { it.isNotBlank() }, targetText.takeIf { it.isNotBlank() })
                    .flatMap { it.lines() }.filter { it.isNotBlank() }
                if (commandLines.isNotEmpty()) CommandBlock(commandLines)
                if (permission) {
                    when {
                        prompt?.fullRequest == true -> Text("Full request required in chat", style = MaterialTheme.typography.bodySmall, color = c.red)
                        prompt?.complete == false -> Text("Incomplete request — open chat", style = MaterialTheme.typography.bodySmall, color = c.red)
                        patchDiff != null -> EditDiff(patchDiff, "decision-${w.key}")
                        else -> Text("Diff preview unavailable", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                if (permission && alwaysIndex != null && prompt != null && isSimplePrompt(prompt) && !prompt.requiresExplicitReview(alwaysIndex)) {
                    // Staged only: the switch records the choice; the dock's primary button
                    // submits it through the guarded answer path, so a cancelled guard
                    // never leaves a permanent allow half-applied.
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                        Column(Modifier.weight(1f)) {
                            Text(prompt.options[alwaysIndex].label, style = MaterialTheme.typography.bodyMedium, color = c.strong)
                            prompt.options[alwaysIndex].description?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted)
                            }
                        }
                        Switch(
                            checked = alwaysAllow,
                            onCheckedChange = onAlwaysAllowChange,
                            modifier = Modifier.semantics { contentDescription = prompt.shortLabel(alwaysIndex) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary,
                                uncheckedThumbColor = c.muted, uncheckedTrackColor = c.hover,
                                uncheckedBorderColor = c.lineStrong,
                            ),
                        )
                    }
                }
                if (permission && prompt != null && isSimplePrompt(prompt)) {
                    prompt.options.indices.filter { prompt.requiresExplicitReview(it) }.forEach { i ->
                        val label = prompt.shortLabel(i)
                        val description = prompt.options[i].description?.takeIf { it.isNotBlank() }
                        Text(
                            // What the choice says of its reach; a bare one says nothing, which is the point.
                            if (description == null) "“$label” doesn't say it is for this one time" else "$label: $description",
                            style = MaterialTheme.typography.bodySmall, color = c.red,
                        )
                    }
                    if (prompt.options.indices.any { prompt.requiresExplicitReview(it) }) {
                        Text("Review the full permission scope in chat", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                val answerRows = if (prompt != null && isSimplePrompt(prompt)) prompt.options.indices.filter { prompt.role(it) != OptionRole.Custom && prompt.role(it) != OptionRole.Chat } else emptyList()
                if (!permission && prompt != null && answerRows.size in 1..6) {
                    val p = prompt
                    answerRows.forEach { i ->
                        OptionCard(
                            p.shortLabel(i),
                            p.options[i].description?.takeIf { it.isNotBlank() },
                            primary = i == p.selected || (p.yesNo && i == p.directApproveIndex),
                        ) {
                            when (p.role(i)) {
                                OptionRole.TellInstead -> if (onReply != null) onReply(ReplyMode.Deny) else onOpen()
                                OptionRole.Custom -> if (onReply != null) onReply(ReplyMode.Custom) else onOpen()
                                OptionRole.Chat -> onOpen()
                                else -> onChoose?.invoke(p, i)
                            }
                        }
                    }
                }
                DeckFooter("Open chat" to onOpen, *(if (prompt != null && (permission || prompt.hasTarget)) arrayOf("Inspect diff & steer" to { onInspect(null) }) else emptyArray()))
                if (busy != null) Text(busy, style = MaterialTheme.typography.bodySmall, color = c.accent)
            }
        }
        is Waiting.Task -> {
            val t = w.task!!
            val identity = resolveDecisionPr(t.pr, prAnswer)
            // The link and a lookup, or two lookups, name different pull requests: none of them is shown as this task's.
            val conflict = identity.conflict || prLookupState == PrLookupState.Conflict
            val pr = if (conflict) null else identity.number
            val statsAnswer = if (conflict) null else prAnswer
            val statsEvidence = if (conflict) evidence?.let { e ->
                e.copy(evidence = e.evidence?.copy(diff = null, checks = null))
            } else evidence
            val ev = statsEvidence?.evidence
            val diff = ev?.diff
            val summary = if (conflict) t.line else evidence?.let { com.makefunstuff.herdr.core.chat.Markdown.plain(Accept.words(it.evidence).first) }.orEmpty().takeIf { it.isNotBlank() } ?: t.line
            DeckCardSurface {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                    DeckBadge(
                        if (t.status == WorkStatus.Ready) (pr?.let { "READY \u00b7 PR #$it" } ?: "READY \u00b7 ${t.name}") else "NEEDS YOU \u00b7 ${t.name}",
                        if (t.status == WorkStatus.Ready) c.done else c.red,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        listOfNotNull(t.listName.takeIf { it.isNotBlank() }, w.machineLabel.takeIf { showMachine }).joinToString(" \u00b7 "),
                        style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1,
                    )
                }
                Text(t.title, style = deckTitleStyle(), color = c.strong)
                if (summary.isNotBlank()) {
                    Text(summary, style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (t.status == WorkStatus.Ready) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        StatTile(diff?.let { "+${it.added}" } ?: statsAnswer?.pr?.let { "+${it.add}" } ?: "\u2014", "Added", c.done, Modifier.weight(1f))
                        StatTile(diff?.let { "\u2212${it.removed}" } ?: statsAnswer?.pr?.let { "\u2212${it.del}" } ?: "\u2014", "Removed", c.red, Modifier.weight(1f))
                        StatTile(decisionChecksText(statsEvidence, statsAnswer), "Checks", c.muted, Modifier.weight(1f))
                    }
                    if (conflict) {
                        Text("Its pull request changed: the link and the board name different ones", style = MaterialTheme.typography.bodySmall, color = c.red)
                        DeckFooter("Open task to resolve PR identity" to onOpen)
                    } else when (prLookupState) {
                        PrLookupState.Conflict -> DeckFooter("Open task to resolve PR identity" to onOpen)
                        PrLookupState.Loading -> Text("Checking pull request…", style = MaterialTheme.typography.bodySmall, color = c.muted)
                        PrLookupState.Failed -> DeckFooter(
                            (if (identity.link.startsWith("http")) "Inspect diff" else "Local changes (PR unavailable)") to { onInspect(identity.link) },
                        )
                        PrLookupState.Absent -> DeckFooter(
                            (if (identity.link.startsWith("http")) "Inspect diff" else "Local changes (no PR)") to { onInspect(identity.link) },
                        )
                        PrLookupState.Ready -> DeckFooter("Inspect diff" to { onInspect(identity.link) })
                    }
                } else if (needCard != null && needCard.question.choices.size in 1..3 && !needCard.question.multi &&
                    needCard.replyTo.isEmpty() && needCard.question.kind != "Plan" && needCard.question.parts.isNullOrEmpty() &&
                    needCard.question.plan.isNullOrBlank() && needCard.question.steps.isNullOrEmpty() &&
                    (!needCard.question.press || !needCard.question.screen.isNullOrBlank())
                ) {
                    needCard.question.screen?.takeIf { it.isNotBlank() }?.takeIf { needCard.question.press }?.let { screen ->
                        Text(
                            screen, style = CodeStyle.copy(fontSize = 12.sp, lineHeight = 17.sp),
                            color = c.muted,
                        )
                    }
                    Text(
                        needCard.question.title.ifEmpty { needCard.question.asks ?: "Waiting for your answer" },
                        style = MaterialTheme.typography.bodyMedium, color = c.text,
                    )
                    needCard.question.choices.forEachIndexed { i, ch ->
                        OptionCard(ch.label, ch.description, primary = false) {
                            if (needCard.question.noteRequiredFor == i) onOpen() else onNeedChoose?.invoke(needCard, i)
                        }
                    }
                    DeckFooter("Open chat" to onOpen)
                } else {
                    DeckFooter("Open chat" to onOpen)
                }
                if (busy != null) Text(busy, style = MaterialTheme.typography.bodySmall, color = c.accent)
            }
        }
        is Waiting.Secret -> {
            DeckCardSurface {
                DeckBadge("SECRET · ${w.ask.name}", c.red)
                Text(
                    w.task?.title ?: "${w.space?.name ?: "A space"}'s Assistant",
                    style = deckTitleStyle(), color = c.strong, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                w.ask.why?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                DeckFooter("Open chat" to onOpen)
            }
        }
        is Waiting.Coordinator -> {
            DeckCardSurface {
                DeckBadge("ASSISTANT · ${w.space.name}", c.accent)
                Text(
                    "${w.space.name}'s Assistant asks you",
                    style = deckTitleStyle(), color = c.strong, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text("Its question is waiting in the Assistant chat.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                DeckFooter("Open chat" to onOpen)
            }
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, color: Color, modifier: Modifier = Modifier) {
    val c = Herdr.colors
    Column(
        modifier.clip(HerdrShapes.Field).background(c.hover).border(1.dp, c.line, HerdrShapes.Field)
            .padding(vertical = Space.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.muted)
    }
}

/** One-tap answers are only safe for simple single-choice prompts: not multi-select forms,
 * multi-step questions, or forms with a "type something" row. Those stay in the chat. */
fun isSimplePrompt(prompt: BlockedPrompt): Boolean =
    prompt.complete && !prompt.multiSelect && prompt.steps.isEmpty() && !prompt.fullRequest

/** Inline reply is only safe for simple prompts with a "tell it" or custom row; the rest go to chat. */
fun replyEligible(prompt: BlockedPrompt?): Boolean =
    prompt != null && isSimplePrompt(prompt) &&
        (prompt.options.indices.any { prompt.role(it) == OptionRole.TellInstead } || prompt.customIndex != null)

/**
 * The bottom-bar decision dock for the current deck card. For a question it answers through
 * [onChoose] (the guarded path in TasksScreen); a staged Always-allow choice submits the
 * Always option instead of the plain approval.
 */
@Composable
fun DecisionDockFor(
    w: Waiting,
    alwaysAllow: Boolean,
    asked: Asked?,
    onOpen: () -> Unit,
    onMerge: () -> Unit,
    onGive: () -> Unit,
    onChoose: ((BlockedPrompt, Int) -> Unit)?,
    onReply: ((ReplyMode) -> Unit)?,
    modifier: Modifier = Modifier,
    /** A Ready task whose pull-request link and board disagree: no Accept, only open the task. */
    prConflict: Boolean = false,
) {
    when (w) {
        is Waiting.Question -> {
            val p = asked?.prompt
            val simple = p != null && isSimplePrompt(p)
            val permission = isPermission(p)
            val actionable = if (simple) p?.directApproveIndex?.takeIf { isOneTimeApproval(p, it) } else null
            val alwaysIndex = if (simple) p?.let { prompt -> prompt.grantIndex()?.takeIf { !prompt.requiresExplicitReview(it) } } else null
            DecisionDock(
                denyLabel = if (simple && p?.denyIndex != null && (p.yesNo || permission)) p.shortLabel(p.denyIndex!!) else "Deny",
                // A "No, tell it..." choice collects words first; only a plain No submits at once.
                onDeny = if (simple && p != null && p.denyIndex != null && (p.yesNo || permission)) {
                    val d = p.denyIndex!!
                    if (p.role(d) == OptionRole.TellInstead) ({ if (onReply != null) onReply(ReplyMode.Deny) })
                    else ({ if (onChoose != null) onChoose(p, d) })
                } else null,
                onVoice = {
                    val hasDeny = p != null && p.options.indices.any { p.role(it) == OptionRole.TellInstead }
                    val hasCustom = p?.customIndex != null
                    if (simple && onReply != null && hasDeny != hasCustom) onReply(if (hasDeny) ReplyMode.Deny else ReplyMode.Custom) else onOpen()
                },
                voiceLabel = if (simple && onReply != null && p != null && (p.options.indices.any { p.role(it) == OptionRole.TellInstead } xor (p.customIndex != null))) "Reply" else "Open chat",
                primaryLabel = when {
                    p == null || !simple -> "Open chat"
                    alwaysAllow && alwaysIndex != null -> p.shortLabel(alwaysIndex).let { if (it.length <= 32) it else it.take(31).trimEnd() + "\u2026" }
                    actionable != null -> p.shortLabel(actionable)
                    else -> "Open chat"
                },
                onPrimary = when {
                    p == null || !simple -> onOpen
                    alwaysAllow && alwaysIndex != null -> { { if (onChoose != null) onChoose(p, alwaysIndex) } }
                    actionable != null -> { { if (onChoose != null) onChoose(p, actionable) } }
                    else -> onOpen
                },
                modifier = modifier,
            )
        }
        is Waiting.Task -> {
            val ready = w.task!!.status == WorkStatus.Ready
            val conflict = ready && prConflict
            DecisionDock(
                denyLabel = if (ready) "Not yet" else "Deny",
                onDeny = null, onVoice = onOpen, voiceLabel = "Open chat",
                primaryLabel = when {
                    conflict -> "Open task"
                    ready -> "Accept"
                    else -> "Open"
                },
                onPrimary = if (conflict) onOpen else if (ready) onMerge else onOpen,
                modifier = modifier,
            )
        }
        is Waiting.Secret -> DecisionDock("Deny", null, onOpen, voiceLabel = "Open chat", primaryLabel = "Give it", onPrimary = onGive, modifier = modifier)
        is Waiting.Coordinator -> DecisionDock("Deny", null, onOpen, voiceLabel = "Open chat", primaryLabel = "Open", onPrimary = onOpen, modifier = modifier)
    }
}

/** The calm queue-clear card: all agents unblocked, with shortcuts to the fleet and a new task. */
@Composable
fun QueueClearCard(active: Int, onFleet: () -> Unit, onNewTask: () -> Unit, modifier: Modifier = Modifier, newTaskLabel: String = "New task") {
    val c = Herdr.colors
    Column(
        modifier.fillMaxWidth().padding(start = Space.screen, end = Space.screen, top = Space.m)
            .clip(HerdrShapes.Card).background(c.card).border(1.dp, c.done, HerdrShapes.Card).padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(c.tint(c.done)), contentAlignment = Alignment.Center) {
                Icon(HerdrIcons.Check, null, tint = c.done, modifier = Modifier.size(20.dp))
            }
            Column {
                Text("Queue clear", style = deckTitleStyle(), color = c.strong)
                Text(
                    "All agents unblocked. $active task${if (active == 1) "" else "s"} running.",
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            SecondaryButton("Live fleet", onClick = onFleet, modifier = Modifier.weight(1f))
            PrimaryButton(newTaskLabel, onClick = onNewTask, modifier = Modifier.weight(1f))
        }
    }
}
