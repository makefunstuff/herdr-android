package com.makefunstuff.herdr.core.chat

import com.makefunstuff.herdr.core.api.AgentStatus
import com.makefunstuff.herdr.core.guard.Guarded
import kotlinx.coroutines.delay
import java.io.IOException

/**
 * What the agent chat and a notification's buttons send to an agent: keys, and words, through its
 * [AgentPort] (classic herdr's or herdr-core's).
 */
object AgentInput {
    /** A follow-up after a refusal: the denial went through, the message did not. */
    class DeniedButUndelivered(message: String) : IOException(message)
    /** Presses [keys] in the agent's pane ([named]: an agent herdr started itself). */
    suspend fun keys(api: AgentPort, paneId: String, keys: List<String>, named: Boolean) = api.keys(paneId, keys, named)

    /**
     * Sends [text]: as a prompt to a [named] agent at rest, typed with Enter into a [blocked] one (it
     * answers the question) or into a pane with no agent herdr knows.
     */
    suspend fun send(api: AgentPort, paneId: String, text: String, named: Boolean, blocked: Boolean) {
        if (!named || blocked) return api.type(paneId, text)
        // It became blocked between the snapshot and the send: answer the question instead.
        if (!api.prompt(paneId, text)) api.type(paneId, text)
    }

    /**
     * Sends [text] only as the next prompt, never typed into the screen: for words that must not
     * answer a menu (a follow-up recovered after a denial, a held message). While the agent asks
     * something, typed words and their Enter would pick whatever its menu has highlighted, so a
     * blocked agent gets nothing and [StillAsking] is thrown: the caller keeps the message.
     */
    suspend fun sendPromptOnly(api: AgentPort, paneId: String, text: String) {
        when (api.status(paneId)) {
            null -> throw IOException("The agent is gone. Your message is kept.")
            AgentStatus.Blocked -> throw StillAsking()
            else -> if (!api.prompt(paneId, text)) throw StillAsking()
        }
    }

    /** The agent asks something first: a message that is not an answer to it waits. */
    class StillAsking : IOException("The agent asks something first. Answer it, then send your message: it is kept.")

    /** The question on the agent's screen now, read again; null when it shows none. */
    suspend fun promptNow(api: AgentPort, paneId: String): BlockedPrompt? =
        BlockedPrompt.parse(api.read(paneId, lines = 80, visible = true))

    /**
     * Picks option [index] of [asked], once the agent's screen still shows that question with those
     * choices: an answer pressed on a question that changed in the meantime would go to another one.
     * The keys count from where the cursor is now. Throws [Changed] when it moved on.
     */
    suspend fun choose(api: AgentPort, paneId: String, asked: BlockedPrompt, index: Int, named: Boolean) {
        if (!asked.complete || asked.fullRequest) throw IOException("Open the full request in the terminal before answering.")
        if (asked.requiresExplicitReview(index)) throw IOException("Review this permission's scope in the terminal before answering.")
        val now = current(api, paneId, asked)
        keys(api, paneId, now.keysFor(index), named)
    }

    /** Ticks exactly [wanted] of a multiple choice and sends it, on the same question as [asked]. */
    suspend fun tick(api: AgentPort, paneId: String, asked: BlockedPrompt, wanted: Set<Int>, named: Boolean) {
        if (!asked.complete || asked.fullRequest) throw IOException("Open the full request in the terminal before answering.")
        if (wanted.any { asked.needsGuard(it) || asked.requiresExplicitReview(it) }) {
            throw IOException("Review every selected permission scope in the terminal before answering.")
        }
        val now = current(api, paneId, asked)
        keys(api, paneId, now.keysForTicks(wanted), named)
    }

    /** Your own words as the answer: the cursor to "Type something.", the words, Enter. */
    suspend fun typeAnswer(api: AgentPort, paneId: String, asked: BlockedPrompt, text: String, named: Boolean) {
        if (!asked.complete || asked.fullRequest) throw IOException("Open the full request in the terminal before answering.")
        val now = current(api, paneId, asked)
        val move = now.keysToType() ?: throw IOException("This question takes only its choices.")
        if (move.isNotEmpty()) keys(api, paneId, move, named)
        api.type(paneId, text)
    }

