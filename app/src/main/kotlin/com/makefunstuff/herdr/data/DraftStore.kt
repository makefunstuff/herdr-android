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

    fun get(key: String): String = prefs.getString(key, null).orEmpty()

    private val _added = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** The keys of drafts something was added to from outside their chat ([add]), so an open chat shows it. */
    val added: SharedFlow<String> = _added.asSharedFlow()
    private val _pendingAdded = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** A failed denial reply became recoverable; active sends never emit this. */
    val pendingAdded: SharedFlow<String> = _pendingAdded.asSharedFlow()

    fun put(key: String, text: String) {
        if (text == get(key)) return
        prefs.edit().apply { if (text.isEmpty()) remove(key) else putString(key, text) }.apply()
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

    /** Clears only [attempt], leaving other failed messages queued. */
    @Synchronized
    fun clearPendingReply(chatKey: String, attempt: String) {
        put(pendingKey(chatKey, attempt), "")
        val queueKey = pendingQueueKey(chatKey)
        val remaining = get(queueKey).lines().filter { it.isNotBlank() &&
            it != attempt && it != "active:$attempt" && it != "failed:$attempt" }
        put(queueKey, remaining.joinToString("\n"))
    }

    /** Merges every failed reply once, in order, without replacing edits already in the draft. */
    @Synchronized
    fun recoverPendingReplies(chatKey: String): String {
        val pending = recoverableReplies(chatKey)
        pending.forEach { (attempt, text) ->
            put(chatKey, ShareText.intoDraft(get(chatKey), text))
            clearPendingReply(chatKey, attempt)
        }
        if (pending.isNotEmpty()) _added.tryEmit(chatKey)
        return get(chatKey)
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
