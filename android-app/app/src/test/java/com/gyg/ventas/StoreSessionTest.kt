package com.gyg.ventas

import com.gyg.ventas.data.Product
import com.gyg.ventas.data.ProductPresentation
import com.gyg.ventas.data.Supplier
import com.gyg.ventas.data.newSupplierId
import org.junit.Assert.*
import org.junit.Test

class StoreSessionTest {
    private val pack = ProductPresentation("Pack 6", "200", 6290, 6)
    private val product = Product("1", "Café en lata", "100", 1190, 38, presentations = listOf(pack))

    @Test fun cartAndScannedFieldsOnlySurviveInTheSameSession() {
        val model = StoreViewModel()
        val state = model.sessionFor("vendedor")
        state.cart[cartKey(product)] = product to 1L
        val form = ExpenseForm()
        state.expense.value = form
        form.applyScan(parseInvoice(listOf("CAFÉ SUR", "N° 883", "TOTAL $ 14.280")), listOf(Supplier("s", "Cafe Sur", "")))
        form.amount.value = "14300"
        assertEquals("14300", model.sessionFor("vendedor").expense.value?.amount?.value)
        assertEquals("s", form.vendor.value?.id)
        assertNull(model.sessionFor("otra cuenta").expense.value)
        assertTrue(model.sessionFor("otra cuenta").cart.isEmpty())
        model.reset()
        assertNotSame(state, model.sessionFor("vendedor"))
    }

    @Test fun retakeReplacesTheScanAndPreservesRestockingChoices() {
        val form = ExpenseForm()
        val vendor = Supplier("a", "Cafe Sur", "")
        form.applyScan(parseInvoice(listOf("CAFÉ SUR", "N° 883", "TOTAL $ 14.280")), listOf(vendor))
        form.receive.value = true
        form.fromTill.value = true
        form.formats["1"] = product
        form.quantities["1"] = "2"
        form.applyScan(parseInvoice(listOf("DISTRIBUIDORA SPA", "Folio 457", "IVA $ 2.280")), listOf(vendor))
        assertNull(form.vendor.value)
        assertEquals("457", form.folio.value)
        assertEquals("", form.amount.value)
        assertTrue(form.receive.value && form.fromTill.value)
        assertEquals("2", form.quantities["1"])
        assertEquals(product, form.formats["1"])
    }

    @Test fun searchIncludesPacksAndIgnoresAccents() {
        assertEquals(product, searchProducts(listOf(product), "cafe lata").single())
        val found = searchProducts(listOf(product), "200").single().optionForBarcode("200")!!
        assertEquals(6L, found.unitsPerSale)
        assertEquals(6290L, found.price)
        assertNotEquals(cartKey(product), cartKey(found))
    }

    @Test fun scannedInvoiceNeverDropsItsNumberForALateOrNewSupplier() {
        val form = ExpenseForm()
        form.applyScan(parseInvoice(listOf("COMERCIAL CCU S.A.", "Factura electrónica", "000031", "TOTAL 5200")), emptyList())
        val proposed = form.delivery(emptyList(), emptyMap())
        assertEquals("000031", proposed.folio)
        assertEquals("COMERCIAL CCU S.A.", proposed.supplier?.name)
        assertEquals("", proposed.supplier?.id)
        val legacy = Supplier("legacy", "CCU", "")
        assertEquals(legacy, form.delivery(listOf(legacy), emptyMap()).supplier)
        assertEquals(newSupplierId("C.C.U."), newSupplierId("COMERCIAL CCU S.A."))
        assertNotEquals(newSupplierId("CCU"), newSupplierId("Transportes CCU"))
    }

    @Test fun correctionsSurviveAChangeOfVendorAndCategory() {
        val form = ExpenseForm()
        val vendor = Supplier("v", "Empresa", "")
        form.applyScan(InvoiceDraft("Empresa", "3400", emptyList(), "100"), listOf(vendor))
        form.folio.value = " ab-099 "
        form.selectSupplier(null)
        assertThrows(IllegalArgumentException::class.java) { form.delivery(emptyList(), emptyMap()) }
        assertEquals(" ab-099 ", form.folio.value)
        val other = Supplier("v2", "Otra empresa", "")
        form.selectSupplier(other)
        form.category.value = "Servicios"
        form.receive.value = true
        val delivery = form.delivery(listOf(vendor, other), mapOf("1" to 4L))
        assertEquals("AB-099", delivery.folio)
        assertEquals(other, delivery.supplier)
        assertTrue(delivery.units.isEmpty())
        assertEquals(other.name, form.description.value)
    }

    @Test fun changingSupplierUpdatesSuggestedDescriptionButKeepsHandwrittenDetails() {
        val supplier = Supplier("v", "Empresa", "")
        val form = ExpenseForm()
        form.applyScan(InvoiceDraft("Empresa", "3400", emptyList(), "0012"), listOf(supplier))
        form.selectSupplier(null)
        form.editSupplierName("Corrección")
        assertEquals("Corrección", form.description.value)
        form.description.value = "Compra para julio"
        form.selectSupplier(supplier)
        form.selectSupplier(null)
        form.editSupplierName("Otra empresa")
        assertEquals("Compra para julio", form.description.value)
        form.category.value = "Servicios"
        assertEquals("0012", form.delivery(emptyList(), emptyMap()).folio)
    }

    @Test fun missingOrAmbiguousInvoiceMustBeReviewedButManualExpenseStillWorks() {
        val form = ExpenseForm()
        assertTrue(form.delivery(emptyList(), emptyMap()).folio.isEmpty())
        val vendors = listOf(Supplier("1", "CCU", ""), Supplier("2", "Comercial CCU", ""))
        form.applyScan(InvoiceDraft("COMERCIAL CCU S.A.", "3400", emptyList()), vendors)
        assertNull(form.vendor.value)
        form.folio.value = "123"
        assertThrows(IllegalArgumentException::class.java) { form.delivery(vendors, emptyMap()) }
        form.selectSupplier(vendors[1])
        assertEquals("123", form.delivery(vendors, emptyMap()).folio)
        listOf("", "   ", "12/33", "---", "3".repeat(33)).forEach { invalid ->
            form.folio.value = invalid
            assertThrows(IllegalArgumentException::class.java) { form.delivery(vendors, emptyMap()) }
        }
    }
}
