package com.supernatural.bwriter.web

import com.supernatural.bwriter.crypto.Secp256k1
import com.supernatural.bwriter.crypto.Secp256k1SelfTest
import com.supernatural.bwriter.crypto.hexToBytes
import com.supernatural.bwriter.crypto.toHex

/**
 * The author's key vault, bound to the signed-in Gmail account as a
 * requirement: a key is created or imported only inside that sign-in,
 * the sealed record is stored under the account's email, and the key's
 * address is registered to the account. The sealed form is the Android
 * backup format itself (PBKDF2-HMAC-SHA256, 200,000 iterations,
 * AES-256-GCM over the 32-byte scalar), so one format serves both apps.
 */
object KeyVault {

  private fun storeKey(email: String): String =
    "bwriter.vault." + email.lowercase().trim()

  /** The sealed record stored for this account, or null when none — or when the read itself failed; see sealedUnreadable. */
  fun sealed(email: String): String? =
    vaultStored(storeKey(email))?.ifBlank { null }

  /**
   * Whether the sealed record could not be read at all — storage
   * refused the read — so the screen must not treat it as "no key":
   * a key may still be on this device.
   */
  fun sealedUnreadable(email: String): Boolean =
    vaultStored(storeKey(email)) == null

  /** The address carried in the sealed record, readable while locked. */
  fun storedAddress(email: String): String {
    val record = sealed(email) ?: return ""
    return jsonStringField(record, "address")
  }

  /**
   * Creates a fresh key for the account, seals it under the passphrase,
   * stores it, and registers the binding. Delivers the address, or ""
   * when anything failed — including the arithmetic self-test. The
   * second answer says whether the sealed record failed to land in
   * storage, so the screen can name that failure instead of blaming
   * the passphrase.
   */
  fun create(email: String, passphrase: String, onDone: (String, Boolean) -> Unit) {
    if (passphrase.length < 8 || !Secp256k1SelfTest.run()) {
      onDone("", false)
      return
    }
    val scalar = Secp256k1.generatePrivateKey {
      secureRandomHex().hexToBytes() ?: ByteArray(0)
    }
    val address = Secp256k1.addressFromPrivateKey(scalar)
    sealKey(passphrase, scalar.toHex(), address) { json ->
      if (json.isBlank()) {
        onDone("", false)
      } else if (!vaultStore(storeKey(email), json)) {
        // The sealed record never landed: report failure and register
        // nothing, so no address stands registered without its key.
        onDone("", true)
      } else {
        FirestoreBooks.registerAuthorKey(
          email, address, Secp256k1.publicKeyHex(scalar)
        )
        onDone(address, false)
      }
    }
  }

  /**
   * Imports an Android (or web) backup: opens it with the passphrase,
   * proves the scalar derives the backup's address — or, when the backup
   * carries none, proves it by a sign-and-verify probe, as Android does —
   * then stores the record under this account. Delivers the address.
   * The second answer says whether the sealed record failed to land
   * in storage, so the screen can name that failure instead of
   * blaming the backup or the passphrase.
   */
  fun import(email: String, backupJson: String, passphrase: String, onDone: (String, Boolean) -> Unit) {
    if (!Secp256k1SelfTest.run()) {
      onDone("", false)
      return
    }
    openKey(passphrase, backupJson) { scalarHex ->
      val scalar = scalarHex.hexToBytes()
      if (scalar == null || scalar.size != 32) {
        onDone("", false)
        return@openKey
      }
      val address = Secp256k1.addressFromPrivateKey(scalar)
      val expected = jsonStringField(backupJson, "address")
      val proven = if (expected.isNotBlank()) {
        expected == address
      } else {
        val probe = Secp256k1.sign(scalar, "bwriter-key-restore-check") {
          secureRandomHex().hexToBytes() ?: ByteArray(0)
        }
        probe.isNotBlank() &&
          Secp256k1.verify(Secp256k1.publicKeyHex(scalar), "bwriter-key-restore-check", probe)
      }
      if (!proven) {
        onDone("", false)
      } else if (!vaultStore(storeKey(email), backupJson)) {
        // The record never landed: report failure and register
        // nothing. The backup stays with the author, so a retry is safe.
        onDone("", true)
      } else {
        FirestoreBooks.registerAuthorKey(
          email, address, Secp256k1.publicKeyHex(scalar)
        )
        onDone(address, false)
      }
    }
  }

  /** Unlocks the stored key; delivers the scalar, or null when it cannot open. */
  fun unlock(email: String, passphrase: String, onDone: (ByteArray?) -> Unit) {
    val record = sealed(email)
    if (record == null) {
      onDone(null)
      return
    }
    openKey(passphrase, record) { scalarHex ->
      onDone(scalarHex.hexToBytes()?.takeIf { it.size == 32 })
    }
  }

  /** Signs with an unlocked scalar, drawing ephemeral keys from the browser. */
  fun sign(scalar: ByteArray, message: String): String =
    Secp256k1.sign(scalar, message) {
      secureRandomHex().hexToBytes() ?: ByteArray(0)
    }

  /**
   * Forgets the stored key on this device. The account keeps its books;
   * the key itself survives only in the author's backup. Answers
   * whether the removal landed, so a failed forget is reported
   * instead of claiming a key gone that is still on the device.
   */
  fun forget(email: String): Boolean {
    return vaultRemove(storeKey(email))
  }
}
