package com.gyg.ventas

import org.junit.Assert.assertEquals
import org.junit.Test

class InvoiceLayoutTest {
    private fun cell(text: String, x: Int, y: Int, width: Int = 48, height: Int = 12) =
        InvoiceLine(text, x.toFloat(), y.toFloat(), height.toFloat(), width = width.toFloat())

    // Fictional values. Emulate a landscape invoice, with the document number
    // on the right and amounts below, not after, the headings.
    private val header = listOf(
        cell("COMERCIAL CCU S.A.", 204, 22, 125),
        cell("R.U.T.: 11.111.111-1", 706, 22, 145),
        cell("FACTURA", 665, 48, 72), cell("ELECTRÓNICA", 760, 48, 108),
        cell("Casa Matriz", 187, 68, 100), cell("001234567", 712, 71, 85),
        cell("CLIENTE", 84, 100), cell("N° 999999", 717, 101, 100),
        cell("NUM. PED.", 308, 131), cell("555551234", 308, 152)
    )
    private val table = listOf(
        cell("SUBTOTAL", 64, 436), cell("ILA", 300, 435), cell("NETO", 520, 435),
        cell("IVA", 654, 436), cell("19%", 688, 436, 20),
        cell("TOTAL", 753, 435, 43), cell("FACTURA", 810, 435, 62),
        cell("10.000", 64, 456), cell("1.000", 300, 456), cell("10.000", 520, 456),
        cell("1.900", 670, 456), cell("12.900", 777, 456)
    )

    @Test fun readsOnlyTheInvoiceColumnAndBoxInFourOrientations() {
        var page = header + table
        repeat(4) {
            val d = bestInvoiceLayout(page.reversed())
            assertEquals("COMERCIAL CCU S.A.", d.supplier)
            assertEquals("001234567", d.folio)
            assertEquals("12900", d.amount)
            page = page.map { it.copy(x = -it.y, y = it.x, width = it.height, height = it.width) }
        }
    }

    @Test fun recognizesSmallPrintOnlyInASummaryTable() {
        listOf("TUTAL FACTURA", "IUIAL FACIURA", "IUIAL FACTURA").forEach { misread ->
            val summary = table.filterNot { it.text == "TOTAL" || it.text == "FACTURA" } +
                cell(misread, 783, 435, 100)
            assertEquals("12900", readInvoiceLines(header + summary).amount)
            assertEquals("", readInvoiceLines(listOf(cell(misread, 783, 435, 100), table.last())).amount)
        }
    }

    @Test fun doesNotUseTaxIfTotalIsMissingOrNumbersConflict() {
        assertEquals("", readInvoiceLines(header + table.dropLast(1)).amount)
        assertEquals("", readInvoiceLines(header + table + cell("TOTAL A PAGAR 18.000", 200, 525, 170)).amount)
        assertEquals("", readInvoiceLines(header.filterNot { it.text == "001234567" } + table).folio)
        assertEquals("", readInvoiceLines(header + cell("FOLIO 123", 245, 34, 82)).folio)
    }

    @Test fun headerOnlyAcceptsAnIsolatedNumberUnderItsOwnLabel() {
        assertEquals("000952", parseInvoice(listOf("FACTURA ELECTRÓNICA", "000952")).folio)
        assertEquals("000952", parseInvoice(listOf("Factura electronica 000952")).folio)
        assertEquals("", parseInvoice(listOf("FACTURA ELECTRONICA", "12/01/2026")).folio)
        assertEquals("", parseInvoice(listOf("FACTURA ELECTRONICA", "Pedido", "44552134")).folio)
        assertEquals("", readInvoiceLines(listOf(cell("FACTURA ELECTRONICA", 700, 55, 160),
            cell("123456789", 100, 70, 90))).folio)
    }

    @Test fun usesIndividualWordsWhenTheRecognizerMergesColumns() {
        val merged = cell("NETO IVA TOTAL FACTURA", 600, 435, 550)
            .copy(words = table.filter { it.y < 450 })
        val digits = cell("10.000 1.000 10.000 1.900 12.900", 490, 456, 787)
            .copy(words = table.filter { it.y > 450 })
        assertEquals("12900", readInvoiceLines(header + merged + digits).amount)
    }
}
