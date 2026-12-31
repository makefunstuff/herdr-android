package com.makefunstuff.herdr.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * A chat's draft under [key] (see [com.makefunstuff.herdr.data.DraftStore]): read once when the
 * chat opens, written a moment after you stop typing and again when you leave the chat, so it is
 * there after navigation, rotation and an app restart.
 */
@Composable
fun rememberDraft(key: String): MutableState<String> {
    val store = LocalContainer.current.drafts
    val draft = remember(key) { mutableStateOf(store.get(key)) }
    /** What was last read from or written to the store: leaving the chat writes only what is newer. */
    val stored = remember(key) { arrayOf(draft.value) }
    // Recover only actual failed-send events, outside composition. An empty queue never
    // writes the persisted value back over text typed since the last debounce.
    LaunchedEffect(key) {
        if (store.recoverableReplies(key).isNotEmpty()) {
            val recovered = store.recoverPendingReplies(key)
            stored[0] = recovered
            draft.value = recovered
        }
    }
    LaunchedEffect(key) {
        store.pendingAdded.collect { k ->
            if (k == key) {
                val recovered = store.recoverPendingReplies(key)
                stored[0] = recovered
                draft.value = recovered
            }
        }
    }
    LaunchedEffect(key) {
        snapshotFlow { draft.value }.collectLatest { text ->
            // An emptied box (sent, or erased) is saved at once; typing is saved when it pauses.
            if (text.isNotEmpty()) delay(300)
            store.put(key, text)
            stored[0] = text
        }
    }
    // Something shared into this chat from outside while it is open: in the box at once.
    LaunchedEffect(key) {
        store.added.collect { k ->
            if (k == key) store.get(key).let { stored[0] = it; draft.value = it }
        }
    }
    DisposableEffect(key) { onDispose { if (draft.value != stored[0]) store.put(key, draft.value) } }
    return draft
}
