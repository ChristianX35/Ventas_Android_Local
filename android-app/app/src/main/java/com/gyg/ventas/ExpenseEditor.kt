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
    val vendor by form.vendor
    val supplierName by form.supplierName
    var picking by remember { mutableStateOf(false) }
    var folio by form.folio
    var receive by form.receive
    val quantities = form.quantities
    val formats = form.formats
    val received = formats.values.groupBy { it.id }.mapValues { (_, entries) ->
        entries.sumOf {
            val count = quantities[cartKey(it)]?.toLongOrNull()?.takeIf { n -> n in 1L..10_000_000L } ?: 0L
            count * it.unitsPerSale
        }
    }
    val categories = listOf("Compras", "Servicios", "Transporte", "Mantención", "Otros")
    val buying = category == "Compras"
    val restocking = buying && receive

    val hasInvoice = invoice != null || folio.isNotBlank()
    val matched = vendor ?: matchSupplier(supplierName, vendors)
    var confirmSupplier by remember { mutableStateOf<String?>(null) }
    fun submit(confirmedName: String? = null) {
        if (saving) return
        val value = pesos(amount)
        val delivery = try {
            form.delivery(vendors, received)
        } catch (e: IllegalArgumentException) {
            error = e.message.orEmpty()
            return
        }
        val detail = description.trim().ifBlank { delivery.supplier?.name.orEmpty() }
        error = when {
            detail.isBlank() -> "Escribe el detalle o el proveedor."
            detail.length > 200 -> "El detalle admite hasta 200 caracteres."
            value == null -> "Usa pesos enteros entre $1 y $1.000.000.000."
            restocking && (quantities.isEmpty() || received.values.any { it !in 1L..10_000_000L } ||
                quantities.values.any { (it.toLongOrNull() ?: 0L) !in 1L..10_000_000L }) ->
                "Agrega productos y cantidades válidas."
            restocking -> received.firstNotNullOfOrNull { (id, units) ->
                products.find { it.id == id }.receiptWarning(formats.values.filter { it.id == id }, units)
            }.orEmpty()
            else -> ""
        }
        if (error.isNotEmpty() || value == null) return
        val newContact = delivery.supplier?.takeIf { it.id.isEmpty() }
        if (newContact != null && confirmedName != newContact.name) {
            confirmSupplier = newContact.name
            return
        }
        saving = true
        onSave(detail, value, category, if (invoice == null) "Manual" else "Factura (OCR)", delivery)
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
                    if (invoice == null) ExpenseDetail(description, !saving) { description = it; error = "" }
                    Box {
                        ChoiceField("Proveedor", vendor?.name ?: "Elegir del catálogo", !saving) { picking = true }
                        DropdownMenu(picking, { picking = false }) {
                            DropdownMenuItem(text = { Text(if (hasInvoice) "Escribir otro proveedor" else "Sin proveedor") },
                                onClick = { form.selectSupplier(null); picking = false })
                            vendors.forEach { item ->
                                DropdownMenuItem(text = { Text(item.name) }, onClick = {
                                    form.selectSupplier(item)
                                    picking = false
                                })
                            }
                            DropdownMenuItem(text = { Text("Administrar proveedores") }, onClick = { picking = false; manage() })
                        }
                    }
                    if (hasInvoice && vendor == null) {
                        OutlinedTextField(supplierName, form::editSupplierName,
                            label = { Text("Nombre del proveedor") }, singleLine = true, enabled = !saving,
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                            supportingText = { Text(when {
                                matched != null -> "Se vinculará con ${matched.name}."
                                supplierName.isBlank() -> "Elige uno del catálogo o escribe el nombre de la empresa."
                                else -> "Si es nuevo, podrás crearlo al guardar."
                            }) })
                    }
                    OutlinedTextField(folio, {
                        if (invoice == null && folio.isBlank() && supplierName.isBlank() && vendor == null) {
                            matchSupplier(description, vendors)?.let { form.selectSupplier(it) }
                        }
                        folio = it
                        error = ""
                    }, label = { Text(if (invoice != null) "Folio de factura" else "Folio de factura (opcional)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !saving,
                        isError = invoice != null && folio.isBlank(), shape = RoundedCornerShape(14.dp))
                    if (invoice != null && folio.isBlank()) Text(
                        "Escribe el número que aparece debajo de «Factura electrónica».",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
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
                    if (invoice != null) ExpenseDetail(description, !saving) { description = it; error = "" }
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
                            hasInvoice && total != null -> "Guardar factura · ${clp(total)}"
                            hasInvoice -> "Guardar factura"
                            total == null -> "Guardar gasto"
                            else -> "Guardar gasto · ${clp(total)}"
                        }, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
    confirmSupplier?.let { name ->
        AlertDialog(
            onDismissRequest = { confirmSupplier = null },
            title = { Text("¿Crear proveedor?") },
            text = { Text("Se añadirá «$name» al catálogo con la factura de folio ${folio.trim().uppercase()}. Si ya existe con otro nombre, elígelo en el catálogo.") },
            confirmButton = { Button(onClick = { confirmSupplier = null; submit(name) }) { Text("Crear y guardar") } },
            dismissButton = { TextButton(onClick = { confirmSupplier = null }) { Text("Revisar") } }
        )
    }
}

@Composable
private fun ExpenseDetail(description: String, enabled: Boolean, change: (String) -> Unit) {
    OutlinedTextField(description, change, enabled = enabled,
        modifier = Modifier.fillMaxWidth(), label = { Text("Detalle del gasto") },
        singleLine = true, shape = RoundedCornerShape(14.dp))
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
        }
        if (amount != null) Text(clp(amount), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        Text(when {
            invoice.rows.isEmpty() -> "No se distingue el texto. Repite la foto con luz uniforme o completa los datos."
            amount == null -> "No hay un total claro. Incluye el importe final o escríbelo abajo."
            invoice.folio.isBlank() -> "Falta el número de factura. Puedes completarlo abajo."
            else -> "Comprueba el proveedor, el folio y el total."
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
