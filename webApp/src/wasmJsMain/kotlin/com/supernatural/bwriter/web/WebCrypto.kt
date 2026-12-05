package com.supernatural.bwriter.web

import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.toJsString

// The browser side of the key vault: WebCrypto sealing in the Android
// backup format, secure randomness, and local storage for the sealed
// key. All values cross the boundary as strings, as everywhere here.

private fun cryptoSealKey(
  passphrase: JsString,
  scalarHex: JsString,
  address: JsString,
  callback: (JsString) -> Unit
): Unit =
  js("{ window.BwriterCrypto.sealKey(passphrase, scalarHex, address).then((j) => callback(j)).catch(() => callback('')); }")

private fun cryptoOpenKey(
  passphrase: JsString,
  json: JsString,
  callback: (JsString) -> Unit
): Unit =
  js("{ window.BwriterCrypto.openKey(passphrase, json).then((h) => callback(h)).catch(() => callback('')); }")

private fun randomHex32(): JsString =
  js("{ return window.BwriterRandom.hex32(); }")

// A shell older than the vault bridge — or one that failed to define
// it — leaves BwriterVaultStore undefined; answer '' instead of
// throwing, so a stale shell reports a failed write rather than
// dying on it.
private fun vaultStoreGet(key: JsString): JsString =
  js("{ return window.BwriterVaultStore ? window.BwriterVaultStore.get(key) : ''; }")

private fun vaultStoreSet(key: JsString, value: JsString): JsString =
  js("{ return window.BwriterVaultStore ? window.BwriterVaultStore.set(key, value) : ''; }")

private fun vaultStoreRemove(key: JsString): JsString =
  js("{ return window.BwriterVaultStore ? window.BwriterVaultStore.remove(key) : ''; }")

/** Thirty-two secure random bytes, as hex — the vault's randomness. */
fun secureRandomHex(): String = randomHex32().toString()

/** Seals a private scalar under a passphrase, in the backup format. */
fun sealKey(passphrase: String, scalarHex: String, address: String, onDone: (String) -> Unit) {
  cryptoSealKey(passphrase.toJsString(), scalarHex.toJsString(), address.toJsString()) { json ->
    onDone(json.toString())
  }
}

/** Opens a sealed key; delivers the scalar hex, or "" when it cannot open. */
fun openKey(passphrase: String, sealedJson: String, onDone: (String) -> Unit) {
  cryptoOpenKey(passphrase.toJsString(), sealedJson.toJsString()) { hex ->
    onDone(hex.toString())
  }
}

// A read the shell could not perform answers with a sentinel the
// store can never hold: every value the app writes is JSON text or
// digits, and orgJsonQuote escapes every control character, so no
// stored value can begin with a literal NUL. The shell returns the
// same sentinel in index.html; the two spellings must stay identical.
private const val READ_FAILED = "\u0000BWRITER-READ-FAILED"

/** Reads one sealed-vault record from local storage: the value, "" when absent, null when the read itself failed. A shell with no vault bridge at all answers "" (absent); the shell's own stale-shell check names that case. */
fun vaultStored(key: String): String? {
  val raw = vaultStoreGet(key.toJsString()).toString()
  return if (raw == READ_FAILED) null else raw
}

/**
 * Writes one sealed-vault record to local storage, and answers
 * whether it landed. A quota or disabled-storage failure used to
 * vanish silently here, so a draft or a sealed key could be
 * reported saved when it was not; the answer now travels with it.
 */
fun vaultStore(key: String, value: String): Boolean =
  vaultStoreSet(key.toJsString(), value.toJsString()).toString() == "1"

/** Removes one sealed-vault record from local storage; answers whether it landed. */
fun vaultRemove(key: String): Boolean =
  vaultStoreRemove(key.toJsString()).toString() == "1"
