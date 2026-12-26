package com.gyg.ventas

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gyg.ventas.data.Delivery
import com.gyg.ventas.data.Product
import com.gyg.ventas.data.Supplier
import java.text.Normalizer

internal fun matchSupplier(name: String, vendors: List<Supplier>): Supplier? {
    fun key(value: String) = Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
        .filter { it.isLetterOrDigit() }
    val target = key(name)
    return if (target.isBlank()) null else vendors.singleOrNull { key(it.name) == target }
}

@Composable
internal fun ExpenseEditorDialog(
    products: List<Product>, vendors: List<Supplier>, manage: () -> Unit, scan: ((String) -> Unit) -> Unit,
    form: ExpenseForm, retry: () -> Unit, onDismiss: () -> Unit,
    onSave: (String, Long, String, String, Delivery) -> Unit
) {
    val invoice = form.invoice.value
    var description by form.description
    var amount by form.amount
    var category by form.category
    var expanded by remember { mutableStateOf(false) }
    var saving by form.saving
    var error by form.error
    var fromTill by form.fromTill
    var vendor by form.vendor
    var picking by remember { mutableStateOf(false) }
    var folio by form.folio
    var receive by form.receive
    val quantities = form.quantities
    val formats = form.formats
    val received = formats.values.groupBy { it.id }.mapValues { (_, entries) ->
        entries.sumOf { (quantities[cartKey(it)]?.toLongOrNull() ?: 0L) * it.unitsPerSale }
    }
    val categories = listOf("Compras", "Servicios", "Transporte", "Mantención", "Otros")
    val buying = category == "Compras"
    val restocking = buying && receive

    var confirmMissing by remember { mutableStateOf(false) }
    fun submit(confirmed: Boolean = false) {
        if (saving) return
        val value = pesos(amount)
        error = when {
            description.isBlank() -> "Escribe el detalle o el proveedor."
            description.length > 200 -> "El detalle admite hasta 200 caracteres."
            value == null -> "Usa pesos enteros entre $1 y $1.000.000.000."
            buying && vendor != null && folio.isNotBlank() &&
                !folio.trim().uppercase().matches(Regex("[A-Z0-9-]{1,32}")) -> "Revisa el folio de la factura."
            restocking && (quantities.isEmpty() || received.values.any { it !in 1L..10_000_000L } ||
                quantities.values.any { (it.toLongOrNull() ?: 0L) !in 1L..10_000_000L }) ->
                "Agrega productos y cantidades válidas."
            else -> ""
        }
        if (error.isNotEmpty() || value == null) return
        if (invoice != null && !confirmed && (!buying || vendor == null || folio.isBlank())) {
            confirmMissing = true
            return
        }
        val delivery = Delivery(
            supplier = vendor.takeIf { buying },
            folio = if (buying && vendor != null) folio else "",
            units = if (restocking) received else emptyMap(),
            fromTill = fromTill,
            formats = if (restocking) formats.values.toList() else emptyList()
        )
        saving = true
        onSave(description.trim(), value, category, if (invoice == null) "Manual" else "Factura (OCR)", delivery)
    }

    Dialog(onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = !saving, onClick = onDismiss) { Icon(Icons.Filled.Close, "Cancelar gasto") }
                    Text(if (invoice == null) "Registrar gasto" else "Revisar factura",
                        Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (invoice != null) InvoiceSuggestion(invoice, saving, retry)
                    OutlinedTextField(description, { description = it; error = "" }, enabled = !saving,
                        modifier = Modifier.fillMaxWidth(), label = { Text("Detalle o proveedor") },
                        singleLine = true, shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(amount, { amount = it; error = "" }, enabled = !saving,
                        modifier = Modifier.fillMaxWidth(), label = { Text("Monto en pesos (CLP)") },
                        prefix = { Text("$") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp))
                    Box {
                        ChoiceField("Categoría", category, !saving) { expanded = true }
                        DropdownMenu(expanded, { expanded = false }) {
                            categories.forEach { item ->
                                DropdownMenuItem(text = { Text(item) }, onClick = { category = item; expanded = false; error = "" })
                            }
                        }
                    }
                    if (buying) {
                        Box {
                            ChoiceField("Proveedor", vendor?.name ?: "Elegir proveedor", !saving) { picking = true }
                            DropdownMenu(picking, { picking = false }) {
                                DropdownMenuItem(text = { Text("Sin proveedor") }, onClick = {
                                    vendor = null
                                    picking = false
                                    folio = invoice?.folio.orEmpty()
                                })
                                vendors.forEach { item ->
                                    DropdownMenuItem(text = { Text(item.name) }, onClick = {
                                        if (description.isBlank() || description == vendor?.name) description = item.name
                                        vendor = item
                                        picking = false
                                        error = ""
                                    })
                                }
                                DropdownMenuItem(text = { Text("Administrar proveedores") }, onClick = { picking = false; manage() })
                            }
                        }
                        if (vendor != null) {
                            OutlinedTextField(folio, { folio = it; error = "" }, label = { Text("Folio de factura") },
                                singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !saving, shape = RoundedCornerShape(14.dp))
                            if (invoice != null && folio.isBlank()) Text(
                                "Sin folio no se pueden detectar facturas duplicadas.", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary)
                        } else if (!invoice?.folio.isNullOrBlank()) {
                            Text("Selecciona un proveedor para guardar el folio ${invoice.folio} y comprobar duplicados.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ExpenseToggle("Pagado con efectivo de caja", fromTill, !saving) { fromTill = it }
                    if (buying) {
                        ExpenseToggle("Sumar mercadería al inventario", receive, !saving) { receive = it; error = "" }
                        if (receive) ReceiptItems(products, scan, saving, quantities, formats, received) { error = it }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    if (error.isNotBlank()) Text(error, Modifier.padding(bottom = 8.dp),
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    Button(enabled = !saving, onClick = { submit() }, shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                        val total = pesos(amount)
                        Text(when {
                            saving -> "Guardando…"
                            total == null -> "Guardar gasto"
                            else -> "Guardar gasto · ${clp(total)}"
                        }, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    if (confirmMissing) AlertDialog(
        onDismissRequest = { confirmMissing = false },
        title = { Text("¿Guardar sin verificar duplicados?") },
        text = { Text("Para comprobar si la factura ya se registró, elige Compras, selecciona un proveedor y completa el folio. Si continúas, el gasto se guardará sin folio.") },
        confirmButton = { TextButton(onClick = { confirmMissing = false; submit(confirmed = true) }) {
            Text("Guardar sin folio")
        } },
        dismissButton = { Button(onClick = { confirmMissing = false }) { Text("Revisar datos") } }
    )
}

@Composable
private fun ChoiceField(label: String, value: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 15.dp, vertical = 8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
        }
        Icon(Icons.Filled.ArrowDropDown, null)
    }
}

@Composable
private fun ExpenseToggle(label: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Checkbox(checked, null, enabled = enabled)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun InvoiceSuggestion(invoice: InvoiceDraft, saving: Boolean, retry: () -> Unit) {
    var preview by remember(invoice) { mutableStateOf(false) }
    val amount = invoice.amount.toLongOrNull()
    val color = if (amount != null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
    Column(Modifier.fillMaxWidth().background(color, RoundedCornerShape(16.dp))
        .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (amount == null) "Revisa la lectura" else "Total sugerido", Modifier.weight(1f),
                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            if (invoice.folio.isNotBlank()) Surface(
                shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = .78f)
            ) {
                Text("Folio ${invoice.folio}", Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
        if (amount != null) Text(clp(amount), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        Text(when {
            invoice.rows.isEmpty() -> "No se distingue el texto. Repite la foto con luz uniforme o completa los datos."
            amount == null -> "No hay un total claro. Incluye el importe final o escríbelo abajo."
            invoice.supplier.isEmpty() -> "Verifica el monto y escribe el proveedor."
            else -> "Confirma los datos antes de guardar."
        }, style = MaterialTheme.typography.bodyMedium)
        FlowRow {
            TextButton(enabled = !saving, onClick = retry) { Text("Repetir foto") }
            if (invoice.rows.isNotEmpty()) TextButton(onClick = { preview = true }) { Text("Ver texto") }
        }
    }
    if (preview) AlertDialog(
        onDismissRequest = { preview = false },
        title = { Text("Texto leído") },
        text = { SelectionContainer { Text(invoice.rows.joinToString("\n"), Modifier.verticalScroll(rememberScrollState())) } },
        confirmButton = { TextButton(onClick = { preview = false }) { Text("Volver") } }
    )
}
