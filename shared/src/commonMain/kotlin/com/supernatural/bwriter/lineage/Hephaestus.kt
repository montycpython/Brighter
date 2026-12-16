package com.supernatural.bwriter.lineage

/**
 * Hephaestus — entry 322 of the Lineage. The smith: the forge.
 *
 * Why this file exists: PDF export, packaging, and bundle export are
 * jobs with a lifecycle — queued, running, succeeded, failed,
 * cancelled — and the rules for moving between those states must be
 * identical on Android and web. This file defines the job description
 * and its state machine as pure values. It forges nothing itself:
 * platform code performs the work and reports events; this machine
 * decides whether each event is lawful. No placeholder output is ever
 * invented — a job succeeds only when the platform says the artifact
 * exists, and fails with the platform's stated reason.
 */
object Hephaestus {

    /** What the forge is being asked to make. */
    enum class ForgeJobKind {
        PDF_EXPORT,
        PACKAGE,
        EXPORT_BUNDLE
    }

    /** Where a job stands. SUCCEEDED and CANCELLED are terminal; FAILED may retry. */
    enum class ForgeState {
        QUEUED,
        RUNNING,
        SUCCEEDED,
        FAILED,
        CANCELLED
    }

    /** Events platform code reports as work proceeds. */
    enum class ForgeEvent {
        START,
        SUCCEED,
        FAIL,
        CANCEL,
        RETRY
    }

    /**
     * One forge job. [failureReason] is set only in FAILED and carries
     * the platform's own words; it is cleared on retry so a stale
     * reason never describes a fresh attempt.
     */
    data class ForgeJob(
        val id: String,
        val kind: ForgeJobKind,
        val bookBirthId: String,
        val state: ForgeState,
        val attempt: Int,
        val createdAtMs: Long,
        val updatedAtMs: Long,
        val failureReason: String?
    )

    /** Result of offering an event to the machine. */
    data class Transition(
        val job: ForgeJob,
        val accepted: Boolean,
        val reason: String
    )

    /** Attempts allowed before a failed job must be re-created by hand. */
    const val MAX_ATTEMPTS: Int = 3

    /** A new job, queued, first attempt, nothing forged yet. */
    fun newJob(
        id: String,
        kind: ForgeJobKind,
        bookBirthId: String,
        nowMs: Long
    ): ForgeJob {
        return ForgeJob(
            id = id,
            kind = kind,
            bookBirthId = bookBirthId,
            state = ForgeState.QUEUED,
            attempt = 1,
            createdAtMs = nowMs,
            updatedAtMs = nowMs,
            failureReason = null
        )
    }

    /** Whether [state] is terminal: succeeded or cancelled. FAILED is not
     * terminal while attempts remain, because RETRY leaves it. */
    fun isTerminal(state: ForgeState): Boolean {
        return when (state) {
            ForgeState.SUCCEEDED -> true
            ForgeState.FAILED -> false
            ForgeState.CANCELLED -> true
            ForgeState.QUEUED -> false
            ForgeState.RUNNING -> false
        }
    }

    /**
     * Offer [event] to [job]. Lawful moves:
     * QUEUED --START--> RUNNING; QUEUED --CANCEL--> CANCELLED;
     * RUNNING --SUCCEED--> SUCCEEDED; RUNNING --FAIL--> FAILED;
     * RUNNING --CANCEL--> CANCELLED;
     * FAILED --RETRY--> QUEUED, while attempts remain.
     * Every other pairing is refused and the job is returned unchanged,
     * so an out-of-order platform callback cannot corrupt the record.
     * [failureReason] is recorded only on FAIL; a blank reason is
     * replaced with an honest statement that none was given.
     */
    fun transition(
        job: ForgeJob,
        event: ForgeEvent,
        nowMs: Long,
        failureReason: String? = null
    ): Transition {
        val nextState: ForgeState? = when (job.state) {
            ForgeState.QUEUED -> when (event) {
                ForgeEvent.START -> ForgeState.RUNNING
                ForgeEvent.CANCEL -> ForgeState.CANCELLED
                ForgeEvent.SUCCEED -> null
                ForgeEvent.FAIL -> null
                ForgeEvent.RETRY -> null
            }
            ForgeState.RUNNING -> when (event) {
                ForgeEvent.SUCCEED -> ForgeState.SUCCEEDED
                ForgeEvent.FAIL -> ForgeState.FAILED
                ForgeEvent.CANCEL -> ForgeState.CANCELLED
                ForgeEvent.START -> null
                ForgeEvent.RETRY -> null
            }
            ForgeState.FAILED -> when (event) {
                ForgeEvent.RETRY ->
                    if (job.attempt < MAX_ATTEMPTS) ForgeState.QUEUED else null
                ForgeEvent.START -> null
                ForgeEvent.SUCCEED -> null
                ForgeEvent.FAIL -> null
                ForgeEvent.CANCEL -> null
            }
            ForgeState.SUCCEEDED -> null
            ForgeState.CANCELLED -> null
        }
        if (nextState == null) {
            val why: String =
                if (job.state == ForgeState.FAILED && event == ForgeEvent.RETRY) {
                    "No attempts remain."
                } else {
                    "Event $event is not lawful from state ${job.state}."
                }
            return Transition(job = job, accepted = false, reason = why)
        }
        val nextAttempt: Int =
            if (event == ForgeEvent.RETRY) job.attempt + 1 else job.attempt
        val nextFailure: String? = when (event) {
            ForgeEvent.FAIL -> {
                val given: String = failureReason?.trim().orEmpty()
                if (given.isEmpty()) "Forge failed without a stated reason." else given
            }
            ForgeEvent.RETRY -> null
            ForgeEvent.START -> job.failureReason
            ForgeEvent.SUCCEED -> null
            ForgeEvent.CANCEL -> job.failureReason
        }
        val nextJob: ForgeJob = job.copy(
            state = nextState,
            attempt = nextAttempt,
            updatedAtMs = nowMs,
            failureReason = nextFailure
        )
        return Transition(
            job = nextJob,
            accepted = true,
            reason = "Moved ${job.state} to $nextState."
        )
    }
}
