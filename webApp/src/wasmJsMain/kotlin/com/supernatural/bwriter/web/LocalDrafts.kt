package com.supernatural.bwriter.web

/**
 * Local drafts: the working copy of a book lives on the author's own
 * device until the author chooses to submit. Drafts are stored in the
 * browser's local storage through the same store the key vault uses,
 * keyed by account and birth id, as the book's payload text with a
 * companion saved-at stamp. Nothing here touches the network: editing
 * costs no cloud reads or writes, and BookSync runs only on Submit.
 *
 * A per-account index rides alongside the drafts — birth id, title
 * and saved-at for each one — so a draft can be found again from
 * My Books even when its book has never been submitted and so has
 * no cloud entry to open it from. Submitting a book clears its
 * draft and its index entry together.
 */

/** One locally drafted book, as the My Books list shows it. */
data class LocalDraft(
  val birthId: String,
  val title: String,
  val savedAt: Long
)

object LocalDrafts {

  private fun key(email: String, birthId: String): String =
    "bwriter.draft." + email.lowercase().trim() + "." + birthId

  private fun indexKey(email: String): String =
    "bwriter.draftindex." + email.lowercase().trim()

  /** The stored draft for this book: payload text and when it was saved. */
  fun load(email: String, birthId: String): Pair<String, Long>? {
    if (birthId.isBlank()) return null
    val payload = vaultStored(key(email, birthId))
    if (payload.isBlank()) return null
    val savedAt = vaultStored(key(email, birthId) + ".at").toLongOrNull() ?: 0L
    return payload to savedAt
  }

  /**
   * Persists the working copy on this device and indexes it.
   * Answers whether the draft actually landed: a failed write is
   * reported, never swallowed, so the editor can say so instead of
   * claiming a save that never happened.
   */
  fun store(email: String, birthId: String, title: String, payload: String, savedAt: Long): Boolean {
    if (birthId.isBlank()) return false
    if (!vaultStore(key(email, birthId), payload)) return false
    if (!vaultStore(key(email, birthId) + ".at", savedAt.toString())) return false
    val entries = readIndex(email).filter { it.birthId != birthId } +
      LocalDraft(birthId, title, savedAt)
    return writeIndex(email, entries)
  }

  /**
   * Drops the draft once its content has been submitted. Answers
   * whether the removal landed, so a failed clear is reported
   * instead of leaving a submitted book listed as a draft.
   * Every removal is attempted even when an earlier one failed.
   */
  fun clear(email: String, birthId: String): Boolean {
    if (birthId.isBlank()) return false
    val payloadGone = vaultRemove(key(email, birthId))
    val stampGone = vaultRemove(key(email, birthId) + ".at")
    val indexGone = writeIndex(email, readIndex(email).filter { it.birthId != birthId })
    return payloadGone && stampGone && indexGone
  }

  /**
   * Every draft stored on this device for this account, newest first.
   * Index entries whose payload is gone (a half-cleared store) are
   * skipped, so the list never offers a draft that cannot open.
   */
  fun index(email: String): List<LocalDraft> =
    readIndex(email)
      .filter { load(email, it.birthId) != null }
      .sortedByDescending { it.savedAt }

  private fun readIndex(email: String): List<LocalDraft> {
    val text = vaultStored(indexKey(email))
    if (text.isBlank()) return emptyList()
    val entries = ArrayList<LocalDraft>()
    var i = 0
    while (i < text.length) {
      if (text[i] == '{') {
        val end = jsonObjectEnd(text, i)
        if (end < 0) break
        val obj = text.substring(i, end + 1)
        val birthId = jsonStringField(obj, "birthId")
        if (birthId.isNotBlank()) {
          entries.add(
            LocalDraft(
              birthId = birthId,
              title = jsonStringField(obj, "title"),
              savedAt = jsonLongField(obj, "savedAt")
            )
          )
        }
        i = end + 1
      } else {
        i++
      }
    }
    return entries
  }

  private fun writeIndex(email: String, entries: List<LocalDraft>): Boolean {
    if (entries.isEmpty()) {
      return vaultRemove(indexKey(email))
    }
    val sb = StringBuilder()
    sb.append('[')
    entries.forEachIndexed { i, entry ->
      if (i > 0) sb.append(',')
      sb.append("{\"birthId\":")
      sb.append(orgJsonQuote(entry.birthId))
      sb.append(",\"title\":")
      sb.append(orgJsonQuote(entry.title))
      sb.append(",\"savedAt\":")
      sb.append(entry.savedAt)
      sb.append('}')
    }
    sb.append(']')
    return vaultStore(indexKey(email), sb.toString())
  }
}
