package com.gyg.ventas

import com.gyg.ventas.data.Product
import com.gyg.ventas.data.ProductPresentation
import org.junit.Assert.*
import org.junit.Test

class CartLogicTest {
    private val six = ProductPresentation("Pack", "12345670", 6000, 6)
    private val lager = Product("lager", "Lager", "5901234123457", 1200, 8, presentations = listOf(six))
    private val pack = requireNotNull(lager.optionForBarcode(six.barcode))
    private val cart: EditableCart = mutableMapOf()

    @Test fun unitAndPackShareStockInBothDirections() {
        assertEquals(1L, cart.capacityFor(pack).maximum)
        assertNull(cart.change(pack, 1))
        assertEquals(2L, cart.capacityFor(lager).maximum)
        assertNotNull(cart.change(lager, 3))
        assertNull(cart.change(lager, 2))
        assertEquals(8400L, cart.amount())
        assertEquals(8L, cart.unitCount())
        assertNotNull(cart.change(pack, 1))
        assertNull(cart.change(pack, -1))
        assertEquals(2L, cart.unitCount())
        assertEquals(1L, cart.capacityFor(pack).maximum)
        assertNull(cart.change(lager, 1))
        assertNotNull(cart.change(pack, 1))
        assertEquals(3600L, cart.amount())
    }

    @Test fun cannotExceedAmountAndQuantityLimitsEvenWithHugeInput() {
        val item = lager.copy(price = 100_000_000L, stock = 100_000L)
        assertNotNull(cart.change(item, Long.MAX_VALUE))
        assertEquals(10L, cart.capacityFor(item).maximum)
        assertNull(cart.change(item, 10))
        assertNotNull(cart.change(item, 1))
        assertNull(cart.change(item, -10))
        val cheap = item.copy(price = 1)
        assertNull(cart.change(cheap, 10000L))
        assertNotNull(cart.change(cheap, 1))
        assertNull(cart.change(cheap, -1))
        assertEquals(1L, cart.capacityFor(cheap).maximum)
    }

    @Test fun accepts56FormatsAndAllowsEditingExistingOnes() {
        repeat(56) { assertNull(cart.change(lager.copy(id = it.toString()), 1)) }
        assertNotNull(cart.change(pack, 1))
        assertNull(cart.change(lager.copy(id = "1"), 1))
        assertEquals(57L, cart.unitCount())
    }

    @Test fun changesRequireReviewAndPreserveOriginalPrice() {
        cart.change(pack, 1)
        cart.change(lager, 2)
        val changed = lager.copy(price = 1100, stock = 7)
        cart.updateStock(listOf(changed))
        assertEquals(8400L, cart.amount())
        assertNotNull(cart.change(changed, 1))
        assertEquals(7L, cart.getValue(cartKey(pack)).first.stock)
        val notice = cart.revisions(listOf(changed)).single()
        assertEquals(2L, notice.count)
        notice.applyTo(cart)
        assertEquals(8200L, cart.amount())
        assertTrue(cart.revisions(listOf(changed)).isEmpty())
        assertNull(cart.change(changed, -1))
        assertEquals(7L, cart.unitsOf(changed.id))
    }

    @Test fun retirementAndRepackNeverRemoveUntilAccepted() {
        cart.change(pack, 1)
        cart.change(lager, 1)
        val changes = cart.revisions(listOf(lager.copy(presentations = listOf(six.copy(units = 12)))))
        assertEquals(7L, cart.unitCount())
        changes.single().applyTo(cart)
        assertEquals(1L, cart.unitCount())
        val removed = cart.revisions(listOf(lager.copy(active = false))).single()
        assertNull(removed.replacement)
        removed.applyTo(cart)
        assertTrue(cart.isEmpty())
    }

    @Test fun staleReviewCannotApplyToModifiedLine() {
        cart.change(lager, 1)
        val change = cart.revisions(emptyList()).single()
        cart.change(lager, 1)
        change.applyTo(cart)
        assertEquals(2L, cart.unitCount())
    }

    @Test fun undoOnlyLastAdditionWithoutLosingPriorUnits() {
        cart.change(lager, 1)
        cart.change(lager, 2)
        val last = ScanAddition(lager, 2, 3)
        assertTrue(last.canUndo(cart))
        cart.change(lager, -last.quantity)
        assertFalse(last.canUndo(cart))
        assertEquals(1L, cart.unitCount())
    }

