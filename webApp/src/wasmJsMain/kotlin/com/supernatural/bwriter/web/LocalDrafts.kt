package com.supernatural.bwriter.web

/**
 * Local drafts: the working copy of a book lives on the author's own
 * device until the author chooses to submit. Drafts are stored in the
 * browser's local storage through the same store the key vault uses,
 * keyed by account and birth id, as the book's payload text with a
 * companion saved-at stamp. Nothing here touches the network: editing
 * costs no cloud reads or writes, and BookSync runs only on Submit.
 */
object LocalDrafts {

  private fun key(email: String, birthId: String): String =
    "bwriter.draft." + email.lowercase().trim() + "." + birthId

  /** The stored draft for this book: payload text and when it was saved. */
  fun load(email: String, birthId: String): Pair<String, Long>? {
    if (birthId.isBlank()) return null
    val payload = vaultStored(key(email, birthId))
    if (payload.isBlank()) return null
    val savedAt = vaultStored(key(email, birthId) + ".at").toLongOrNull() ?: 0L
    return payload to savedAt
  }

  /** Persists the working copy on this device. */
  fun store(email: String, birthId: String, payload: String, savedAt: Long) {
    if (birthId.isBlank()) return
    vaultStore(key(email, birthId), payload)
    vaultStore(key(email, birthId) + ".at", savedAt.toString())
  }

  /** Drops the draft once its content has been submitted. */
  fun clear(email: String, birthId: String) {
    if (birthId.isBlank()) return
    vaultRemove(key(email, birthId))
    vaultRemove(key(email, birthId) + ".at")
  }
}
