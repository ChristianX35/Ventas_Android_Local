package com.gyg.ventas

import com.google.mlkit.vision.text.Text
import kotlin.math.abs
import kotlin.math.tan

internal data class InvoiceDraft(
    val supplier: String, val amount: String, val rows: List<String>, val folio: String = ""
)

internal data class InvoiceLine(
    val text: String, val x: Float, val y: Float, val height: Float, val angle: Float = 0f, val width: Float = 0f
)

internal fun readInvoice(text: Text): InvoiceDraft {
    val lines = text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
        val box = line.boundingBox ?: return@mapNotNull null
        InvoiceLine(line.text.trim(), box.exactCenterX(), box.exactCenterY(), box.height().toFloat(), line.angle, box.width().toFloat())
    }
    return if (lines.isEmpty()) parseInvoice(text.text.lines()) else readInvoiceLines(lines)
}

internal fun readInvoiceLines(lines: List<InvoiceLine>): InvoiceDraft {
    // Project the centers onto a horizontal baseline before pairing a label with its right-hand amount.
    val angles = lines.filter { it.text.length >= 5 && abs(it.angle) < 20f }.map { it.angle }.sorted()
    val slope = tan(Math.toRadians((angles.getOrNull(angles.size / 2) ?: 0f).toDouble())).toFloat()
    val sorted = lines.filter { it.text.isNotBlank() }.map { it.copy(y = it.y - it.x * slope) }.sortedBy { it.y }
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
    return parseInvoice(rows, header)
}
