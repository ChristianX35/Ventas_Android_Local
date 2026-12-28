package com.gyg.ventas.data

import java.security.MessageDigest
import java.text.Normalizer

// Match the catalog, not a partial word in a description or the customer's name.
internal fun supplierKey(name: String): String {
    val key = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD)
        .filter { it.isLetterOrDigit() }
    return when (key) {
        "ccu", "ccusa", "comercialccu", "comercialccusa" -> "comercialccusa"
        else -> key
    }
}

// Concurrent first purchases from the same supplier must address the same document.
// Existing contacts retain their original IDs, including those created on older phones.
internal fun newSupplierId(name: String): String {
    val key = supplierKey(name)
    require(key.isNotEmpty() && name.trim().length <= 100) { "Revisa el nombre del proveedor." }
    val bytes = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
    return "p" + bytes.joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}

internal fun invoiceFolio(input: String): String {
    val folio = input.trim().uppercase()
    require(folio.isEmpty() || folio.matches(Regex("[A-Z0-9-]{1,32}")) && folio.any { it.isLetterOrDigit() }) {
        "Revisa el folio. Usa hasta 32 letras, números o guiones."
    }
    return folio
}
