package com.gyg.ventas

import com.gyg.ventas.data.Supplier
import org.junit.Assert.*
import org.junit.Test

class InvoiceReaderTest {
    @Test fun splitLabelsKeepTheFolioAndCurrencyOnDifferentRows() {
        val scan = parseInvoice(listOf("FOLIO", "925", "DISTRIBUIDORA CENTRAL", "Total a pagar", "$", "5.950"))
        assertEquals("925", scan.folio)
        assertEquals("DISTRIBUIDORA CENTRAL", scan.supplier)
        assertEquals("5950", scan.amount)
        assertEquals("925", parseInvoice(listOf("FACTURA ELECTRÓNICA N°", "925")).folio)
        assertEquals("", parseInvoice(listOf("Folio", "CLIENTE", "321")).folio)
    }

    @Test fun formattedClpDoesNotMultiplyByOneHundredOrLoseTheSign() {
        assertEquals(5950L, pesos("$5.950,00"))
        assertEquals(5950L, pesos("5 950"))
        assertNull(pesos("-5.950"))
        assertNull(pesos("5.950,50"))
        assertNull(pesos("12.345,678"))
        assertNull(pesos("5.950 / 6"))
    }

    @Test fun totalDoesNotIncludeTaxOrOtherRows() {
        val draft = parseInvoice(listOf("PANADERIA DEL SUR", "Factura electrónica", "N°883",
            "Subtotal 12.000", "I.V.A. 19% $ 2.280", "TOTAL $ 14.280", "Vuelto $ 720"))
        assertEquals("14280", draft.amount)
        assertEquals("PANADERIA DEL SUR", draft.supplier)
        assertEquals("883", draft.folio)
    }

    @Test fun readsAmountsFromChile() {
        listOf("TOTAL S 14.280", "TOTAL$14280", "Total a pagar: CLP 14 280",
            "Monto total $ 14.280,00", "TOTAL $ 14. 280", "TOTAL 14,280.00", "Total factura 14280 CLP")
            .forEach { assertEquals(it, "14280", parseInvoice(listOf(it)).amount) }
        assertEquals("47721", parseInvoice(listOf("Neto 40.102", "IVA 7.619", "TOTAL $", "47.721")).amount)
    }

    @Test fun avoidsGuessingWhenTotalsAreMissingOrConflicting() {
        listOf(emptyList(), listOf("TOTAL NETO 1800"), listOf("IVA TOTAL $ 100"),
            listOf("SUB TOTAL $ 14.280"), listOf("TOTAL", "RUT 12.345.678-9"), listOf("TOTAL 12/12/2026"),
            listOf("TOTAL 11.900", "TOTAL A PAGAR 14.280"), listOf("TOTAL 13.00O"),
            listOf("TOTAL $ 0"), listOf("TOTAL $ 12.80"), listOf("TOTAL -500"),
            listOf("TOTAL 3.500 4.500"), listOf("TOTAL 1.000.000.001"), listOf("TOTAL ITEMS 5"))
            .forEach { assertEquals(it.toString(), "", parseInvoice(it).amount) }
    }

    @Test fun doesNotConfuseOfficeOrRecipientWithSupplier() {
        val draft = parseInvoice(listOf("R.U.T.: XX.XXX.XXX-X", "FACTURA ELECTRÓNICA", "N° 561",
            "S..I. - SANTIAGO CENTRO", "LOGO", "RAZÓN SOCIAL DEL EMISOR", "Calle, Comuna",
            "Señor(es): Otro negocio SpA", "TOTAL $ 47.721"))
        assertEquals("", draft.supplier)
        assertEquals("561", draft.folio)
        assertEquals("47721", draft.amount)
    }

    @Test fun alignsSkewedColumnsAndJoinsSplitCompanyName() {
        val result = readInvoiceLines(listOf(
            InvoiceLine("R.U.T.: 11.111.111-1", 684f, 184f, 24f, -2f, 152f),
            InvoiceLine("RUT DE PRUEBA", 122f, 206f, 22f, -2f, 127f),
            InvoiceLine("FACTURA ELECTRONICA LTDA.", 314f, 200f, 26f, -2f, 245f),
            InvoiceLine("N°1420", 686f, 261f, 18f, -2f, 52f),
            InvoiceLine("Monto Total", 240f, 816f, 22f, -2f, 92f),
            InvoiceLine("$5.461.060", 786f, 797f, 21f, -2f, 85f)
        ))
        assertEquals("RUT DE PRUEBA FACTURA ELECTRONICA LTDA.", result.supplier)
        assertEquals("5461060", result.amount)
        assertEquals("1420", result.folio)
    }

    @Test fun onlyMatchesOneSupplierWhenSpellingIsUnambiguous() {
        val items = listOf(Supplier("1", "Panadería Pita", ""))
        assertEquals("1", matchSupplier("PANADERIA PITA", items)?.id)
        assertNull(matchSupplier("Pita", items))
        assertNull(matchSupplier("", items))
        assertNull(matchSupplier("PANADERIA PITA", items + Supplier("2", "Panaderia Pita", "")))
    }
    @Test fun ambiguousFolioPrefixNeedsTaxDocumentContext() {
        assertEquals("", parseInvoice(listOf("NP883", "Total 1000")).folio)
        val header = listOf("R.U.T.: 11.111.111-1", "FACTURA ELECTRÓNICA", "NP883")
        assertEquals("883", parseInvoice(header).folio)
        assertEquals("", parseInvoice(header + "N° 45").folio)
    }

    @Test fun uppercaseAccentsAndTotalsAreNotSupplierNames() {
        assertEquals("", parseInvoice(listOf("SEÑOR(ES) CLIENTE SPA", "TOTAL $ 42")).supplier)
        assertEquals("", parseInvoice(listOf("SUBTOTAL", "I.V.A.", "FOLIO 42", "TOTAL $ 42")).supplier)
        assertEquals("CAFÉ SUR", parseInvoice(listOf("RAZÓN SOCIAL DEL EMISOR: CAFÉ SUR", "TOTAL $ 42")).supplier)
        assertEquals("", parseInvoice(listOf("RAZON SOCIAL DEL EMISOR", "Calle, Comuna")).supplier)
        assertEquals("12", parseInvoice(listOf("FACTURA ELECTRÓNICA N° 12")).folio)
    }
}
