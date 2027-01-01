package com.makefunstuff.herdr.core.chat

/**
 * What a blocked agent is asking, read off its screen: the question, the lines that explain it
 * (the command it wants to run, the folder it wants to trust), and the choices, if it offers any.
 *
 * Claude Code's questions (its AskUserQuestion form) come with more: [steps] for a form of several
 * questions (`←  ☒ Route  ☐ Author  ✔ Submit  →`), boxes to tick for a [multiSelect], a "Type
 * something." row for your own words and "Chat about this".
 */
private val GRANT_SCOPE = Regex(
    """always (allow|approve|accept|trust|proceed|continue)|(?:don['’]?t|do not) ask (me )?again|\bpermanent(ly)?\b|future sessions|all future|future (?:[a-z]+ )*commands|all (?:[a-z]+ )*commands|every (?:[a-z]+ )*commands|blanket|for (this|the) (session|project|repository|workspace)|during this session|this project|project trust|\bremember\b|trust (and continue|this (folder|directory))|folder trust|directory trust""",
    RegexOption.IGNORE_CASE,
)

/** Approval wording that is a grant wherever it appears; other scope words need permission context. */
private val STRONG_GRANT = Regex(
    """always (allow|approve|accept|trust)|(?:don['’]?t|do not) ask (me )?again|trust (and continue|this (folder|directory))|folder trust|directory trust|project trust""",
    RegexOption.IGNORE_CASE,
)
private val AFFIRMATIVE_PREFIX = Regex("""^(yes|allow|approve|trust|ok)\b.*""", RegexOption.IGNORE_CASE)
private val APPROVAL_LEADING = Regex("""^(yes|allow|approve|trust|continue|ok)\b.*""", RegexOption.IGNORE_CASE)
private val IMPERATIVE_APPROVAL = Regex("""^(confirm|grant|run|execute|apply|enable)\b.*""", RegexOption.IGNORE_CASE)
/** Options that are not approvals even on a permission prompt: exits, refusals and info rows. */
private val NON_APPROVAL_LEADING = Regex(
    """^(back|exit|quit|cancel|close|deny|reject|decline|no|don'?t|do not|never|refuse|block|disallow|forbid|always\s+(?:deny|reject|decline|block|refuse|disallow|forbid)|chat|view|show|diff|history|details|preview|skip|not now|keep|edit|modify|explain|help|settings|open|copy|why)\b""",
    RegexOption.IGNORE_CASE,
)
/** Ways a menu says no, including the ones that mention a scope ("Never allow", "Always deny", "Block for this session"). */
private val REFUSAL_LEADING = Regex(
    """^(no|deny|reject|decline|cancel|don'?t|do not|never|refuse|block|disallow|forbid)\b""",
    RegexOption.IGNORE_CASE,
)
private val ALWAYS_REFUSAL = Regex(
    """^always\s+(?:deny|reject|decline|block|refuse|disallow|forbid)\b""",
    RegexOption.IGNORE_CASE,
)
private val TOOL_HEADER_LINE = Regex("""^(bash command|(edit|create|write|read|update) file|fetch|web ?search|network request|tool use|notebook edit|mcp tool)$""", RegexOption.IGNORE_CASE)
private val GENERIC_QUESTION = Regex("""^(do you want to proceed\?|the agent needs your answer|proceed\?)$""", RegexOption.IGNORE_CASE)
/**
 * The request wordings known to ask for one use only. A bare Yes under any other permission
 * question is not assumed to be one-time: its scope is reviewed in the terminal.
 */
private val SINGLE_USE_QUESTION = Regex(
    """^(?:do you want to proceed|proceed|would you like to run the following command|do you want to (?:make this edit to|create|edit|write|overwrite|update|read|delete) [^\s?]+|allow (?:it|this|this command|this edit|this action|this once))\??$""",
    RegexOption.IGNORE_CASE,
)
private val STRUCTURED_COMMAND = Regex("run the following command", RegexOption.IGNORE_CASE)
/** "Allow the extension to run git push?": the command is the whole tail. */
private val SELF_CONTAINED_RUN = Regex("""^allow (?:the extension|[\w.-]+) to run (.+?)\?$""", RegexOption.IGNORE_CASE)
/** Words that make a tail more than a command: "git push from now on", "npm test every time". */
private val SCOPE_WORDS = setOf(
    "from", "now", "on", "in", "the", "for", "all", "any", "every", "each", "until", "till", "always", "forever", "whenever",
    "henceforth", "hereafter", "onward", "onwards", "forward", "future", "again", "anytime", "time", "times", "session",
    "project", "repository", "workspace", "default", "going", "without", "asking", "and", "or", "to", "at", "by", "with",
    "this", "that", "these", "those", "here", "there", "everywhere", "anywhere", "anything", "everything", "whatever",
    "unlimited", "unrestricted", "remember", "later", "ever", "evermore", "perpetual", "permanent",
)
private val PROMPT_CONTEXT_LINE = Regex("^(environment|working directory|cwd)\\s*:.*", RegexOption.IGNORE_CASE)
private val PROMPT_WORKING_DIRECTORY = Regex("^(?:working directory|cwd)\\s*:\\s*(.+)$", RegexOption.IGNORE_CASE)
private val COMMAND_WORD = Regex("""\bcommand\b""", RegexOption.IGNORE_CASE)
private val BLANKET_GRANT = Regex("""(?i)all future|future (?:[a-z]+ )*commands|all (?:[a-z]+ )*commands|every (?:[a-z]+ )*commands|blanket""")
private val PERMISSION_ACTION = Regex("""(?i)\b(allow|approve|trust)\b|\bpermission\s*\?|\bpermission (request|granted|denied|required|needed)\b""")
private val PERMISSION_HEADING = Regex("""(?i)run the following command|trust|permission\s*\?|permission (request|granted|denied|required|needed)""")

