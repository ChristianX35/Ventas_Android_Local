package com.gyg.ventas

// IGNORE_CASE includes Unicode accents on both Android and the JVM.
private fun invoicePattern(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

private val totalLabel = invoicePattern("""\b(?:total(?:\s+a\s+pagar|\s+factura|\s+clp)?|(?:monto|importe)\s+total|a\s+pagar)\b""")
private val notPayable = invoicePattern("""\b(sub\s*total|net[oa]|i\.?\s*v\.?\s*a|ila|iaba|descuentos?|vuelto|exent[oa]|rut|fecha|[íi]tems?|productos?|unidades|ahorro|impuestos?|cantidad|bultos|pagado|parcial|propina)\b""")
private val price = invoicePattern("""^\s*[:=]?\s*(?:CLP\s*)?(?:[$]|S(?=\s))?\s*(?:CLP\s*)?(\d{1,3}(?:\.\d{3})+|\d{1,3}(?:,\d{3})+|\d{1,3}(?: \d{3})+|\d{1,10})(?:[.,]00)?\s*(?:CLP)?\s*$""")
private val spacing = Regex("""[\s\u00a0\u202f]+""")
private val companyEnding = invoicePattern("""\b(?:ltda|s\.?\s*a|spa|e\.?i\.?r\.?l|limitada)\.?$""")
private val taxOrAddress = invoicePattern("""^(?:r\.?\s*u\.?\s*t\b|s[.ilj, ]{2,}\s*-|factura\b|boleta\b|electr[oó]nica|giro\b|logo\b|correo|e-?mail|tel[eé]fono|sucursal|direcci[oó]n|casa matriz|comuna|fono|fecha|c[oó]digo|total\b|www\.|timbre|monto\b|iva\b|n[eé]to\b|descripci[oó]n|raz[oó]n social del emisor$)""")
private val recipient = invoicePattern("""^(?:se[ñn]or|cliente|receptor|raz[oó]n social del receptor|documentos de referencia|detalle\b|cantidad\b|art[ií]culo\b)""")
private val invoiceNumber = invoicePattern("""^(?:(?:factura(?:\s+electr[oó]nica)?|folio)\s*[:#]?\s*)?(?:n\s*[º°o.]\s*[:.]?\s*|#\s*)([0-9]{1,12})$""")
private val misreadNumber = invoicePattern("""^NP\s*([0-9]{1,12})$""")
private val taxId = invoicePattern("""^r\.?\s*u\.?\s*t\b""")
private val electronicDocument = invoicePattern("""\belectr[oó]nica\b""")
internal val invoiceHeading = invoicePattern("""^factura\s+(?:exenta\s+)?electr[oó]nica\s*[:#]?$""")
private val inlineNumber = invoicePattern("""^factura\s+(?:exenta\s+)?electr[oó]nica\s*[:#]?\s+([0-9]{1,12})$""")
internal val bareNumber = Regex("""[0-9]{1,12}""")
private val ccuCompany = invoicePattern("""^comercial\s+c\.?\s*c\.?\s*u\.?(?:\s+s\.?\s*a\.?)?\s*$""")
private val onlyCurrency = invoicePattern("""[:=\s$]*(?:CLP)?[:=\s$]*""")
private val issuerLabel = invoicePattern("""^(?:proveedor|emisor|raz[oó]n social(?: del emisor)?)\s*:\s*""")
private val issuerAndRut = invoicePattern("""\s+r\.?\s*u\.?\s*t\.?\s*[:\d]""")
private val templateIssuer = invoicePattern("""^raz[oó]n social del emisor$""")
private val punctuationSpaces = Regex("""\s*([.,])\s*""")
private val explicitFolio = invoicePattern("""^folio\s*:?\s*([0-9]{1,12})$""")
private val separateFolioLabel = invoicePattern("""^(?:folio\s*[:#]?|(?:factura(?:\s+electr[oó]nica)?\s*)?n\s*[º°o.]\s*[:.]?)$""")

internal fun pesos(value: String): Long? {
    val normalized = value.replace(spacing, " ").replace(punctuationSpaces, "$1")
    val digits = price.matchEntire(normalized)?.groupValues?.get(1) ?: return null
    return digits.filter(Char::isDigit).toLongOrNull()?.takeIf { it in 1L..1_000_000_000L }
}

private fun issuer(lines: List<String>): String {
    val first = lines.take(12)
    if (first.any { ccuCompany.matches(it) }) return "COMERCIAL CCU S.A."
    if (first.any { it.equals("CCU", true) } && first.any { it.equals("COMERCIAL", true) })
        return "COMERCIAL CCU S.A."
    for (line in lines) {
        if (templateIssuer.matches(line)) return ""
        if (invoiceNumber.matches(line) || misreadNumber.matches(line) || explicitFolio.matches(line) ||
            separateFolioLabel.matches(line)) continue
        val name = line.replace(issuerLabel, "").split(issuerAndRut, limit = 2).first().trim()
        if (name.length !in 3..100 || name.count(Char::isLetter) < 3 || '@' in name) continue
        if (companyEnding.containsMatchIn(name)) return name
        if (taxOrAddress.containsMatchIn(name) || name.count(Char::isDigit) >= 3 || name.startsWith("XX.")) continue
        if (totalLabel.containsMatchIn(name) || notPayable.containsMatchIn(name) || name.contains(':')) continue
        return name
    }
    return ""
}

internal fun parseInvoice(
    source: List<String>,
    fragments: List<String> = source,
    layout: InvoiceLayout? = null
): InvoiceDraft {
    val rows = source.map { it.replace(spacing, " ").trim() }.filter { it.isNotBlank() }
    val header = fragments.map { it.trim() }.take(16).takeWhile { !recipient.containsMatchIn(it) }
    // A tilted Nº can be read as NP. Only consider this prefix in a tax document header.
    val taxDocument = header.any(taxId::containsMatchIn) && header.any(electronicDocument::containsMatchIn)
    val numbers = header.mapIndexedNotNull { index, line ->
        // Only plain text lacks coordinates. Never pair a number from another column.
        if (layout == null && invoiceHeading.matches(line)) {
            val below = header.getOrNull(index + 1).orEmpty()
            return@mapIndexedNotNull below.takeIf { bareNumber.matches(it) }
        }
        val candidate = if (separateFolioLabel.matches(line)) {
            val next = header.getOrNull(index + 1) ?: return@mapIndexedNotNull null
            "$line $next"
        } else line
        val label = invoiceNumber.matchEntire(candidate) ?: explicitFolio.matchEntire(candidate)
            ?: inlineNumber.matchEntire(candidate)
            ?: if (taxDocument) misreadNumber.matchEntire(candidate) else null
        label?.groupValues?.get(1)
    }
    val folio = (numbers + layout?.folios.orEmpty()).distinct().singleOrNull().orEmpty()

    val amounts = rows.mapIndexedNotNull { index, row ->
        val label = totalLabel.find(row) ?: return@mapIndexedNotNull null
        // Other columns can contain notes. Reject tax, subtotal and item-count labels.
        if (notPayable.containsMatchIn(row)) return@mapIndexedNotNull null
        val tail = row.substring(label.range.last + 1).trim()
        val value = if (onlyCurrency.matches(tail)) {
            val next = rows.getOrNull(index + 1).orEmpty()
            if (onlyCurrency.matches(next)) rows.getOrNull(index + 2).orEmpty() else next
        } else tail
        pesos(value)
    }
    val amount = (amounts + layout?.totals.orEmpty()).distinct().singleOrNull()
    return InvoiceDraft(issuer(header), amount?.toString().orEmpty(), rows, folio)
}