    /**
     * "No, and tell it what to do differently" with your words: picks that option on the same question,
     * waits for the agent to take its input again (up to [waitMs]), then sends [text] as the next prompt.
     */
    suspend fun refuseAndTell(api: AgentPort, paneId: String, asked: BlockedPrompt, index: Int, text: String, named: Boolean, waitMs: Long = 4_000) {
        choose(api, paneId, asked, index, named)
        // Once the denial keys went, every later failure is a partial result: the draft stays
        // and only the message needs recovery. Cancellation is never swallowed.
        try {
            var status: AgentStatus? = AgentStatus.Blocked
            val until = System.currentTimeMillis() + waitMs
            while (status == AgentStatus.Blocked && System.currentTimeMillis() < until) {
                delay(250)
                status = api.status(paneId)
            }
            // A null status means the agent is gone (its terminal is live but empty): never type
            // into it, and never send while it is still blocked.
            if (status == null) throw DeniedButUndelivered("The agent is gone. Look at it again before sending.")
            if (status == AgentStatus.Blocked) throw DeniedButUndelivered("The agent is waiting on something else. Look at it again before sending.")
            if (named && !api.prompt(paneId, text)) throw DeniedButUndelivered("The agent refused the message. Look at it again before sending.")
            if (!named) api.type(paneId, text)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw DeniedButUndelivered(e.message ?: "The message didn't go through")
        } catch (e: java.util.concurrent.CancellationException) {
            throw e
        } catch (e: DeniedButUndelivered) {
            throw e
        } catch (e: IOException) {
            throw DeniedButUndelivered(e.message ?: "The message didn't go through")
        }
    }

    private suspend fun current(api: AgentPort, paneId: String, asked: BlockedPrompt): BlockedPrompt {
        val now = promptNow(api, paneId)
        if (now == null || !asked.same(now)) throw Changed()
        return now
    }

    /** The question on screen is not the one answered any more. */
    class Changed : IOException("The question changed. Look at it again and answer.")

    /**
     * Picks option [index] ([label]) of [question], the one the person was shown: only while the
     * agent still waits and its screen, read again now, asks that same question with that option
     * there. A notification's button and a card's Yes and No both answer through this.
     */
    suspend fun choose(
        api: AgentPort,
        paneId: String,
        question: String,
        index: Int,
        label: String,
        details: List<String>,
        promptIdentity: String? = null,
        guard: String? = null,
        expectedSequence: Long? = null,
    ) {
        if (api.status(paneId) != AgentStatus.Blocked) throw IOException("It isn't waiting any more.")
        if (promptIdentity != null &&
            (expectedSequence == null || api.sequence(paneId) != expectedSequence)
        ) {
            throw IOException("The agent asked again. Open the chat to answer the new request.")
        }
        val prompt = promptNow(api, paneId)
        // The same question can ask about another command: what it shows of it ([details]) must match too
        // (a countdown in it, as Claude Code's auto mode writes, is left out of that).
        if (prompt == null || prompt.question != question ||
            prompt.details.map(BlockedPrompt::withoutCountdown) != details.map(BlockedPrompt::withoutCountdown) ||
            prompt.options.getOrNull(index)?.label != label ||
            (promptIdentity != null && prompt.identity() != promptIdentity) ||
            (promptIdentity != null && (!prompt.complete || prompt.fullRequest))
        ) {
            throw IOException("The question changed. Open the chat to answer it.")
        }
        if (prompt.requiresExplicitReview(index)) {
            throw IOException("Review this permission's scope in the terminal before answering.")
        }
        if (promptIdentity != null && prompt.needsGuard(index) && guard != Guarded.AlwaysAllow.key) {
            throw IOException("Fresh fingerprint confirmation is required for this permission.")
        }
        keys(api, paneId, prompt.keysFor(index), named = true)
    }
}