    @Test fun validatedUpcAndEanAliasesResolveWithoutGuessing() {
        val upc = "036000291452"
        val ean = "0$upc"
        val product = lager.copy(barcode = upc)
        assertEquals(upc, equivalentGtin(ean))
        assertEquals(ean, equivalentGtin(upc))
        assertNull(equivalentGtin("036000291453"))
        assertNull(equivalentGtin(lager.barcode))
        val match = listOf(product).lookupLabel(ean)
        assertTrue(match.equivalent)
        assertEquals(product, match.item)
        val conflict = listOf(product, product.copy(id = "other", barcode = ean)).lookupLabel(upc)
        assertNull(conflict.item)
        assertNotNull(conflict.rejection(ScanUse.SALE, null, cart))
        val duplicate = listOf(product.copy(presentations = listOf(six.copy(barcode = ean)))).lookupLabel(upc)
        assertTrue(duplicate.ambiguous)
    }

    @Test fun decisionDependsOnScreenAndItemStatus() {
        val missing = listOf(lager).lookupLabel("unknown")
        assertNull(missing.rejection(ScanUse.INVENTORY, null, cart))
        assertNotNull(missing.rejection(ScanUse.SALE, null, cart))
        assertNotNull(missing.rejection(ScanUse.RECEIPT, null, cart))
        val retired = listOf(lager.copy(active = false)).lookupLabel(lager.barcode)
        assertNull(retired.rejection(ScanUse.INVENTORY, null, cart))
        assertNotNull(retired.rejection(ScanUse.SALE, null, cart))
        val match = listOf(lager).lookupLabel(six.barcode)
        assertEquals(pack, match.item)
        assertNull(match.rejection(ScanUse.PACK_CODE, lager.id, cart))
        assertNotNull(match.rejection(ScanUse.UNIT_CODE, lager.id, cart))
        assertNotNull(match.rejection(ScanUse.PACK_CODE, "other", cart))
        assertNull(match.rejection(ScanUse.SALE, null, cart))
        cart.change(lager, 3)
        assertNotNull(match.rejection(ScanUse.SALE, null, cart))
        assertNull(match.rejection(ScanUse.RECEIPT, null, cart))
    }

    @Test fun searchMatchesLeadingZeroButKeepsInternalNumbersDistinct() {
        val upc = lager.copy(barcode = "036000291452")
        assertEquals(listOf(upc), searchProducts(listOf(upc), "0036000291452"))
        assertTrue(searchProducts(listOf(upc), "0056000291452").isEmpty())
    }

    @Test fun receiptUsesCurrentFormatAndCurrentCapacity() {
        val items = listOf(lager, pack)
        assertNull(lager.copy(stock = 50).receiptWarning(items, 7))
        assertNull(lager.copy(price = 3000).receiptWarning(items, 7))
        assertNotNull(lager.copy(active = false).receiptWarning(items, 7))
        assertNotNull(lager.copy(stock = 9_999_994L).receiptWarning(items, 7))
        assertNotNull(lager.copy(presentations = listOf(six.copy(units = 4))).receiptWarning(items, 7))
        assertNotNull(lager.copy(presentations = emptyList()).receiptWarning(items, 7))
        assertNotNull(lager.receiptWarning(items, -1))
    }

    @Test fun continuousScanIgnoresPreviousLabelAndAlias() {
        val gate = BarcodeStability("036000291452")
        for (t in listOf(0L, 180L, 1200L, 1420L)) {
            assertNull(gate.observe(ScanResult("036000291452"), t))
            assertNull(gate.observe(ScanResult("0036000291452"), t + 5L))
        }
        assertNull(gate.observe(ScanResult(six.barcode), 1600L))
        assertEquals(six.barcode, gate.observe(ScanResult(six.barcode), 1790L))
    }

    @Test fun restockChecksCurrentFormatButAddsToLatestStock() {
        assertEquals(19L, lager.copy(stock = 7).stockAfterReceiving(pack, 2))
        assertEquals(11L, lager.copy(stock = 9).stockAfterReceiving(lager, 2))
        val retired = lager.copy(active = false, stock = 0)
        assertEquals(14L, retired.stockAfterReceiving(retired, 14))
        assertTrue(runCatching { retired.stockAfterReceiving(lager, 1) }.isFailure)
        assertTrue(runCatching { lager.copy(presentations = listOf(six.copy(units = 12))).stockAfterReceiving(pack, 1) }.isFailure)
        assertTrue(runCatching { lager.stockAfterReceiving(lager, Long.MAX_VALUE) }.isFailure)
        assertTrue(runCatching { lager.copy(stock = 9_999_999).stockAfterReceiving(pack, 1) }.isFailure)
    }
}
