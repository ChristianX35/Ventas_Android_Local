package com.gyg.ventas

import com.google.mlkit.vision.text.Text

internal data class InvoiceDraft(val supplier: String, val amount: String, val rows: List<String>)

internal fun readInvoice(text: Text): InvoiceDraft {
    // ML Kit can put right-aligned amounts in a separate text block.
    val lines = text.textBlocks.flatMap { it.lines }.sortedBy { it.boundingBox?.centerY() ?: 0 }
    val groups = mutableListOf<MutableList<Text.Line>>()
    for (line in lines) {
        val previous = groups.lastOrNull()?.firstOrNull()?.boundingBox
        val box = line.boundingBox
        if (previous != null && box != null &&
            kotlin.math.abs(previous.centerY() - box.centerY()) < minOf(previous.height(), box.height()) * .55)
            groups.last().add(line)
        else groups.add(mutableListOf(line))
    }
    val rows = groups.map { group ->
        group.sortedBy { it.boundingBox?.left }.joinToString(" ") { it.text.trim() }
    }.filter { it.isNotBlank() }
    val label = Regex("""(?i)\b(total\s+a\s+pagar|monto\s+total|total\s+factura|importe\s+total|total|a\s+pagar)\b""")
    val money = Regex("""(?<![\d.,/-])(?:\d{1,3}(?:[., ]\d{3})+|\d{1,10})(?:[.,]00)?(?![\d.,/-])""")
    val exclude = Regex("""(?i)\b(sub\s*total|neto|iva|descuento|vuelto|exento|rut|fecha|items|productos|unidades|ahorro)\b""")
    val totals = rows.mapIndexedNotNull { index, row ->
        val match = label.find(row) ?: return@mapIndexedNotNull null
        if (exclude.containsMatchIn(row)) return@mapIndexedNotNull null
        val tail = row.substring(match.range.last + 1)
        val value = if (tail.none(Char::isDigit)) rows.getOrNull(index + 1).orEmpty() else tail
        if (Regex("""(?i)[a-z%/-]""").containsMatchIn(value.replace("CLP","",true))) return@mapIndexedNotNull null
        val number = money.findAll(value).singleOrNull()?.value ?: return@mapIndexedNotNull null
        val amount = number.replace(Regex("""[.,]00$"""), "").filter(Char::isDigit).toLongOrNull()
            ?.takeIf { it in 1L..1_000_000_000L } ?: return@mapIndexedNotNull null
        match.value.contains(' ') to amount
    }
    val preferred = totals.filter { it.first }.ifEmpty { totals }
    val supplier = rows.take(10).map { it.split(Regex("""(?i)\b(r\.?u\.?t|factura|boleta)\b""")).first().trim() }
        .firstOrNull { it.length in 3..100 && it.count(Char::isLetter) >= 3 &&
            !Regex("""(?i)electr[oó]nica|s\.i\.i|fecha|direcci[oó]n|giro|cliente|total|tel[eé]fono""").containsMatchIn(it) }
    return InvoiceDraft(supplier.orEmpty(), preferred.map { it.second }.distinct().singleOrNull()?.toString().orEmpty(), rows)
}
