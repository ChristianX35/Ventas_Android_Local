package com.gyg.ventas

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gyg.ventas.data.Delivery
import com.gyg.ventas.data.Product
import com.gyg.ventas.data.Supplier
import com.gyg.ventas.data.invoiceFolio
import com.gyg.ventas.data.supplierKey
import kotlinx.coroutines.CoroutineScope
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

internal val businessZone: ZoneId = ZoneId.of("America/Santiago")

// Keep drafts in memory across configuration changes. Never put receipt text into saved state.
internal class StoreViewModel : ViewModel() {
    private var current: StoreSession? = null

    fun sessionFor(uid: String): StoreSession {
        val session = current
        if (session != null && session.uid == uid) return session
        return StoreSession(uid, viewModelScope).also { current = it }
    }

    fun reset() { current = null }
}

internal enum class MenuScreen { MONTHLY_REPORT, EXPENSES }

internal class StoreSession(val uid: String, val scope: CoroutineScope) {
    val tab = mutableStateOf(Tab.SALE)
    val menuScreen = mutableStateOf<MenuScreen?>(null)
    val selectedDate = mutableStateOf(LocalDate.now(businessZone).toString())
    val reportMonth = mutableStateOf(YearMonth.now(businessZone))
    val info = mutableStateOf("")
    val error = mutableStateOf("")
    val query = mutableStateOf("")
    val cart = mutableStateMapOf<String, Pair<Product, Long>>()
    val saleBusy = mutableStateOf(false)
    val expense = mutableStateOf<ExpenseForm?>(null)
    val camera = mutableStateOf(false)
}

internal fun matchSupplier(name: String, vendors: List<Supplier>): Supplier? {
    val key = supplierKey(name)
    return if (key.isEmpty()) null else vendors.singleOrNull { supplierKey(it.name) == key }
}

internal fun Product?.receiptWarning(formats: List<Product>, units: Long): String? = when {
    this == null || !active -> "Este producto ya no está disponible. Quítalo de la recepción."
    formats.any { item -> optionForBarcode(item.barcode)?.sameFormat(item) != true } ->
        "Cambió el formato de $name. Quítalo y vuelve a agregarlo."
    units <= 0L -> "Revisa la cantidad de $name."
    units > 10_000_000L - stock -> "El stock de $name superaría 10.000.000 de unidades."
    else -> null
}

internal class ExpenseForm {
    val invoice = mutableStateOf<InvoiceDraft?>(null)
    val description = mutableStateOf("")
    val amount = mutableStateOf("")
    val category = mutableStateOf("Compras")
    val fromTill = mutableStateOf(false)
    val vendor = mutableStateOf<Supplier?>(null)
    val supplierName = mutableStateOf("")
    val folio = mutableStateOf("")
    val receive = mutableStateOf(false)
    val quantities = mutableStateMapOf<String, String>()
    val formats = mutableStateMapOf<String, Product>()
    val saving = mutableStateOf(false)
    val error = mutableStateOf("")

    fun applyScan(draft: InvoiceDraft, vendors: List<Supplier>) {
        invoice.value = draft
        description.value = draft.supplier
        amount.value = draft.amount
        vendor.value = matchSupplier(draft.supplier, vendors)
        supplierName.value = draft.supplier
        folio.value = draft.folio
        error.value = ""
    }

    fun selectSupplier(item: Supplier?) {
        val name = item?.name.orEmpty()
        if (description.value.isBlank() || description.value == vendor.value?.name ||
            description.value == supplierName.value) description.value = name
        supplierName.value = name
        vendor.value = item
        error.value = ""
    }

    fun editSupplierName(input: String) {
        val name = input.take(100)
        if (description.value == supplierName.value && invoice.value != null) description.value = name
        supplierName.value = name
        error.value = ""
    }

    // A folio belongs to its supplier regardless of the expense category. Only
    // physical inventory receipts depend on the Compras category.
    fun delivery(vendors: List<Supplier>, received: Map<String, Long>): Delivery {
        val number = invoiceFolio(folio.value)
        require(invoice.value == null || number.isNotEmpty()) {
            "Escribe el folio impreso en la factura o vuelve a tomar la foto."
        }
        val supplier = vendor.value ?: if (number.isNotEmpty()) {
            val name = supplierName.value.trim()
            val key = supplierKey(name)
            require(key.isNotBlank() && name.length <= 100) { "Elige un proveedor o escribe su nombre." }
            val matches = vendors.filter { supplierKey(it.name) == key }
            require(matches.size <= 1) { "Hay varios proveedores con ese nombre. Elige uno de la lista." }
            matches.singleOrNull() ?: Supplier("", name, "")
        } else null
        val restocking = category.value == "Compras" && receive.value
        return Delivery(supplier, number, if (restocking) received else emptyMap(), fromTill.value,
            if (restocking) formats.values.toList() else emptyList())
    }
}
