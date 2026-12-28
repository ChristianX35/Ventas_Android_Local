package com.gyg.ventas

import com.gyg.ventas.data.Product
import java.text.NumberFormat
import java.util.Locale

private val money = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-CL")).apply { maximumFractionDigits = 0 }
internal fun clp(value: Long) = money.format(value)

internal fun cartKey(product: Product): String = "${product.id}|${product.barcode}"

internal fun searchProducts(products: List<Product>, query: String): List<Product> {
    fun normalize(value: String) = java.text.Normalizer.normalize(value.lowercase(), java.text.Normalizer.Form.NFD)
        .filter { it.isLetterOrDigit() }
    val terms = query.trim().split(' ').map(::normalize).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return products
    val code = query.trim()
    val alias = equivalentGtin(code)
    fun exact(item: Product) = item.optionForBarcode(code) != null ||
        (alias != null && item.optionForBarcode(alias) != null)
    return products.filter { item ->
        val index = normalize(item.name + " " + item.barcode + " " +
            item.presentations.joinToString(" ") { it.name + " " + it.barcode })
        exact(item) || terms.all { index.contains(it) }
    }.sortedByDescending { exact(it) }
}

internal typealias Cart = Map<String, Pair<Product, Long>>
internal typealias EditableCart = MutableMap<String, Pair<Product, Long>>

internal fun Cart.unitsOf(id: String) = values.sumOf { (item, count) ->
    if (item.id == id) item.unitsPerSale * count else 0L
}

internal fun Cart.amount() = values.sumOf { (item, count) -> item.price * count }
internal fun Cart.unitCount() = values.sumOf { (item, count) -> item.unitsPerSale * count }

internal fun Product.sameFormat(other: Product) = id == other.id && barcode == other.barcode &&
    active == other.active && name == other.name &&
    unitsPerSale == other.unitsPerSale && saleLabel == other.saleLabel

internal fun Product.sameOffer(other: Product) = sameFormat(other) && price == other.price

internal fun Product.stockAfterReceiving(selected: Product, quantity: Long): Long {
    val option = optionForBarcode(selected.barcode)
    check(option != null && option.sameFormat(selected)) { "El producto cambió. Vuelve a escanearlo antes de reponer." }
    require(quantity > 0L && option.unitsPerSale in 1..1_000L) { "Revisa la cantidad y las unidades del formato." }
    check(stock in 0..10_000_000L && quantity <= (10_000_000L - stock) / option.unitsPerSale) {
        "La cantidad supera el máximo permitido."
    }
    return stock + quantity * option.unitsPerSale
}

internal fun Product.formatName() = if (unitsPerSale > 1) "$saleLabel · $unitsPerSale un." else "Unidad"

internal data class SaleCapacity(val available: Long, val maximum: Long, val reason: String)

internal fun Cart.capacityFor(p: Product): SaleCapacity {
    val key = cartKey(p)
    val existing = this[key]
    val available = (p.stock - unitsOf(p.id)).coerceAtLeast(0L)
    val reason = when {
        !p.active -> "Producto retirado. Revisa el inventario."
        p.unitsPerSale !in 1L..1_000L || p.price !in 1L..100_000_000L -> "Revisa la presentación y el precio."
        existing != null && !existing.first.sameOffer(p) -> "El producto cambió. Revisa el carrito."
        existing == null && size >= 56 -> "Máximo 56 productos o formatos distintos por venta."
        (existing?.second ?: 0L) >= 10_000L -> "Máximo 10.000 por formato."
        p.stock == 0L -> "Producto agotado."
        available == 0L -> "Todas las unidades ya están en el carrito."
        available < p.unitsPerSale -> "Quedan $available un. y el pack necesita ${p.unitsPerSale}."
        amount() + p.price > 1_000_000_000L -> "La venta supera el monto permitido."
        else -> ""
    }
    val maximum = if (reason.isNotEmpty()) 0L else minOf(
        available / p.unitsPerSale, 10_000L - (existing?.second ?: 0L), (1_000_000_000L - amount()) / p.price
    )
    return SaleCapacity(available, maximum, reason)
}

// All additions, including scans and manual edits, use the same stock and amount limits.
internal fun EditableCart.change(p: Product, delta: Long): String? {
    val key = cartKey(p)
    val current = this[key]
    if (delta > 0) {
        val capacity = capacityFor(p)
        if (capacity.reason.isNotEmpty()) return capacity.reason
        if (delta > capacity.maximum) return "Puedes agregar hasta ${capacity.maximum} de esta presentación."
    } else if (current == null || !current.first.sameOffer(p) || delta == 0L) return null
    val next = (current?.second ?: 0L) + delta
    if (next <= 0) remove(key) else this[key] = p to next
    return null
}

internal data class CartRevision(val key: String, val original: Product, val replacement: Product?, val count: Long) {
    val message: String get() = when {
        replacement == null -> "Ya no está disponible. Se quitará del carrito."
        original.unitsPerSale != replacement.unitsPerSale ->
            "El formato cambió de ${original.unitsPerSale} a ${replacement.unitsPerSale} un. Vuelve a añadirlo."
        else -> "${original.formatName()} · ${clp(original.price)} → ${replacement.name} · ${replacement.formatName()} · ${clp(replacement.price)}"
    }

    fun applyTo(cart: EditableCart) {
        if (cart[key] != (original to count)) return
        if (replacement == null || replacement.unitsPerSale != original.unitsPerSale) cart.remove(key)
        else cart[key] = replacement to count
    }
}

/** A new catalog must never silently drop a line or change its price or format. */
internal fun Cart.revisions(catalog: List<Product>): List<CartRevision> {
    if (isEmpty()) return emptyList()
    val byId = catalog.associateBy { it.id }
    return mapNotNull { (key, line) ->
        val old = line.first
        val next = byId[old.id]?.takeIf { it.active }?.optionForBarcode(old.barcode)
        if (next != null && next.sameOffer(old)) null else CartRevision(key, old, next, line.second)
    }
}

internal fun EditableCart.updateStock(catalog: List<Product>) {
    if (isEmpty()) return
    val byId = catalog.associateBy { it.id }
    toMap().forEach { (key, line) ->
        val option = byId[line.first.id]?.optionForBarcode(line.first.barcode)
        if (option != null && line.first.sameOffer(option) && option != line.first) this[key] = option to line.second
    }
}
