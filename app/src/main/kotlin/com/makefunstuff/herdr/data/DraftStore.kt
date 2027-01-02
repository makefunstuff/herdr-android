package com.makefunstuff.herdr.data

import android.content.Context
import com.makefunstuff.herdr.core.share.ShareText
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * What you were typing in each chat, kept in the app's preferences so a draft survives leaving the
 * chat, a rotation and a restart of the app. A draft is removed when it is empty (sent or erased).
 */
class DraftStore(context: Context) {
    private val prefs = context.getSharedPreferences("drafts", Context.MODE_PRIVATE)
    private val liveAttempts = mutableSetOf<String>()

    fun get(key: String): String = prefs.getString(key, null).orEmpty()

    private val _added = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** The keys of drafts something was added to from outside their chat ([add]), so an open chat shows it. */
    val added: SharedFlow<String> = _added.asSharedFlow()
    private val _pendingAdded = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** A failed denial reply became recoverable; active sends never emit this. */
    val pendingAdded: SharedFlow<String> = _pendingAdded.asSharedFlow()

    fun put(key: String, text: String) {
        if (text == get(key)) return
        // An emptied draft (sent or erased) holds no recovered follow-up any more.
        prefs.edit().apply { if (text.isEmpty()) { remove(key); remove(recoveredKey(key)) } else putString(key, text) }.apply()
    }

    private fun recoveredKey(chatKey: String) = "$chatKey/recovered-follow-up"

    /**
     * Whether [chatKey]'s draft holds a follow-up: words written for the agent's next prompt, not as
     * an answer to a question. Recovered denial replies and "Inspect diff & steer" handoffs are
     * marked so. Until it is sent or erased, Send gives it to the agent only as a prompt while it is
     * at rest, and keeps it while it asks something (typed into a menu, its Enter would pick a row).
     */
    fun hasFollowUp(chatKey: String): Boolean = prefs.getBoolean(recoveredKey(chatKey), false)

    /** Kept for callers of the recovered-reply name: the same follow-up mark. */
    fun hasRecoveredFollowUp(chatKey: String): Boolean = hasFollowUp(chatKey)

    /** The follow-up went (or is held as a prompt): the draft is an ordinary one again. */
    fun clearFollowUp(chatKey: String) {
        if (hasFollowUp(chatKey)) prefs.edit().remove(recoveredKey(chatKey)).apply()
    }

    fun clearRecoveredFollowUp(chatKey: String) = clearFollowUp(chatKey)

    /** Marks the draft as a follow-up (see [hasFollowUp]). */
    fun markFollowUp(chatKey: String) {
        prefs.edit().putBoolean(recoveredKey(chatKey), true).apply()
    }

    private fun markRecoveredFollowUp(chatKey: String) = markFollowUp(chatKey)

    /**
     * Adds [text] from outside the chat as the agent's next prompt: the handoff of a review comment
     * ("Open chat draft"). It is a follow-up, so Send can never type it into a question's menu.
     */
    @Synchronized
    fun addFollowUp(key: String, text: String) {
        add(key, text)
        markFollowUp(key)
    }

    /** Adds [text] to the end of the draft under [key] from outside its chat (something shared to it). */
    @Synchronized
    fun add(key: String, text: String) {
        put(key, ShareText.intoDraft(get(key), text))
        _added.tryEmit(key)
    }

    private fun pendingKey(chatKey: String, attempt: String) = "$chatKey/pending-deny-reply/$attempt"
    private fun pendingQueueKey(chatKey: String) = "$chatKey/pending-deny-replies"

    /** Starts one send. It is not recoverable until [markPendingReplyRecoverable]. */
    @Synchronized
    fun addPendingReply(chatKey: String, attempt: String, text: String) {
        val queueKey = pendingQueueKey(chatKey)
        val entries = get(queueKey).lines().filter { it.isNotBlank() }
        if (entries.none { it == attempt || it == "active:$attempt" || it == "failed:$attempt" }) {
            put(queueKey, (entries + "active:$attempt").joinToString("\n"))
        }
        put(pendingKey(chatKey, attempt), text)
        liveAttempts += "$chatKey/$attempt"
    }

