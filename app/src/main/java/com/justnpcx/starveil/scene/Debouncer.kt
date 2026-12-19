package com.justnpcx.starveil.scene

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Wait until things stop changing, then do it once."
 *
 * A phone moving between cells fires several network callbacks in a row, and
 * a scene applied on each one would rebuild the tunnel for a single real change.
 * Each submission cancels the previous wait, so only the last one runs — with
 * the state as it is *then*, not as it was at the first event.
 *
 * Once an action has started it is left to finish. A rebuild takes the VPN
 * down and back up, and that is itself a network change that lands here: a
 * cancellation at that moment would abandon the rebuild between the teardown
 * and the start, leaving the UI saying connected with no tunnel behind it.
 * Events during a run are collapsed into one follow-up pass after it.
 */
internal class Debouncer(
    private val scope: CoroutineScope,
    private val windowMs: Long,
) {
    private val lock = Any()
    private var pending: Job? = null
    private var running: Job? = null
    private var rerun = false

    fun submit(action: suspend () -> Unit) {
        synchronized(lock) {
            pending?.cancel()
            pending = scope.launch {
                delay(windowMs)
                synchronized(lock) {
                    if (running?.isActive == true) {
                        rerun = true
                        return@launch
                    }
                }
                launchAction(action)
            }
        }
    }

    private fun launchAction(action: suspend () -> Unit) {
        lateinit var job: Job
        synchronized(lock) {
            job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    action()
                } finally {
                    var again = false
                    synchronized(lock) {
                        if (running === job) running = null
                        if (rerun) {
                            rerun = false
                            again = true
                        }
                    }
                    if (again) submit(action)
                }
            }
            running = job
        }
        job.start()
    }
}
