package com.supernatural.bwriter.lineage

/**
 * Hebe — entry 320 of the Lineage. Youth and cupbearer: renewal.
 *
 * Why this file exists: token/session refresh and old-draft archival are
 * policy decisions, not platform work. Keeping the policy here, as pure
 * functions over plain values, means Android and web reach the same
 * decision from the same facts, and the decision can be proved by
 * reading — no clock, no storage, no network is touched in this file.
 * Callers supply `nowMs`; callers perform whatever refresh or archival
 * the decision calls for.
 */
object Hebe {

    /** Outcome of asking whether a session token should be renewed. */
    enum class RefreshDecision {
        /** Token is comfortably valid; do nothing. */
        FRESH,

        /** Token is inside the skew window before expiry; refresh now. */
        REFRESH_DUE,

        /** Token expiry has passed; refresh is mandatory before use. */
        EXPIRED,

        /** No expiry is known, so freshness cannot be proved. */
        UNKNOWN_EXPIRY
    }

    /**
     * Decide renewal from the token's expiry.
     *
     * [skewMs] is how far before expiry renewal begins, absorbing clock
     * drift between device and issuer. A negative skew is treated as 0:
     * a caller error must not delay renewal past expiry.
     */
    fun refreshDecision(nowMs: Long, expiresAtMs: Long, skewMs: Long): RefreshDecision {
        if (expiresAtMs <= 0L) return RefreshDecision.UNKNOWN_EXPIRY
        val skew: Long = if (skewMs < 0L) 0L else skewMs
        if (nowMs >= expiresAtMs) return RefreshDecision.EXPIRED
        if (nowMs >= expiresAtMs - skew) return RefreshDecision.REFRESH_DUE
        return RefreshDecision.FRESH
    }

    /** Lifecycle state of a local draft, as the archival policy sees it. */
    enum class DraftState {
        /** Being written; not submitted. */
        ACTIVE,

        /** Submitted to the cloud; the submitted copy is authoritative. */
        SUBMITTED,

        /** Author set it aside explicitly. */
        ABANDONED
    }

    /** Outcome of asking what to do with an aging local draft. */
    enum class ArchivalDecision {
        /** Leave the draft exactly where it is. */
        KEEP,

        /** Old enough to surface to the author; never move it silently. */
        REVIEW,

        /** Eligible to move to cold storage; still never deleted here. */
        ARCHIVE
    }

    /** Days after which an untouched active draft is surfaced for review. */
    const val REVIEW_AFTER_DAYS: Long = 30L

    /** Days after which an untouched draft may move to cold storage. */
    const val ARCHIVE_AFTER_DAYS: Long = 90L

    private const val DAY_MS: Long = 86_400_000L

    /**
     * Decide archival from draft age and state.
     *
     * A submitted draft is never auto-archived: it is the author's local
     * witness of what was sent. An abandoned draft archives on the same
     * clock as an active one, because abandonment is a statement about
     * intent, not about age. A future [lastTouchedMs] (clock skew)
     * yields a negative age and keeps the draft — skew must never cause
     * a young draft to be moved.
     */
    fun archivalDecision(
        nowMs: Long,
        lastTouchedMs: Long,
        state: DraftState
    ): ArchivalDecision {
        if (state == DraftState.SUBMITTED) return ArchivalDecision.KEEP
        val ageMs: Long = nowMs - lastTouchedMs
        if (ageMs < REVIEW_AFTER_DAYS * DAY_MS) return ArchivalDecision.KEEP
        if (ageMs < ARCHIVE_AFTER_DAYS * DAY_MS) return ArchivalDecision.REVIEW
        return ArchivalDecision.ARCHIVE
    }
}
