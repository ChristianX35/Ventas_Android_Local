package com.gyg.ventas

import com.google.mlkit.vision.text.Text
import kotlin.math.abs
import kotlin.math.tan

internal data class InvoiceDraft(
    val supplier: String, val amount: String, val rows: List<String>, val folio: String = ""
) {
    private val landmarks by lazy { rows.count { receiptLabel.containsMatchIn(it) } }

    internal fun readingScore(): Int = (if (amount.isNotBlank()) 10 else 0) +
        (if (folio.isNotBlank()) 10 else 0) + landmarks.coerceAtMost(6) +
        (if (supplier.isNotBlank()) 1 else 0)

    internal fun needsRotation() = folio.isBlank() && amount.isBlank()
}

private val receiptLabel = Regex("""\b(?:factura|folio|rut|total|iva|neto|subtotal|precio|emisi[oó]n)\b""", RegexOption.IGNORE_CASE)

internal data class InvoiceLine(
    val text: String, val x: Float, val y: Float, val height: Float, val angle: Float = 0f, val width: Float = 0f,
    val words: List<InvoiceLine> = emptyList()
)

internal fun readInvoice(text: Text): InvoiceDraft {
    val lines = text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
        val box = line.boundingBox ?: return@mapNotNull null
        val words = line.elements.mapNotNull word@{ element ->
            val b = element.boundingBox ?: return@word null
            InvoiceLine(element.text, b.exactCenterX(), b.exactCenterY(), b.height().toFloat(), width = b.width().toFloat())
        }
        // ML Kit returns upright boxes but may express the angle in the camera frame.
        val skew = (line.angle + 405f) % 90f - 45f
        InvoiceLine(line.text.trim(), box.exactCenterX(), box.exactCenterY(), box.height().toFloat(), skew, box.width().toFloat(), words)
    }
    if (lines.isEmpty()) return parseInvoice(text.text.lines())
    return bestInvoiceLayout(lines)
}

// The recognizer can read the letters even when the page is sideways. Reorient its
// coordinates before repeating OCR, which is much more expensive on older phones.
internal fun bestInvoiceLayout(lines: List<InvoiceLine>): InvoiceDraft {
    val longLines = lines.filter { it.text.length >= 4 && it.width > 0 }
    val sideways = longLines.count { it.height > it.width } > longLines.size / 2
    val upright = if (sideways) lines.map { it.rotated(3) } else lines
    val title = upright.firstOrNull { invoiceHeading.matches(it.text) ||
        it.text.equals("electrónica", true) || it.text.equals("electronica", true) }
    val summary = upright.firstOrNull { it.text.contains("subtotal", true) || it.text.contains("total factura", true) }
    // An upside-down page can contain an unrelated Nº in the customer or order
    // section. Orient the header before parsing, even if a partial reading exists.
    if (title != null && summary != null && abs(title.y - summary.y) > title.height * 3) {
        return readInvoiceLines(if (title.y < summary.y) upright else upright.map { it.rotated(2) })
    }
    val first = readInvoiceLines(upright)
    if (!first.needsRotation() && !sideways) return first
    val other = readInvoiceLines(upright.map { it.rotated(2) })
    return if (other.readingScore() > first.readingScore()) other else first
}

private fun InvoiceLine.rotated(turn: Int): InvoiceLine {
    val parts = words.map { it.rotated(turn) }
    return when (turn) {
        1 -> copy(x = -y, y = x, height = width, width = height, words = parts)
        2 -> copy(x = -x, y = -y, words = parts)
        else -> copy(x = y, y = -x, height = width, width = height, words = parts)
    }
}

internal fun readInvoiceLines(lines: List<InvoiceLine>): InvoiceDraft {
    // Project the centers onto a horizontal baseline before pairing a label with its right-hand amount.
    val angles = lines.filter { it.text.length >= 5 && abs(it.angle) < 20f }.map { it.angle }.sorted()
    val slope = tan(Math.toRadians((angles.getOrNull(angles.size / 2) ?: 0f).toDouble())).toFloat()
    val sorted = lines.filter { it.text.isNotBlank() }.map { line ->
        line.copy(y = line.y - line.x * slope, words = line.words.map { it.copy(y = it.y - it.x * slope) })
    }.sortedBy { it.y }
    val groups = mutableListOf<MutableList<InvoiceLine>>()
    for (line in sorted) {
        val anchor = groups.lastOrNull()?.first()
        if (anchor != null && abs(anchor.y - line.y) <= minOf(anchor.height, line.height) * .55f) {
            groups.last().add(line)
        } else groups.add(mutableListOf(line))
    }
    val ordered = groups.map { it.sortedBy(InvoiceLine::x) }
    val rows = ordered.map { group -> group.joinToString(" ") { it.text } }
    // Join adjacent words, but keep the issuer separate from the document box on the right.
    val header = mutableListOf<String>()
    for (group in ordered.take(16)) {
        var previous: InvoiceLine? = null
        for (part in group) {
            val gap = previous?.let { part.x - it.x - (part.width + it.width) / 2 }
            if (gap != null && gap in -part.height * .25f..part.height * 1.2f) {
                header[header.lastIndex] += " " + part.text
            } else header.add(part.text)
            previous = part
        }
    }
    return parseInvoice(rows, header, invoiceLayout(ordered))
}
