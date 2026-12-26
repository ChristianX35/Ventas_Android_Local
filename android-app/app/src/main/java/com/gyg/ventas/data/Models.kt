package com.gyg.ventas.data

data class ProductPresentation(
    val name: String = "",
    val barcode: String = "",
    val price: Long = 0,
    val units: Long = 1
)

data class Product(
    val id: String = "",
    val name: String = "",
    val barcode: String = "",
    val price: Long = 0,
    val stock: Long = 0,
    val minStock: Long = 0,
    val active: Boolean = true,
    val presentations: List<ProductPresentation> = emptyList(),
    // Runtime sale option. Inventory is always kept in base units.
    val unitsPerSale: Long = 1,
    val saleLabel: String = "Unidad", val cost: Long? = null
) {
    fun optionForBarcode(code: String): Product? {
        if (barcode == code) return copy(unitsPerSale = 1, saleLabel = "Unidad")
        val option = presentations.firstOrNull { it.barcode == code } ?: return null
        return copy(barcode = option.barcode, price = option.price, unitsPerSale = option.units, saleLabel = option.name)
    }
}

data class SaleLine(val productId: String, val name: String, val barcode: String, val unitPrice: Long, val quantity: Long, val unitsPerSale: Long = 1, val cost: Long? = null) {
    val total: Long get() = unitPrice * quantity
    val stockUnits: Long get() = quantity * unitsPerSale
}

data class Sale(val id: String, val dayKey: String, val total: Long, val lines: List<SaleLine>, val createdAtMillis: Long, val payment: String = "Sin clasificar")

data class Expense(val id: String, val dayKey: String, val description: String, val amount: Long, val category: String, val source: String, val createdAtMillis: Long, val supplier: String, val folio: String, val received: Map<String, Long>, val fromTill: Boolean)


data class Supplier(val id: String, val name: String, val phone: String)
data class Delivery(val supplier: Supplier?, val folio: String, val units: Map<String, Long>, val fromTill: Boolean, val formats: List<Product> = emptyList())
