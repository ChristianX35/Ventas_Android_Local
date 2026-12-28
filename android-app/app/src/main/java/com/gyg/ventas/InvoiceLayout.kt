package com.gyg.ventas

import kotlin.math.abs

internal data class InvoiceLayout(val folios: Set<String>, val totals: Set<Long>)

// Match only a complete column heading. Small thermal print often confuses T/I and O/U.
private val totalColumn = Regex("""[TI][OU0][TI]A[L1]\s+FAC[TI]URA""", RegexOption.IGNORE_CASE)
private val otherColumn = Regex("""\b(?:SUB\s*TOTAL|NETO|IVA|IABA|ILA)\b""", RegexOption.IGNORE_CASE)
private val headerEnd = Regex("""^(?:cliente|receptor|se[ñn]or|detalle|c[oó]digo|cantidad)\b""", RegexOption.IGNORE_CASE)

private fun InvoiceLine.left() = x - width / 2
private fun InvoiceLine.right() = x + width / 2

private fun InvoiceLine.join(next: InvoiceLine): InvoiceLine? {
    val h = maxOf(height, next.height)
    if (next.left() - right() !in -h * .4f..h * 1.6f || abs(y - next.y) > h * .7f) return null
    return InvoiceLine("$text ${next.text}", (left() + next.right()) / 2, (y + next.y) / 2,
        h, width = next.right() - left())
}

// Use only the first row under the label, inside its column. A missing total must not
// turn the nearby tax amount, a later order number or a handwritten note into a result.
private fun valueBelow(label: InvoiceLine, cells: List<InvoiceLine>): String? {
    val halfWidth = maxOf(label.width * .53f, label.height * 1.5f)
    val column = cells.filter {
        val gap = it.y - label.y
        abs(it.x - label.x) <= halfWidth && gap >= minOf(label.height, it.height) * .65f &&
            gap <= maxOf(label.height, it.height) * 3.4f
    }
    val closest = column.minByOrNull { it.y } ?: return null
    val parts = column.filter { abs(it.y - closest.y) < minOf(it.height, closest.height) * .55f }
        .sortedBy { it.x }
    if (parts.zipWithNext().any { (a, b) -> b.left() - a.right() > maxOf(a.height, b.height) }) return null
    return parts.joinToString(" ") { it.text }.trim()
}

internal fun invoiceLayout(rows: List<List<InvoiceLine>>): InvoiceLayout {
    val folios = mutableSetOf<String>()
    val totals = mutableSetOf<Long>()
    val grid = rows.map { row ->
        row.flatMap { line -> line.words.ifEmpty { listOf(line) } }.sortedBy { it.x }
    }
    val cells = grid.flatten()
    val header = grid.take(18).takeWhile { row -> row.none { headerEnd.containsMatchIn(it.text) } }
    val top = header.flatten()
    for ((index, row) in grid.withIndex()) {
        for ((i, word) in row.withIndex()) {
            val pair = row.getOrNull(i + 1)?.let { word.join(it) }
            for (label in listOfNotNull(word, pair)) {
                if (index < header.size && invoiceHeading.matches(label.text)) {
                    val value = valueBelow(label, top) ?: continue
                    if (bareNumber.matches(value)) folios.add(value)
                }
                val exact = label.text.equals("TOTAL FACTURA", ignoreCase = true)
                val tableTotal = (totalColumn.matches(label.text) ||
                    label.text.equals("TOTAL", true) && i == row.lastIndex) && cells.any {
                    it.x < label.left() && abs(it.y - label.y) <= maxOf(it.height, label.height) * 1.6f &&
                        otherColumn.containsMatchIn(it.text)
                }
                if (exact || tableTotal) {
                    val value = valueBelow(label, cells) ?: continue
                    pesos(value)?.let(totals::add)
                }
            }
        }
    }
    return InvoiceLayout(folios, totals)
}
