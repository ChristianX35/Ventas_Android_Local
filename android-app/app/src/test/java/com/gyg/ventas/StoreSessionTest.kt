package com.gyg.ventas

import com.gyg.ventas.data.Product
import com.gyg.ventas.data.ProductPresentation
import com.gyg.ventas.data.Supplier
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
}
