package com.supernatural.bwriter.lineage

import com.supernatural.bwriter.model.WorkType

/**
 * Eileithyia — entry 321 of the Lineage. She who eases childbirth:
 * creation. A new book is brought into the world here.
 *
 * Why this file exists: the web Guided Session already walks an author
 * through seven steps judged from real book data. That logic belongs to
 * both platforms, so the step definitions, their completion tests, and
 * new-book validation live here as pure functions. This file creates
 * nothing and stores nothing; it says what a valid birth looks like and
 * where a book stands on the path. Callers build and persist the book.
 */
object Eileithyia {

    /** What an author declares at a book's birth. */
    data class BirthSpec(
        val title: String,
        val subtitle: String,
        val workType: WorkType
    )

    /** Validation outcome: every problem found, in plain language. */
    data class BirthValidation(val problems: List<String>) {
        val isValid: Boolean
            get() = problems.isEmpty()
    }

    const val TITLE_MAX_LENGTH: Int = 200
    const val SUBTITLE_MAX_LENGTH: Int = 300

    /**
     * Validate a birth declaration. Title is required because every
     * later surface — library, registry, guided path — keys off it.
     * Subtitle may be empty. Work type is an enum, so it cannot be
     * invalid; only free text needs checking.
     */
    fun validate(spec: BirthSpec): BirthValidation {
        val problems: MutableList<String> = mutableListOf()
        val title: String = spec.title.trim()
        if (title.isEmpty()) {
            problems.add("A title is required.")
        } else if (title.length > TITLE_MAX_LENGTH) {
            problems.add("Title is longer than $TITLE_MAX_LENGTH characters.")
        }
        if (spec.subtitle.trim().length > SUBTITLE_MAX_LENGTH) {
            problems.add("Subtitle is longer than $SUBTITLE_MAX_LENGTH characters.")
        }
        return BirthValidation(problems = problems.toList())
    }

    /**
     * The seven guided steps, in order. Thresholds match the live web
     * Guided Session exactly, so a book judged here is judged the same
     * there: title, first character, cast of three, one setting, three
     * titled chapters, draft past 500 words, ready past the 5,000-word
     * submission floor.
     */
    enum class GuidedStep(val label: String) {
        TITLE("Title"),
        FIRST_CHARACTER("First character"),
        BUILD_CAST("Build the cast"),
        BUILD_WORLD("Build the world"),
        OUTLINE_CHAPTERS("Outline the chapters"),
        DRAFT_BOOK("Draft the book"),
        READY_TO_SUBMIT("Ready to submit")
    }

    /** Real book facts the steps are judged from. Counts, never guesses. */
    data class GuidedFacts(
        val hasTitle: Boolean,
        val namedCharacters: Int,
        val namedSettings: Int,
        val titledChapters: Int,
        val wordCount: Int
    )

    const val CAST_TARGET: Int = 3
    const val CHAPTER_TARGET: Int = 3
    const val DRAFT_WORD_TARGET: Int = 500
    const val SUBMIT_WORD_FLOOR: Int = 5_000

    /** Whether one step is complete, judged only from [facts]. */
    fun isDone(step: GuidedStep, facts: GuidedFacts): Boolean {
        return when (step) {
            GuidedStep.TITLE -> facts.hasTitle
            GuidedStep.FIRST_CHARACTER -> facts.namedCharacters >= 1
            GuidedStep.BUILD_CAST -> facts.namedCharacters >= CAST_TARGET
            GuidedStep.BUILD_WORLD -> facts.namedSettings >= 1
            GuidedStep.OUTLINE_CHAPTERS -> facts.titledChapters >= CHAPTER_TARGET
            GuidedStep.DRAFT_BOOK -> facts.wordCount > DRAFT_WORD_TARGET
            GuidedStep.READY_TO_SUBMIT -> facts.wordCount > SUBMIT_WORD_FLOOR
        }
    }

    /** Steps complete, in path order. */
    fun completedSteps(facts: GuidedFacts): List<GuidedStep> {
        val done: List<GuidedStep> =
            GuidedStep.entries.filter { step: GuidedStep -> isDone(step, facts) }
        return done
    }

    /**
     * Where the author resumes: the first unfinished step, or null when
     * the whole path is complete. Resuming at the first gap, not the
     * last step reached, keeps the path honest when earlier work is
     * deleted after later work exists.
     */
    fun firstUnfinished(facts: GuidedFacts): GuidedStep? {
        for (step: GuidedStep in GuidedStep.entries) {
            if (!isDone(step, facts)) return step
        }
        return null
    }

    /** Fraction of the path complete, 0.0 to 1.0, for progress display. */
    fun progress(facts: GuidedFacts): Float {
        val doneCount: Int = completedSteps(facts).size
        val total: Int = GuidedStep.entries.size
        return doneCount.toFloat() / total.toFloat()
    }
}
