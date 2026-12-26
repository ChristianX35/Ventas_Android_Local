package com.gyg.ventas

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gyg.ventas.data.Product
import com.gyg.ventas.data.Supplier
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

internal class ExpenseForm {
    val invoice = mutableStateOf<InvoiceDraft?>(null)
    val description = mutableStateOf("")
    val amount = mutableStateOf("")
    val category = mutableStateOf("Compras")
    val fromTill = mutableStateOf(false)
    val vendor = mutableStateOf<Supplier?>(null)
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
        folio.value = draft.folio
        error.value = ""
    }
}
