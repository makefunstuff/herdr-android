package com.makefunstuff.herdr.ui.health

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.makefunstuff.herdr.core.health.HealthClient
import com.makefunstuff.herdr.ui.common.LocalContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Takes a quick health look for every online, enabled host while [active] is true.
 * Keyed on the stable set of machine ids, not on full HostState snapshots, so a snapshot
 * update does not restart the loop. Each host is polled in its own child coroutine so one
 * slow host does not hold up the others. Cancellation is rethrown, never swallowed.
 */
@Composable
fun RememberHealthPolling(active: Boolean, machineIds: Set<String>) {
    val container = LocalContainer.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(active, machineIds) {
        if (!active) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            machineIds.forEach { id ->
                launch {
                    try {
                        while (true) {
                            val session = container.hosts.session(id)
                            val state = session?.state?.value
                            if (session != null && state?.online == true && state.machine.enabled) {
                                runCatching {
                                    val conn = session.awaitConnection()
                                    container.health.add(id, HealthClient { cmd, t -> conn.run(cmd, t) }.quick())
                                }.onFailure { e ->
                                    if (e is CancellationException) throw e
                                }
                            }
                            delay(30_000)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    }
                }
            }
        }
    }
}
