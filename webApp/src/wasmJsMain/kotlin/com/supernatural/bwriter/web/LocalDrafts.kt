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

  /**
   * The stored draft for this book: payload text and when it was saved.
   * Null when there is no draft — or when the read itself failed, so a
   * caller must not treat an unreadable draft as "no draft"; see
   * loadUnreadable. A missing saved-at stamp reads as 0, as before.
   */
  fun load(email: String, birthId: String): Pair<String, Long>? {
    if (birthId.isBlank()) return null
    val payload = vaultStored(key(email, birthId)) ?: return null
    if (payload.isBlank()) return null
    val savedAt = vaultStored(key(email, birthId) + ".at") ?: return null
    return payload to (savedAt.toLongOrNull() ?: 0L)
  }

  /**
   * Whether the stored draft for this book could not be read at all —
   * storage refused the read — so the editor must not treat it as
   * "no draft": a newer draft may still be on this device.
   */
  fun loadUnreadable(email: String, birthId: String): Boolean {
    if (birthId.isBlank()) return false
    return vaultStored(key(email, birthId)) == null ||
      vaultStored(key(email, birthId) + ".at") == null
  }

  /**
   * Persists the working copy on this device and indexes it.
   * Answers whether the draft actually landed: a failed write is
   * reported, never swallowed, so the editor can say so instead of
   * claiming a save that never happened. It also refuses when the
   * index cannot be read: rebuilding an index over drafts that
   * could not be read would drop them from the list. The index is
   * read before anything is written, so a refusal leaves the
   * stored draft untouched instead of partly landing it.
   */
  fun store(email: String, birthId: String, title: String, payload: String, savedAt: Long): Boolean {
    if (birthId.isBlank()) return false
    val entries = (readIndex(email) ?: return false).filter { it.birthId != birthId } +
      LocalDraft(birthId, title, savedAt)
    if (!vaultStore(key(email, birthId), payload)) return false
    if (!vaultStore(key(email, birthId) + ".at", savedAt.toString())) return false
    return writeIndex(email, entries)
  }

  /**
   * Drops the draft once its content has been submitted. Answers
   * whether the removal landed, so a failed clear is reported
   * instead of leaving a submitted book listed as a draft. An index
   * that cannot be read answers false too: it is read before
   * anything is removed, so a refused clear leaves the draft in
   * place instead of dropping it from the list.
   * Every removal is attempted even when an earlier one failed.
   */
  fun clear(email: String, birthId: String): Boolean {
    if (birthId.isBlank()) return false
    val entries = readIndex(email) ?: return false
    val payloadGone = vaultRemove(key(email, birthId))
    val stampGone = vaultRemove(key(email, birthId) + ".at")
    val indexGone = writeIndex(email, entries.filter { it.birthId != birthId })
    return payloadGone && stampGone && indexGone
  }

  /**
   * Every draft stored on this device for this account, newest first.
   * Index entries whose payload is gone (a half-cleared store) are
   * skipped, so the list never offers a draft that cannot open. A
   * draft whose payload or saved-at stamp refused the read is
   * skipped the same way, and indexReadFailed says so — the list
   * may be missing drafts that are still on this device.
   */
  fun index(email: String): List<LocalDraft> =
    readableIndex(email).first

  /** Whether the draft list could not be read whole — the index, a payload, or a saved-at stamp refused the read. */
  fun indexReadFailed(email: String): Boolean =
    readableIndex(email).second

  private fun readableIndex(email: String): Pair<List<LocalDraft>, Boolean> {
    val entries = readIndex(email) ?: return emptyList<LocalDraft>() to true
    var failed = false
    val kept = entries.filter { entry ->
      val payload = vaultStored(key(email, entry.birthId))
      val stamp = vaultStored(key(email, entry.birthId) + ".at")
      if (payload == null || stamp == null) {
        // Either half of the draft refused the read: the draft cannot
        // open, so it is not offered — and the list says so.
        failed = true
        false
      } else {
        payload.isNotBlank()
      }
    }.sortedByDescending { it.savedAt }
    return kept to failed
  }

  private fun readIndex(email: String): List<LocalDraft>? {
    // Null when the index itself could not be read.
    val text = vaultStored(indexKey(email)) ?: return null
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
