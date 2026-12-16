package com.supernatural.bwriter.data

object IllustrationUris {
    fun isOwnBook(authorEmail: String, userEmail: String): Boolean =
        authorEmail.isNotBlank() && userEmail.isNotBlank() && authorEmail.equals(userEmail, ignoreCase = true)

    fun isEmbedded(uriString: String): Boolean =
        uriString.startsWith("data:image/jpeg;base64,") ||
            uriString.startsWith("data:image/png;base64,") ||
            uriString.startsWith("data:image/webp;base64,")

    fun isLoadable(uriString: String, ownBook: Boolean): Boolean {
        if (ownBook) return true
        return uriString.startsWith("drawable:") || uriString.startsWith("content://") ||
            isEmbedded(uriString)
    }
}
