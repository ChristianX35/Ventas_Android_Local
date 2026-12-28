package com.gyg.ventas

import com.gyg.ventas.data.Product

internal enum class ScanUse { SALE, INVENTORY, RECEIPT, UNIT_CODE, PACK_CODE, TRIAL }

internal data class ScanMatch(val item: Product?, val ambiguous: Boolean, val equivalent: Boolean = false)

// A UPC-A is sometimes returned by the camera as an EAN-13 with a leading zero.
// Only a validated GTIN may use this fallback, and never choose between two owners.
internal fun equivalentGtin(code: String): String? = when {
    validGtin(code, 12) -> "0$code"
    code.startsWith("0") && validGtin(code, 13) -> code.drop(1)
    else -> null
}

internal fun List<Product>.lookupLabel(code: String): ScanMatch {
    if (code.isBlank()) return ScanMatch(null, false)
    val alternative = equivalentGtin(code)
    val options = buildList {
        for (product in this@lookupLabel) {
            if (product.barcode == code || product.barcode == alternative) add(product)
            for (pack in product.presentations) {
                if (pack.barcode == code || pack.barcode == alternative) {
                    add(product.copy(barcode = pack.barcode, price = pack.price, unitsPerSale = pack.units,
                        saleLabel = pack.name))
                }
            }
        }
    }
    val match = options.singleOrNull()
    return ScanMatch(match, options.size > 1, match != null && match.barcode != code)
}

internal fun ScanMatch.rejection(use: ScanUse, editId: String?, cart: Cart): String? {
    if (ambiguous) return "El código identifica más de una presentación. Revisa los códigos en Inventario."
    if (use == ScanUse.UNIT_CODE || use == ScanUse.PACK_CODE) {
        if (item == null) return null
        if (item.id != editId) return "Este código ya pertenece a ${item.name}. Escanea otro."
        if ((use == ScanUse.UNIT_CODE) != (item.unitsPerSale == 1L))
            return "La unidad y el pack necesitan códigos distintos."
        return null
    }
    if (use == ScanUse.INVENTORY || use == ScanUse.TRIAL) return null
    if (item == null) return "No está en el inventario. Revisa el número o registra el producto en Inventario."
    if (!item.active) return "Producto retirado. Reactívalo en Inventario antes de continuar."
    if (item.unitsPerSale !in 1L..1_000L) return "Revisa las unidades de este formato en Inventario."
    if (use == ScanUse.SALE) return cart.capacityFor(item).reason.ifEmpty { null }
    return null
}

internal data class ScanAddition(val product: Product, val quantity: Long, val after: Long) {
    fun canUndo(cart: Cart): Boolean {
        val line = cart[cartKey(product)] ?: return false
        return line.second == after && line.first.sameOffer(product)
    }
}