data class BlockedPrompt(
    val question: String,
    val details: List<String>,
    val options: List<PromptOption>,
    /** Which option the agent's cursor is on; -1 when it is on a row that is no option (Claude's Submit). */
    val selected: Int,
    /** The agent's own footer, such as "Esc to cancel · Tab to amend". */
    val hint: String?,
    /** A form of several questions: each one, answered or not. Empty for a single question. */
    val steps: List<PromptStep> = emptyList(),
    /** Several options can be ticked ([PromptOption.checked]), then sent with [keysForTicks]. */
    val multiSelect: Boolean = false,
    /** The row the cursor is on, counted as the arrow keys move ([PromptOption.row]). */
    val cursor: Int = options.getOrNull(selected)?.row ?: selected,
    /** False when the screen was cut before the whole request was visible (inline actions need the full text). */
    val complete: Boolean = true,
    /** A command or executable was visible in the request context. */
    val hasCommand: Boolean = false,
    /** An absolute folder or file target was visible in the request context. */
    val hasTarget: Boolean = false,
    /** The exact command or target text used to enable inline actions. */
    val evidence: String = "",
    /** The command text to display separately from the action summary. */
    val command: String = "",
    /** The file or folder target to display separately from the command. */
    val target: String = "",
    /** A script or multi-file patch that needs the full request rather than an inline approval. */
    val fullRequest: Boolean = false,
    /** The bounded raw request used for evidence, previews and revalidation. */
    val requestText: String = "",
    /** The request itself carries a persistent or project scope. */
    val requestScoped: Boolean = false,
    /** Raw lines that were joined into [target], so wrapped paths are not shown again as prose. */
    val targetFragments: List<String> = emptyList(),
) {
    /**
     * Keys that pick option [index]: move the cursor there, then Enter. This works for claude,
     * codex and pi menus alike, numbered or not.
     */
    fun keysFor(index: Int): List<String> = moves(options[index].row) + "enter"

    /** Arrow keys from the cursor to [row]. */
    private fun moves(row: Int, from: Int = cursor): List<String> {
        val delta = row - from
        val move = if (delta >= 0) "down" else "up"
        return List(kotlin.math.abs(delta)) { move }
    }

    /**
     * Keys that leave exactly [wanted] ticked in a multiple choice and send it: each option that
     * differs is toggled (Enter in Claude's form, Space where the footer says so), then the answer
     * goes on (→ to Claude's next question or its review; Enter where Space toggles).
     */
    fun keysForTicks(wanted: Set<Int>): List<String> {
        val space = hint?.let { SPACE_TOGGLES.containsMatchIn(it) } == true
        val keys = mutableListOf<String>()
        var at = cursor
        options.forEachIndexed { i, o ->
            if (o.checked == null || (i in wanted) == o.checked) return@forEachIndexed
            keys += moves(o.row, at)
            keys += if (space) "space" else "enter"
            at = o.row
        }
        keys += if (space) "enter" else "right"
        return keys
    }

    /** Keys that put the cursor in the "Type something." row, where typed words become the answer; null when there is none. */
    fun keysToType(): List<String>? = customIndex?.let { moves(options[it].row) }

    /** What each option does, for the card's buttons and the notification's. */
    fun role(index: Int): OptionRole {
        // Straight apostrophes for matching, so Claude's curly "Don’t" is a refusal too.
        val label = options[index].label.replace('’', '\'')
        val trimmed = label.trim()
        // The extra refusal words ("never", "refuse", "block", "always deny") are refusals only
        // under a permission: "Never retry" under an ordinary question is just a choice.
        val startsRefusal = REFUSAL_LEADING.containsMatchIn(trimmed) || ALWAYS_REFUSAL.containsMatchIn(trimmed)
        // "Don't ask me again" is a grant; "Don't allow for this session" / "Do not allow
        // permanently" / "Never allow for this project" / "Always deny" / "Block for this session"
        // are refusals that merely mention a scope.
        val asksAgain = trimmed.matches(Regex("""(?i)^(?:don'?t|do not) ask (?:me )?again\b.*$"""))
        return when {
            CUSTOM.matches(label) -> OptionRole.Custom
            CHAT.matches(label) -> OptionRole.Chat
            NO.containsMatchIn(label) && TELL.containsMatchIn(label) -> OptionRole.TellInstead
            asksAgain -> OptionRole.Always
            // "Always deny/reject/decline/block/refuse/disallow/forbid" is a refusal in any menu.
            ALWAYS_REFUSAL.containsMatchIn(trimmed) -> OptionRole.No
            NO.containsMatchIn(label) || (startsRefusal && hasPermissionContext()) -> OptionRole.No
            ALWAYS.containsMatchIn(label) && (YES.containsMatchIn(label) || trimmed.startsWith("Always", ignoreCase = true)) ->
                if (ordinaryChoice(index)) OptionRole.Other else OptionRole.Always
            YES.containsMatchIn(label) -> OptionRole.Yes
            // "For this project" under "Do you want to proceed?": a grant whose label doesn't start with Yes.
            scopeOnlyGrant(index) -> OptionRole.Always
            else -> OptionRole.Other
        }
    }

    /**
     * A choice that names a scope ("For this project", "For this session", "Remember") without yes or
     * allow in it, under a permission request. It is an affirmative grant, never an ordinary row.
     */
    private fun scopeOnlyGrant(index: Int): Boolean {
        val o = options[index]
        if (!hasPermissionContext() || ordinaryChoice(index)) return false
        val label = o.label.replace('’', '\'').trim()
        if (REFUSAL_LEADING.containsMatchIn(label) || ALWAYS_REFUSAL.containsMatchIn(label)) return false
        val texts = listOfNotNull(o.label, o.description).map { it.replace('’', '\'') }
        return texts.any { ALWAYS.containsMatchIn(it) || GRANT_SCOPE.containsMatchIn(it) }
    }

    /**
     * Whether an option is an affirmative choice, not a denial or a reply row. Beyond Yes/Allow,
     * imperative approval verbs ("Run", "Confirm", "Grant") count, and any other wording under a
     * permission request fails closed as affirmative unless it reads as an exit, refusal or info row.
     */
    fun isAffirmativeOption(index: Int): Boolean {
        when (role(index)) {
            OptionRole.Yes, OptionRole.Always -> return true
            OptionRole.No, OptionRole.TellInstead, OptionRole.Custom, OptionRole.Chat -> return false
            OptionRole.Other -> Unit
        }
        val label = options[index].label.replace('’', '\'').trim()
        if (label.matches(APPROVAL_LEADING) || label.matches(IMPERATIVE_APPROVAL)) return true
        return hasPermissionContext() && !NON_APPROVAL_LEADING.containsMatchIn(label)
    }

    private fun explicitOneTimeOption(index: Int): Boolean =
        options[index].label.contains(Regex("""(?i)\b(once|this command|this time)\b"""))

    /** Only an explicit one-use affirmation can be pressed without reviewing the grant. */
    private fun knownOneTimeOption(index: Int): Boolean {
        val label = KEY_SUFFIX.replace(options[index].label, "").trim()
        return label.matches(Regex("""(?i)^(yes|allow|approve|trust|continue|ok)(?:\s*,?\s*(?:proceed|continue|once|this command|this time))?[.!]?$"""))
    }

    /** A command, a target, a tool heading or approval wording: what makes "always" a grant, not a frequency. */
    private fun hasPermissionContext(): Boolean =
        hasCommand || hasTarget ||
            details.any {
                val s = it.trim()
                s.startsWith("$ ") || PROMPT_CONTEXT_LINE.matches(s) || TOOL_HEADER_LINE.matches(s) ||
                    PERMISSION_HEADING.containsMatchIn(s) || s.contains("Folder access", ignoreCase = true)
            } ||
            PERMISSION_ACTION.containsMatchIn(question) || COMMAND_WORD.containsMatchIn(question) || GENERIC_QUESTION.matches(question.trim())

    /**
     * "Always retry" or "For this session" under an ordinary question ("Which retry policy should we use?")
     * is a choice like any other, not a grant: scope words count only with permission context, on an
     * affirmative option, or as approval wording of their own ("Always allow", "Don't ask again").
     */
    private fun ordinaryChoice(index: Int): Boolean {
        val o = options[index]
        return !hasPermissionContext() && !AFFIRMATIVE_PREFIX.matches(o.label.trim()) &&
            !STRONG_GRANT.containsMatchIn(o.label.replace('’', '\'')) &&
            o.description?.replace('’', '\'')?.let(STRONG_GRANT::containsMatchIn) != true
    }

    /** A tail that is only a command: no scope words, no adverbs, at most a few bare words. */
    private fun plainCommand(tail: String): Boolean {
        val words = tail.trim().split(Regex("\\s+")).drop(1).filter { it.matches(Regex("[A-Za-z]+")) }.map { it.lowercase() }
        return tail.isNotBlank() && words.size <= 3 && words.none { it in SCOPE_WORDS || it.endsWith("ly") }
    }

    /** Whether the request is one of the wordings known to ask for a single use ([SINGLE_USE_QUESTION]). */
    private fun singleUseRequest(): Boolean {
        val q = question.trim()
        if (SINGLE_USE_QUESTION.matches(q)) return true
        // Codex's "Would you like to run the following command?": its options name any wider scope.
        if (details.any { STRUCTURED_COMMAND.containsMatchIn(it) }) return true
        val tail = SELF_CONTAINED_RUN.matchEntire(q)?.groupValues?.get(1) ?: return false
        return plainCommand(tail)
    }

    fun isScopedOption(index: Int): Boolean =
        isAffirmativeOption(index) && !ordinaryChoice(index) && (role(index) == OptionRole.Always ||
            options[index].label.replace('’', '\'').contains(GRANT_SCOPE) ||
            options[index].description?.replace('’', '\'')?.contains(GRANT_SCOPE) == true ||
            (requestScoped && !explicitOneTimeOption(index)))

    /** The first option that grants a scope, if there is one. */
    fun grantIndex(): Int? = options.indices.firstOrNull { isScopedOption(it) }

    /** An affirmative permission choice whose label or description needs explicit scope review. */
    fun requiresExplicitReview(index: Int): Boolean {
        val unknownDescription = options[index].description?.takeIf { it.isNotBlank() }?.let { !GRANT_SCOPE.containsMatchIn(it) } == true
        val blanket = listOf(question, options[index].label, options[index].description.orEmpty()).any { BLANKET_GRANT.containsMatchIn(it) }
        return isPermissionRequest() && isAffirmativeOption(index) &&
            (isAmbiguousApproval(index) || unknownDescription || (blanket && !explicitOneTimeOption(index)))
    }

    /** The explicit directory in the request, when the agent printed one. */
    fun workingDirectory(): String? = details.firstNotNullOfOrNull { line ->
        PROMPT_WORKING_DIRECTORY.matchEntire(line.trim())?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    /** The command, target, environment and question shown together for confirmation and inspection. */
    fun evidenceSummary(): String {
        val context = details.filter { PROMPT_CONTEXT_LINE.matches(it.trim()) }.joinToString("; ")
        val parsedCommand = command.takeIf { it.isNotBlank() }
        val parsedTarget = target.takeIf { it.isNotBlank() }
        val commandText = parsedCommand ?: parsedTarget ?: details.firstOrNull { it.startsWith("$ ") }?.takeIf { it.isNotBlank() }
        val targetText = parsedTarget?.takeIf { it != commandText }
        return listOfNotNull(context.ifEmpty { null }, commandText, targetText, question).joinToString("; ")
    }

    /** Whether this is a permission request rather than an ordinary question mentioning a path. */
    fun isPermissionRequest(): Boolean =
        hasCommand || hasTarget || details.any { it.startsWith("$ ") } ||
            (details.size > 1 && details.firstOrNull()?.matches(Regex("""(?i)^(bash command|(edit|create|write|read|update) file|fetch|web ?search|network request|tool use|notebook edit|mcp tool)$""")) == true) ||
            grantIndex() != null || options.any { it.label.trim().matches(Regex("""(?i)(allow|approve|trust)\b.*""")) }

    /** The one guard rule shared by cards, notifications and live revalidation. */
    fun needsGuard(index: Int): Boolean =
        !ordinaryChoice(index) && (isScopedOption(index) || role(index) == OptionRole.Always || isAmbiguousApproval(index) ||
            (isPermissionRequest() && !options[index].description.isNullOrBlank()))

    /**
     * A short label for a button: the key the menu binds goes ("Yes, proceed (y)"), a permanent
     * allow says what it allows ("Always for npm run"), and "No, and tell Claude what to do
     * differently" is "No, tell it…".
     */
    fun shortLabel(index: Int): String {
        val label = KEY_SUFFIX.replace(options[index].label, "").trim()
        return when (role(index)) {
            OptionRole.TellInstead -> "No, tell it…"
            OptionRole.Always -> {
                DONT_ASK_FOR.find(label)?.let { m ->
                    val what = m.groupValues[1].trim().removePrefix("commands that start with ").removeSuffix(" commands").trim()
                    "Always for $what"
                } ?: ALWAYS_ALLOW.find(label)?.let { "Always allow ${it.groupValues[1].trim()}" }
                ?: SESSION.find(label)?.let { "Yes, for this session" }
                ?: label
            }
            else -> label
        }
    }

    /** Bare Allow/Approve is ambiguous; a scoped choice is never a direct one-time approval. */
    fun isAmbiguousApproval(index: Int): Boolean {
        if (!isPermissionRequest() || !isAffirmativeOption(index) || isScopedOption(index) || ordinaryChoice(index)) return false
        val label = KEY_SUFFIX.replace(options[index].label, "").trim()
        return !knownOneTimeOption(index) || label.matches(Regex("""(?i)^(allow|approve|trust)[.!]?$""")) ||
            // A bare Yes is one-time only under a request known to ask for one use.
            (!explicitOneTimeOption(index) && !singleUseRequest())
    }

    /** The direct one-time approval, excluding scoped and unknown-scope choices. */
    val directApproveIndex: Int? get() = if (!complete || fullRequest) null else options.indices.firstOrNull {
        role(it) == OptionRole.Yes && knownOneTimeOption(it) && !isScopedOption(it) && !isAmbiguousApproval(it) &&
            options[it].description.isNullOrBlank()
    }

    /** The yes choice, when one exists; permanent grants are excluded, and bare Allow/Approve is ambiguous. */
    val approveIndex: Int? get() = options.indices.firstOrNull {
        role(it) == OptionRole.Yes && !isAmbiguousApproval(it)
    }

    /** The option that says no ("No", "No, exit", "No, and tell Codex what to do differently"), when one does. */
    val denyIndex: Int? get() = options.indices.firstOrNull { role(it) == OptionRole.No || role(it) == OptionRole.TellInstead }

    /** A plain yes-or-no question: both a yes and a no option, and they differ. */
    val yesNo: Boolean get() = approveIndex != null && denyIndex != null && approveIndex != denyIndex

    /** Claude's "Type something." row: the answer in your own words. */
    val customIndex: Int? get() = options.indices.firstOrNull { role(it) == OptionRole.Custom }

    /** The keys the footer names besides the menu's own (Tab to amend, Esc to cancel), as buttons. */
    val hintKeys: List<HintKey> get() = hint?.let(::hintKeys).orEmpty()

    /**
     * Whether this is the same question about the same thing, with the same choices: what a press checks
     * before it presses. Claude asks "Do you want to proceed?" with the same options for every command, so
     * the lines that say what it would do ([details]: the command, the file) count too. Its auto mode's
     * warning under a request it couldn't check counts down ("will automatically block this request in
     * 1:39"): a second later it is still that question, so the time is left out.
     */
    fun same(other: BlockedPrompt?): Boolean =
        other != null && other.question == question && other.details.map(::steady) == details.map(::steady) &&
            other.options.map { it.label } == options.map { it.label } &&
            other.options.map { it.description } == options.map { it.description } &&
            other.steps.map { it.label } == steps.map { it.label } && other.multiSelect == multiSelect &&
            other.complete == complete && other.hasCommand == hasCommand && other.hasTarget == hasTarget &&
            other.fullRequest == fullRequest && withoutCountdown(other.command) == withoutCountdown(command) && other.target == target &&
            other.targetFragments == targetFragments &&
            withoutCountdown(other.evidence) == withoutCountdown(evidence) &&
            withoutCountdown(other.requestText) == withoutCountdown(requestText) && other.requestScoped == requestScoped

    /** The complete displayed request, including option descriptions and grant scope. */
    fun identity(): String = listOf(
        question,
        details.map(::steady).joinToString("\n"),
        options.joinToString("\n") { "${it.label}|${it.description}|${it.row}|${it.checked}" },
        steps.joinToString("\n") { it.label },
        multiSelect.toString(), complete.toString(), hasCommand.toString(), hasTarget.toString(),
        withoutCountdown(evidence), withoutCountdown(requestText), withoutCountdown(command), target,
        fullRequest.toString(), requestScoped.toString(), hint.orEmpty(), targetFragments.joinToString("\n"),
    ).joinToString("\u0001")

    private fun steady(line: String): String = withoutCountdown(line)

    companion object {
        private val YES = Regex("^(yes|allow|approve|proceed|accept|trust|continue|ok)\\b", RegexOption.IGNORE_CASE)
        private val NO = Regex("^(no|deny|reject|decline|cancel|don'?t|do not)\\b", RegexOption.IGNORE_CASE)
        private val ALWAYS = Regex("always trust|(?:don['’]?t|do not) ask (me )?again|\\balways\\b|\\bpermanent(ly)?\\b|(for|during) (this|the) session|\\bremember\\b", RegexOption.IGNORE_CASE)
        private val TELL = Regex("\\btell\\b.*\\b(differently|instead)\\b|what to do", RegexOption.IGNORE_CASE)
        private val CUSTOM = Regex("^type something\\.?$", RegexOption.IGNORE_CASE)
        private val CHAT = Regex("^chat about this$", RegexOption.IGNORE_CASE)
        private val KEY_SUFFIX = Regex("\\s*\\((?:[a-z]|esc|tab|shift\\+tab)\\)$", RegexOption.IGNORE_CASE)
        private val DONT_ASK_FOR = Regex("don'?t ask again for (.+)$", RegexOption.IGNORE_CASE)
        private val ALWAYS_ALLOW = Regex("always allow (.+)$", RegexOption.IGNORE_CASE)
        private val SESSION = Regex("(for|during) (this|the) session", RegexOption.IGNORE_CASE)
        private val SPACE_TOGGLES = Regex("\\b(space|␣)\\b[^·]*toggle", RegexOption.IGNORE_CASE)
        /** [line] with the minutes and seconds left in Claude Code's countdown left out, for comparing details. */
        internal fun withoutCountdown(line: String): String = COUNTDOWN.replace(line, "in m:ss")

        /** "in 1:39", "in 12:05": the minutes and seconds left in Claude Code's warning. */
        private val COUNTDOWN = Regex("\\bin \\d+:\\d{2}\\b")
        private val TICK = Regex("^(?:\\[([ xX✓✔])\\]|([☐☑☒]))\\s*(.*)$")
        /** Claude Code's question form: its footer, its question tabs and a single question's chip. */
        private val CLAUDE_ASK_HINT = Regex("enter to select.*(↑/↓|tab/arrow keys) to navigate.*esc to cancel", RegexOption.IGNORE_CASE)
        private val CLAUDE_TABS = Regex("^←\\s+[☐☒☑✔]")
        private val CLAUDE_CHIP = Regex("^[☐☒☑✔]\\s+\\S")
        private val CLAUDE_ROW = Regex("^\\s*([❯›>]\\s*)?(\\d{1,2})\\.\\s+(\\S.*)$")
        private val CLAUDE_SUBMIT = Regex("^\\s*([❯›>]\\s*)?(Submit|Next)\\s*$")
        private val HINT_KEY = Regex("^(?:press\\s+)?(esc|escape|⎋|tab|⇥|shift\\+tab|⇧\\s?tab|ctrl\\+[a-z])\\s+(?:to\\s+)?([a-z][a-z ]*[a-z])$", RegexOption.IGNORE_CASE)
        private val CURSOR = Regex("^(\\s*)[❯›▶►➤→>]\\s+(\\S.*)$")
        private val NUMBERED = Regex("^(\\d{1,2})[.)]\\s+(.+)$")
        private val HARD_RULE = Regex("^[─━═▔▁]{6,}$")
        private val SOFT_RULE = Regex("^[╌┄┈╍┅┉\\-–—·.]{6,}$")
        private val BOX_EDGE = Regex("^[╭╮╰╯│┃]")

        /** Parses the bottom of a blocked agent's screen; null when no menu is visible. */
        fun parse(screen: String): BlockedPrompt? {
            val lines = screen.lines().map(::unbox)
            claudeQuestion(lines)?.let { return it }
            val width = lines.maxOfOrNull { it.length } ?: return null
            val cursorAt = lines.indices.lastOrNull { CURSOR.matches(lines[it]) } ?: return null
            val match = CURSOR.matchEntire(lines[cursorAt])!!
            val textCol = match.groups[2]!!.range.first
            val numbered = NUMBERED.matches(match.groupValues[2])

            fun indent(line: String) = line.length - line.trimStart().length
            fun isOption(i: Int): Boolean {
                val line = lines[i]
                if (i == cursorAt) return true
                if (line.isBlank() || indent(line) != textCol) return false
                return !numbered || NUMBERED.matches(line.trim())
            }
            fun isContinuation(i: Int) = lines[i].isNotBlank() && indent(lines[i]) > textCol

            var start = cursorAt
            while (start > 0 && (isOption(start - 1) || isContinuation(start - 1))) start--
            while (start < cursorAt && !isOption(start)) start++
            var end = cursorAt
            while (end + 1 < lines.size && (isOption(end + 1) || isContinuation(end + 1))) end++

            val options = mutableListOf<PromptOption>()
            var selected = 0
            var previous = ""
            for (i in start..end) {
                val raw = if (i == cursorAt) match.groupValues[2] else lines[i].trim()
                if (isOption(i)) {
                    if (i == cursorAt) selected = options.size
                    val num = NUMBERED.matchEntire(raw)
                    options += PromptOption(num?.groupValues?.get(2)?.trim() ?: raw, num?.groupValues?.get(1)?.toInt())
                } else if (options.isNotEmpty()) {
                    // A line that reached the right edge wrapped, so the next one continues it (with no
                    // space when it was cut mid-word); after a short line, the text describes the option.
                    val last = options.removeAt(options.size - 1)
                    val joiner = if (previous.length >= width) "" else " "
                    options += when {
                        last.description != null -> last.copy(description = last.description + (if (previous.length >= width - 12) joiner else " ") + raw)
                        previous.length >= width - 12 -> last.copy(label = last.label + joiner + raw)
                        else -> last.copy(description = raw)
                    }
                }
                previous = lines[i]
            }
            if (options.isEmpty()) return null
            // Boxes to tick ("[ ] LM-O", "☑ Tests"): a multiple choice.
            val ticked = options.map { o -> TICK.matchEntire(o.label) }
            val multi = ticked.count { it != null } >= 2
            val rows = options.mapIndexed { i, o ->
                val t = ticked[i]
                if (multi && t != null) o.copy(label = t.groupValues[3], checked = (t.groupValues[1].ifEmpty { t.groupValues[2] }) !in setOf(" ", "☐"), row = i)
                else o.copy(row = i)
            }

            var contextCut = false
            val above = context(lines, start, width) { contextCut = true }.filterNot { CLAUDE_TABS.containsMatchIn(it) }
            // Completeness is about content, not position: earlier transcript lines are fine,
            // but a cropped menu with no command or target behind it is not actionable.

            val questionAt = above.indexOfLast { it.endsWith("?") }.takeIf { it >= 0 }
                ?: above.indexOfLast { it.contains("? ") }.takeIf { it >= 0 }
                ?: 0
            val question = above.getOrNull(questionAt) ?: "The agent needs your answer"
            val details = above.filterIndexed { i, _ -> i != questionAt }
            // A self-contained question names its own request; a generic "proceed?" with no
            // command or target behind it does not.
            val generic = GENERIC_QUESTION.matches(question)
            // A tool header or other metadata is not the request itself.
            val content = above.filterNot {
                it.trim().matches(Regex("""(?i)(bash command|(edit|create|write|read|update) file|fetch|web ?search|network request|tool use|notebook edit|mcp tool)""")) ||
                    it.trim().matches(Regex("""(?i)(environment|working directory|cwd)\s*:.*"""))
            }
            // A recognized permission heading asks for a command or target; a bare heading with
            // metadata and a Yes/No menu does not show them.
            val toolHeader = Regex("""(?i)(bash command|(edit|create|write|read|update) file|fetch|web ?search|network request|tool use|notebook edit|mcp tool)""")
            val explicitPermissionHeading = PERMISSION_HEADING.containsMatchIn(question) ||
                above.any { PERMISSION_HEADING.containsMatchIn(it) || it.contains("Folder access", ignoreCase = true) }
            val permissionHeading = explicitPermissionHeading || above.any { it.trim().matches(toolHeader) }
            // Only the current request may supply evidence. Hard dividers, transcript bullets,
            // and Codex's request marker all bound it; old terminal output cannot enable a press.
            val hardStart = (0 until start).lastOrNull { HARD_RULE.matches(lines[it].trim()) }?.plus(1) ?: 0
            val codexStart = (0 until start).lastOrNull { lines[it].trimStart().startsWith("›") }
            val bulletStart = (0 until start).lastOrNull {
                lines[it].trimStart().startsWith("•") || lines[it].trimStart().startsWith("●")
            }?.plus(1) ?: 0
            val requestStart = maxOf(if (codexStart != null && codexStart >= hardStart) codexStart else hardStart, bulletStart)
            val requestLines = lines.subList(requestStart, start)
            val commandWord = Regex("""(?i)^(sudo\s+)?(touch|printf|npm|git|mkdir|rm|cp|mv|echo|cat|ls|apply_patch|sed|awk|python3?|node|bun|cargo|go|docker|kubectl|ssh|scp|rsync|make|cmake|gradle|pytest|vite|bash|sh|zsh|curl|wget|\./|\.\./)\b""")
            val commandMention = Regex("""(?i)\b(sudo\s+)?(touch|printf|npm|git|mkdir|rm|cp|mv|echo|cat|ls|apply_patch|sed|awk|python3?|node|bun|cargo|go|docker|kubectl|ssh|scp|rsync|make|cmake|gradle|pytest|vite|bash|sh|zsh|curl|wget)\b""")
            val commandBlockLines = requestLines.indices.flatMap { i ->
                if (!SOFT_RULE.matches(requestLines[i].trim())) return@flatMap emptyList()
                val rest = requestLines.drop(i + 1)
                val body = rest.takeWhile { !SOFT_RULE.matches(it.trim()) }
                if (rest.size > body.size) body.filter { it.isNotBlank() } else emptyList()
            }
            val structuredCommandRequest = above.any { it.contains("run the following command", ignoreCase = true) }
            val permissionQuestion = PERMISSION_ACTION.containsMatchIn(question)
            val fileToolPrompt = above.any {
                it.trim().matches(Regex("""(?i)(edit|create|write|read|update) file"""))
            } || question.matches(Regex("""(?i).*(edit|create|write|read|update) file.*"""))
            val trustPrompt = question.contains("trust", ignoreCase = true) || above.any { it.contains("Folder access", ignoreCase = true) }
            // "Always retry" under "Which retry policy should we use?" is an ordinary choice: scope
            // words make a grant only with permission context, on an affirmative row, or as approval
            // wording of their own ("Always allow", "Don't ask again").
            val grantContext = permissionHeading || permissionQuestion || trustPrompt || fileToolPrompt || generic ||
                COMMAND_WORD.containsMatchIn(question) || commandBlockLines.isNotEmpty() ||
                requestLines.any { it.trim().startsWith("$ ") }
            val grants = rows.any { row ->
                val texts = listOfNotNull(row.label, row.description).map { it.replace('’', '\'') }
                texts.any { STRONG_GRANT.containsMatchIn(it) } ||
                    ((grantContext || AFFIRMATIVE_PREFIX.matches(row.label.trim())) &&
                        texts.any { ALWAYS.containsMatchIn(it) || GRANT_SCOPE.containsMatchIn(it) })
            }
            // A location in an ordinary question is context, not permission evidence.
            val pathPermissionContext = fileToolPrompt || trustPrompt || grants || permissionQuestion ||
                (permissionHeading && (generic || explicitPermissionHeading))
            val relativeTarget = Regex("""^(?:[A-Za-z0-9_.-]+/)+[A-Za-z0-9_.-]+$|^[A-Za-z0-9_.-]+\.[A-Za-z0-9]+$""")
            val absoluteExecutable = Regex("""^/.+/(?:bin|sbin)/[^/]+(?:\s+.*)?$""")
            val targetRawLines = mutableListOf<String>()
            val targetLines = mutableListOf<String>()
            val targetGroupComplete = mutableListOf<Boolean>()
            if (trustPrompt) {
                // Codex wraps a folder path at terminal width, often in the middle of a
                // word. Join only path-shaped continuation lines; a question, command,
                // rule, or a new absolute path ends the target.
                var i = 0
                while (i < requestLines.size) {
                    val start = requestLines[i].trim()
                    if ((!start.startsWith("/") && !start.startsWith("~/")) || start.contains("://") || absoluteExecutable.matches(start)) {
                        i++
                        continue
                    }
                    val fragments = mutableListOf<String>()
                    var j = i
                    while (j < requestLines.size) {
                        val s = requestLines[j].trim()
                        val continuation = j > i && s.isNotEmpty() && s.none { it.isWhitespace() } &&
                            !s.startsWith("/") && !s.startsWith("~/") && !s.endsWith("?") &&
                            !s.contains("? ") && !s.matches(toolHeader) && !commandWord.containsMatchIn(s) &&
                            !s.startsWith("Reason:") && !s.startsWith("❯") && !s.startsWith("→") &&
                            !SOFT_RULE.matches(s) && !HARD_RULE.matches(s)
                        if ((j == i && (s.startsWith("/") || s.startsWith("~/"))) || continuation) {
                            fragments += requestLines[j]
                            j++
                        } else break
                    }
                    if (fragments.isNotEmpty()) {
                        targetRawLines += fragments
                        targetLines += fragments.joinToString("") { it.trim() }
                        val last = fragments.last().trim()
                        targetGroupComplete += last.isNotEmpty() && !last.endsWith("-") && !last.endsWith("/") && !last.endsWith(".")
                        i = j
                    } else i++
                }
            } else {
                requestLines.forEach { line ->
                    val s = line.trim()
                    if (!s.contains("://") && !absoluteExecutable.matches(s) && (((s.startsWith("/") || s.startsWith("~/")) && pathPermissionContext) ||
                        (fileToolPrompt && relativeTarget.matches(s)))) {
                        targetRawLines += line
                        targetLines += s
                        targetGroupComplete += s.isNotEmpty() && !s.endsWith("-") && !s.endsWith("/") && !s.endsWith(".")
                    }
                }
            }
            val targetLike = targetLines.isNotEmpty()
            val targetComplete = !contextCut && targetGroupComplete.all { it }
            // Delimiters delimit the whole request block: do not drop a second command,
            // a continuation, or a line that happens to end in a question mark.
            var uncertainBoundary = false
            val commandEvidenceLines = (if (commandBlockLines.isNotEmpty()) commandBlockLines.filter { line ->
                val s = line.trim()
                pathPermissionContext || !(s.startsWith("/") || s.startsWith("~/") || s.startsWith("./") || s.startsWith("../"))
            } else buildList {
                // No delimiters: the command starts at a line known to be one (`$ …`, a known
                // executable, or the line under Claude's "Bash command") and keeps every line after
                // it that is not plainly prose, in order. A second line means the boundary is
                // uncertain (a wrapped or continued command), and the whole request is reviewed.
                val squeezedQuestion = question.filterNot { it.isWhitespace() }
                val questionRows = HashSet<Int>()
                for (from in requestLines.indices) {
                    val joined = StringBuilder()
                    for (to in from until requestLines.size) {
                        joined.append(requestLines[to].filterNot { it.isWhitespace() })
                        if (joined.length > squeezedQuestion.length) break
                        if (joined.isNotEmpty() && joined.toString() == squeezedQuestion) { questionRows += from..to; break }
                    }
                }
                val bashHeaderAt = requestLines.indexOfFirst { it.trim().equals("Bash command", ignoreCase = true) }
                var underHeader = bashHeaderAt >= 0
                var started = false
                var proseWraps = false
                requestLines.forEachIndexed { i, line ->
                    val s = line.trim()
                    if (s.isEmpty() || i in questionRows || line in targetRawLines || s.startsWith("Reason:") || s.matches(toolHeader) ||
                        PROMPT_CONTEXT_LINE.matches(s) || SOFT_RULE.matches(s) || HARD_RULE.matches(s)
                    ) {
                        proseWraps = false
                        return@forEachIndexed
                    }
                    val known = s.startsWith("$ ") || (s.startsWith("/") && pathPermissionContext) ||
                        (commandWord.containsMatchIn(s) && (!s.startsWith("./") && !s.startsWith("../") || pathPermissionContext))
                    val firstUnderHeader = underHeader && i > bashHeaderAt
                    if (firstUnderHeader) underHeader = false
                    // A sentence (Claude's description of the command, its warning): a capital or a
                    // symbol first, and nothing a shell would read.
                    val prose = (s.first().isUpperCase() || s.first().code > 127) && s.none { it in "|&;<>`$\\" }
                    when {
                        known || (firstUnderHeader && !started && !prose) -> {
                            add(line); started = true; proseWraps = false
                        }
                        !started -> Unit
                        prose -> proseWraps = line.length >= width - 12
                        // The wrapped rest of that sentence.
                        proseWraps -> proseWraps = line.length >= width - 12
                        else -> { add(line); uncertainBoundary = true }
                    }
                }
                // `git status &&` with nothing after it: the rest of the command is not on screen.
                if (isNotEmpty() && last().trimEnd().let { it.endsWith("&&") || it.endsWith("||") || it.endsWith("|") || it.endsWith("\\") }) {
                    uncertainBoundary = true
                }
            }).filterNot { it in targetRawLines }
            val questionCommandEvidence = if (!structuredCommandRequest && !question.trim().startsWith("Reason:") &&
                permissionQuestion && !COMMAND_WORD.containsMatchIn(question) && commandMention.containsMatchIn(question)) question else null
            val commandLike = commandEvidenceLines.isNotEmpty() || questionCommandEvidence != null
            val permissionLike = grants || permissionHeading || rows.any {
                it.label.trim().matches(Regex("""(?i)(allow|approve|trust)\b.*"""))
            }
            val complete = !contextCut && content.isNotEmpty() && when {
                trustPrompt -> targetLike && targetComplete
                permissionQuestion -> commandLike || (targetLike && targetComplete)
                permissionLike || generic -> commandLike || (targetLike && targetComplete)
                else -> true
            }
            // Keep the original ordered lines, including repeated commands and whitespace.
            // The command block is extracted once; no distinctBy/distinct can erase a script change.
            val returnedDetails = buildList {
                val compactTarget = targetLines.joinToString("") { it.replace(Regex("\\s+"), "") }
                fun isTargetDetail(line: String): Boolean {
                    if (line in targetRawLines || line.trim() in targetLines) return true
                    val compact = line.trim().replace(Regex("\\s+"), "")
                    return compact.length >= 4 && compactTarget.contains(compact) &&
                        (line.contains("/") || compact.length > 12)
                }
                var insertedTarget = false
                details.forEach { line ->
                    if (isTargetDetail(line)) {
                        if (!insertedTarget) {
                            addAll(targetLines)
                            insertedTarget = true
                        }
                    } else add(line)
                }
                if (!insertedTarget) addAll(targetLines)
            }
            val patchText = requestLines.joinToString("\n")
            val patchFiles = Regex("""\*\*\* (Add|Update|Delete) File:""").findAll(patchText).count()
            val patchBody = patchText.substringAfter("*** Begin Patch", "").substringBefore("*** End Patch")
            val patchBodyLines = patchBody.lines().map { it.trim() }.toSet()
            val outsideCommand = Regex("""(?i)^(sudo\s+)?(git|npm|terraform|bash|sh|python3?|node|curl|wget|\./|\.\./|/)\b""")
            val outsideCommands = requestLines.filter { line ->
                val s = line.trim()
                s.isNotBlank() && s !in patchBodyLines && !s.matches(toolHeader) && s != question.trim() &&
                    !s.startsWith("PATCH") && !s.matches(Regex("""^[─━═▔▁╌┄┈╍┅┉\-–—·.]{6,}$""")) &&
                    !s.contains("apply_patch") && (commandWord.containsMatchIn(s) || outsideCommand.containsMatchIn(s) || s.startsWith("/"))
            }
            val patchTerminated = patchText.contains("*** End Patch")
            val trailingCommands = patchText.substringAfter("*** End Patch", "").lines().map { it.trim() }.filter { s ->
                s.isNotBlank() && s != "PATCH" && s != question.trim() &&
                    !s.matches(Regex("""^[─━═▔▁╌┄┈╍┅┉\-–—·.]{6,}$""")) &&
                    !s.matches(Regex("""^\d+\.\s+.*""")) && !s.startsWith("❯") && !s.startsWith("→")
            }
            // Only a single, complete apply_patch block may be answered inline. In
            // particular, an unrecognized command before or after the patch is not hidden
            // by the patch preview.
            val patchBlockLines = commandBlockLines.map { it.trim() }.filter { it.isNotEmpty() }
            val patchOnly = patchBlockLines.size >= 4 &&
                patchBlockLines.first().startsWith("apply_patch") &&
                patchBlockLines.getOrNull(1) == "*** Begin Patch" &&
                patchBlockLines.last() == "PATCH" &&
                patchBlockLines[patchBlockLines.lastIndex - 1] == "*** End Patch" &&
                patchBlockLines.count { it.startsWith("apply_patch") } == 1
            val uncertainContinuation = uncertainBoundary || requestLines.any { line ->
                val s = line.trim()
                s.isNotBlank() && s.endsWith("?") && s != question.trim() &&
                    (line in commandBlockLines || line in commandEvidenceLines || s in trailingCommands)
            }
            val singleCommandBlock = commandBlockLines.size == 1 && run {
                val s = commandBlockLines.single().trim()
                commandWord.containsMatchIn(s) || s.startsWith("$ ") ||
                    (s.startsWith("/") && pathPermissionContext) ||
                    ((s.startsWith("./") || s.startsWith("../")) && pathPermissionContext)
            }
            val fullRequest = if (patchFiles > 0) {
                uncertainContinuation || !patchTerminated || patchFiles > 1 || !patchOnly || outsideCommands.isNotEmpty() || trailingCommands.isNotEmpty() ||
                    !EditCalls.patchLossless(patchText)
            } else uncertainContinuation || (commandBlockLines.isNotEmpty() && commandEvidenceLines.isNotEmpty() && !singleCommandBlock) ||
                commandEvidenceLines.size > 1 || requestLines.any { it.contains("<<") }
            val displayCommandLines = if (fullRequest && patchFiles > 0) {
                // Keep every raw row, including a wrapped continuation the diff parser cannot show.
                requestLines
            } else commandEvidenceLines
            val evidence = (displayCommandLines + targetLines + listOfNotNull(questionCommandEvidence)).joinToString("\n")
            val hint = lines.drop(end + 1).take(3).firstOrNull { it.isNotBlank() }?.trim()
            return BlockedPrompt(
                question, returnedDetails, rows, selected, hint,
                steps = tabsAbove(lines, start), multiSelect = multi, complete = complete,
                hasCommand = commandLike, hasTarget = targetLike, evidence = evidence,
                command = displayCommandLines.joinToString("\n"), target = targetLines.joinToString("\n"), fullRequest = fullRequest,
                requestText = requestLines.joinToString("\n"),
                requestScoped = (trustPrompt && targetLike) || GRANT_SCOPE.containsMatchIn(question) || above.any { GRANT_SCOPE.containsMatchIn(it) },
                targetFragments = targetRawLines,
            )
        }

        /**
         * Claude Code's question form (AskUserQuestion), under its own footer: numbered rows with a
         * description under each, "Type something." for your own words, a rule, then "Chat about
         * this"; in a multiple choice a box on each row and a Submit (or Next) line before the rule,
         * which the cursor stops on too. Over it the question, under the tabs of a form of several.
         */
        private fun claudeQuestion(lines: List<String>): BlockedPrompt? {
            val hintAt = lines.indexOfLast { CLAUDE_ASK_HINT.containsMatchIn(it) }.takeIf { it >= 0 } ?: return null
            val from = maxOf(0, hintAt - 64)
            val found = (from until hintAt).mapNotNull { i -> CLAUDE_ROW.matchEntire(lines[i])?.let { i to it } }
            // The menu is the last run that starts at 1.
            val first = found.indexOfLast { it.second.groupValues[2] == "1" }.takeIf { it >= 0 } ?: return null
            val rows = found.drop(first)
            if (rows.size < 2 || rows.withIndex().any { (k, r) -> r.second.groupValues[2].toInt() != k + 1 }) return null
            // A multiple choice's Submit line between the last two rows takes the cursor; "Next" (older versions) does not.
            val submitAt = (rows[rows.size - 2].first + 1 until rows.last().first).firstOrNull { CLAUDE_SUBMIT.matches(lines[it]) }
            val submitLine = submitAt?.let { CLAUDE_SUBMIT.matchEntire(lines[it]) }
            val submitStop = submitLine?.groupValues?.get(2) == "Submit"
            val options = mutableListOf<PromptOption>()
            var selected = -1
            var cursor = -1
            rows.forEachIndexed { k, (at, m) ->
                var label = m.groupValues[3].trim()
                val tick = TICK.matchEntire(label)
                if (tick != null) label = tick.groupValues[3].trim()
                val row = if (submitStop && k == rows.size - 1) k + 1 else k
                // The description: the lines under the row, indented past its number, up to the next row or rule.
                val end = rows.getOrNull(k + 1)?.first ?: hintAt
                val description = (at + 1 until end).asSequence().map { lines[it] }
                    .takeWhile { it.isNotBlank() && !HARD_RULE.matches(it.trim()) && !CLAUDE_SUBMIT.matches(it) }
                    .map { it.trim() }.joinToString(" ").ifEmpty { null }
                val custom = CUSTOM.matches(label)
                options += PromptOption(label, k + 1, description, checked = if (tick != null && !custom) tick.groupValues[1] != " " else null, row = row)
                if (m.groupValues[1].isNotEmpty()) { selected = k; cursor = row }
            }
            if (submitStop && submitLine!!.groupValues[1].isNotEmpty()) cursor = rows.size - 1
            if (cursor < 0) return null
            val multi = options.any { it.checked != null }

            // The question: the text right over the first row, joined back where it wrapped.
            val text = mutableListOf<String>()
            var i = rows.first().first - 1
            while (i >= 0 && rows.first().first - i < 30) {
                val t = lines[i].trim()
                if (t.isEmpty()) { if (text.isNotEmpty()) break; i--; continue }
                if (CLAUDE_CHIP.containsMatchIn(t) || CLAUDE_TABS.containsMatchIn(t) || HARD_RULE.matches(t)) break
                text.add(0, t)
                i--
            }
            val question = text.joinToString(" ").ifEmpty { return null }
            return BlockedPrompt(
                question, emptyList(), options, selected, lines[hintAt].trim(),
                steps = tabsAbove(lines, rows.first().first), multiSelect = multi, cursor = cursor,
            )
        }

        /**
         * Claude's question tabs over a form of several questions, `←  ☒ Route  ☐ Author  ✔ Submit  →`:
         * ☐ unanswered, ☒ answered, ✔ the Submit step. The one asked now is the first unanswered,
         * or Submit once all are. Empty when there are no tabs, or only one question.
         */
        private fun tabsAbove(lines: List<String>, before: Int): List<PromptStep> {
            for (i in before - 1 downTo maxOf(0, before - 60)) {
                val t = lines[i].trim()
                if (!CLAUDE_TABS.containsMatchIn(t)) continue
                val tabs = Regex("([☐☒☑✔])\\s+(.+?)(?=\\s{2,}|\\s*→?\\s*$)").findAll(t.removePrefix("←").trim())
                    .map { it.groupValues[1] to it.groupValues[2].trim() }.toList()
                val questions = tabs.filter { it.first != "✔" }
                if (questions.size < 2) return emptyList()
                val current = questions.indexOfFirst { it.first == "☐" }
                return questions.mapIndexed { k, (mark, label) -> PromptStep(label, answered = mark != "☐", current = k == current) } +
                    PromptStep("Submit", answered = false, current = current < 0, submit = true)
            }
            return emptyList()
        }

        /** "Esc to cancel · Tab to amend" → Amend (Tab) and Cancel (Esc); Enter and the arrows are the menu's own. */
        private fun hintKeys(hint: String): List<HintKey> =
            hint.split('·', '•', '|', ',', ';').flatMap { it.split(Regex("\\s+or\\s+", RegexOption.IGNORE_CASE)) }
                .mapNotNull { part -> HINT_KEY.matchEntire(part.trim().trimEnd('.')) }
                .map { m ->
                    val key = when (val k = m.groupValues[1].lowercase()) {
                        "esc", "escape", "⎋" -> "esc"
                        "tab", "⇥" -> "tab"
                        "shift+tab", "⇧tab", "⇧ tab" -> "shift+tab"
                        else -> k
                    }
                    HintKey(m.groupValues[2].trim().replaceFirstChar { it.uppercase() }, key)
                }
                .distinctBy { it.key }
                // Cancel last, as the web UI puts it.
                .sortedBy { it.key == "esc" }

        /** The lines above the menu that explain it, joined back into sentences where they wrapped. */
        /** A command or target line in the request context (a shell line, or context beyond the question). */
        private fun context(lines: List<String>, menuStart: Int, width: Int, onCut: () -> Unit = {}): List<String> {
            val picked = mutableListOf<String>()
            var i = menuStart - 1
            while (i >= 0 && picked.size < 14) {
                val line = lines[i]
                val text = line.trim()
                if (HARD_RULE.matches(text) || CURSOR.matches(line) || text.startsWith("•") || text.startsWith("●") || BOX_EDGE.containsMatchIn(text)) break
                picked.add(0, line)
                i--
            }
            if (picked.size >= 14 && i >= 0) onCut()
            val out = mutableListOf<String>()
            var prev: String? = null
            for (line in picked) {
                val text = line.trim()
                if (text.isEmpty() || SOFT_RULE.matches(text)) {
                    prev = null
                    continue
                }
                val p = prev
                when {
                    p != null && p.length >= width -> out[out.size - 1] = out.last() + text
                    // A line indented deeper than the one above is its block (Claude's command under "Bash command"), not its rest.
                    p != null && text.first().isLowerCase() && !out.last().endsWith(".") && !out.last().endsWith(":") &&
                        line.length - line.trimStart().length <= p.length - p.trimStart().length ->
                        out[out.size - 1] = out.last() + " " + text
                    else -> out += text
                }
                prev = line
            }
            return out
        }

        /** Drops the side borders of a boxed dialog so its contents parse like any other screen. */
        private fun unbox(line: String): String {
            val t = line.trimEnd()
            val lead = t.indexOfFirst { !it.isWhitespace() }
            if (lead < 0) return ""
            if ((t[lead] == '│' || t[lead] == '┃') && t.length > lead + 1 && (t.last() == '│' || t.last() == '┃')) {
                return " ".repeat(lead) + t.substring(lead + 1, t.length - 1).trimEnd()
            }
            return t
        }
    }
}

data class PromptOption(
    val label: String,
    val number: Int? = null,
    val description: String? = null,
    /** In a multiple choice, whether its box is ticked now; null for a row with no box. */
    val checked: Boolean? = null,
    /** Its place in the order the arrow keys move through the menu. */
    val row: Int = 0,
)

/** One question of a form of several; [submit] is the last step, where the answers are sent. */
data class PromptStep(val label: String, val answered: Boolean, val current: Boolean, val submit: Boolean = false)

/** A key the agent's footer names, as a button: "Amend" for Tab, "Cancel" for Esc. */
data class HintKey(val label: String, val key: String)

/** What an option does: the card shows Yes first, a permanent allow behind the fingerprint, and "No, tell it…" opening the reply. */
enum class OptionRole { Yes, Always, No, TellInstead, Custom, Chat, Other }