    /** Marks a send whose No may have gone through as safe to recover in chat. */
    @Synchronized
    fun markPendingReplyRecoverable(chatKey: String, attempt: String) {
        val queueKey = pendingQueueKey(chatKey)
        val entries = get(queueKey).lines().filter { it.isNotBlank() }
        var found = false
        val updated = entries.map { entry ->
            if (entry == attempt || entry == "active:$attempt") {
                found = true
                "failed:$attempt"
            } else entry
        }
        if (found) {
            put(queueKey, updated.joinToString("\n"))
            liveAttempts -= "$chatKey/$attempt"
            _pendingAdded.tryEmit(chatKey)
        }
    }

    /** Failed replies in their original order; active sends are deliberately excluded. */
    fun recoverableReplies(chatKey: String): List<Pair<String, String>> =
        get(pendingQueueKey(chatKey)).lines().filter { it.isNotBlank() }.mapNotNull { entry ->
            if (entry.startsWith("active:")) return@mapNotNull null
            val attempt = entry.removePrefix("failed:")
            get(pendingKey(chatKey, attempt)).takeIf { it.isNotBlank() }?.let { attempt to it }
        }

    /** Active sends left by a previous process. They are offered for manual review, not auto-sent. */
    fun orphanedReplies(chatKey: String): List<Pair<String, String>> =
        get(pendingQueueKey(chatKey)).lines().filter { it.isNotBlank() }.mapNotNull { entry ->
            if (!entry.startsWith("active:")) return@mapNotNull null
            val attempt = entry.removePrefix("active:")
            if ("$chatKey/$attempt" in liveAttempts) return@mapNotNull null
            get(pendingKey(chatKey, attempt)).takeIf { it.isNotBlank() }?.let { attempt to it }
        }

    /** Clears only [attempt], leaving other failed messages queued. */
    @Synchronized
    fun clearPendingReply(chatKey: String, attempt: String) {
        put(pendingKey(chatKey, attempt), "")
        liveAttempts -= "$chatKey/$attempt"
        val queueKey = pendingQueueKey(chatKey)
        val remaining = get(queueKey).lines().filter { it.isNotBlank() &&
            it != attempt && it != "active:$attempt" && it != "failed:$attempt" }
        put(queueKey, remaining.joinToString("\n"))
    }

    /** Merges failed replies into [current], preserving the live composer text. */
    @Synchronized
    fun recoverPendingReplies(chatKey: String, current: String = get(chatKey)): String {
        val pending = recoverableReplies(chatKey)
        var merged = current
        pending.forEach { (attempt, text) ->
            merged = ShareText.intoDraft(merged, text)
            put(chatKey, merged)
            clearPendingReply(chatKey, attempt)
        }
        if (pending.isNotEmpty()) markRecoveredFollowUp(chatKey)
        return merged
    }

    /** Recovers orphaned active sends into a draft for manual review after a process restart. */
    @Synchronized
    fun recoverOrphanedReplies(chatKey: String, current: String = get(chatKey)): String {
        val pending = orphanedReplies(chatKey)
        var merged = current
        pending.forEach { (attempt, text) ->
            merged = ShareText.intoDraft(merged, text)
            put(chatKey, merged)
            clearPendingReply(chatKey, attempt)
        }
        if (pending.isNotEmpty()) markRecoveredFollowUp(chatKey)
        return merged
    }

    companion object {
        /** An agent's chat: one draft per pane on each machine. */
        fun agent(machineId: String, paneId: String) = "agent/$machineId/$paneId"

        /** The work board's Coordinator chat on a machine; on Shepherdr 3, one per space. */
        fun coordinator(machineId: String, space: String? = null) = "coordinator/$machineId" + (space?.let { "/$it" } ?: "")

        /** A Shepherdr 3 task's own chat, to its agent: one draft per task on each machine. */
        fun task(machineId: String, task: String) = "task/$machineId/$task"

        /**
         * The draft once [sent] has gone: empty, or what was typed on after it while it was on its
         * way (the box stays open while a message is sent). A draft edited in what was sent is kept whole.
         */
        fun afterSend(draft: String, sent: String): String = when {
            draft == sent -> ""
            draft.startsWith(sent) -> draft.removePrefix(sent).trimStart()
            else -> draft
        }
    }
}
