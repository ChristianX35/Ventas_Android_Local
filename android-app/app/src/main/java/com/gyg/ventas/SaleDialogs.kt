package com.gyg.ventas

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gyg.ventas.data.Product

@Composable
internal fun QuantityPicker(value: String, maximum: Long, update: (String) -> Unit) {
    val number = value.toLongOrNull() ?: 0L
    var selection by remember { mutableStateOf(TextRange(value.length)) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun done() {
        focus.clearFocus(force = true)
        keyboard?.hide()
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
        FilledTonalIconButton(onClick = { done(); update((number - 1).toString()) }, enabled = number > 1,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Restar uno" }) {
            Text("−", style = MaterialTheme.typography.headlineMedium)
        }
        OutlinedTextField(TextFieldValue(value, selection), {
            if (it.text.all { c -> c in '0'..'9' }) {
                selection = it.selection
                update(it.text)
            }
        }, modifier = Modifier.widthIn(max = 124.dp).weight(1f, fill = false)
            .onFocusChanged { if (it.isFocused) selection = TextRange(0, value.length) },
            singleLine = true, label = { Text("Cantidad") }, isError = number !in 1..maximum,
            textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { done() }),
            shape = RoundedCornerShape(14.dp))
        FilledTonalIconButton(onClick = { done(); update((number + 1).toString()) }, enabled = number < maximum,
            modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Add, "Sumar uno") }
    }
    if (maximum < 1L) Text("No quedan unidades para esta presentación.", color = MaterialTheme.colorScheme.error)
    else if (number !in 1..maximum) Text(if (maximum == 1L) "Solo puedes agregar una unidad de este formato."
        else "Ingresa una cantidad entre 1 y $maximum.", color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun EditCartLine(item: Product, cart: Cart, close: () -> Unit, change: (Long) -> Unit) {
    val key = cartKey(item)
    val count = cart[key]?.second ?: return
    val available = (cart - key).capacityFor(item)
    var text by remember(key, count) { mutableStateOf(count.toString()) }
    val quantity = text.toLongOrNull() ?: 0L
    val valid = quantity in 1..available.maximum
    AlertDialog(onDismissRequest = close, title = { Text(item.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${item.formatName()}  ·  ${clp(item.price)}")
                QuantityPicker(text, available.maximum) { text = it }
                if (valid) Text("${quantity * item.unitsPerSale} un.  ·  ${clp(item.price * quantity)}",
                    style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                TextButton(onClick = { change(-count) }) { Text("Quitar del carrito", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { Button(onClick = { change(quantity - count) }, enabled = valid) { Text("Aplicar") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancelar") } })
}

@Composable
internal fun ReviewCart(changes: List<CartRevision>, apply: () -> Unit, clear: () -> Unit, close: () -> Unit) {
    var clearing by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = { if (clearing) clearing = false else close() },
        title = { Text(if (clearing) "¿Vaciar el carrito?" else "Cambió el inventario") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (clearing) Text("Se quitarán todos los productos de esta venta pendiente.")
                else {
                    Text("Revisa los cambios antes de continuar con la venta.")
                    changes.forEach {
                        HorizontalDivider()
                        Text("${it.count} × ${it.original.name}", fontWeight = FontWeight.Bold)
                        Text(it.message)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = if (clearing) clear else apply) {
                Text(if (clearing) "Sí, vaciar" else "Aplicar cambios")
            }
        },
        dismissButton = {
            TextButton(onClick = { clearing = !clearing }) { Text(if (clearing) "Volver" else "Vaciar carrito") }
        })
}

@Composable
internal fun PaymentDialog(cart: Cart, close: () -> Unit, cash: () -> Unit, register: (String) -> Unit) {
    var method by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = close,
        title = { Text("Cobrar " + clp(cart.amount()), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Forma de pago", style = MaterialTheme.typography.titleMedium)
                Column(Modifier.selectableGroup()) {
                    listOf("Efectivo", "Tarjeta", "Transferencia").forEach { payment ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(method == payment, role = Role.RadioButton, onClick = { method = payment }),
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(method == payment, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(payment)
                        }
                    }
                }
                if (method == "Efectivo") {
                    OutlinedButton(onClick = cash, modifier = Modifier.fillMaxWidth()) { Text("Calcular vuelto") }
                }
                HorizontalDivider()
                Text("Detalle · ${cart.unitCount()} un.", style = MaterialTheme.typography.titleSmall)
                cart.values.forEach { (item, qty) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("$qty × ${item.name}")
                            if (item.unitsPerSale > 1) Text(item.formatName(), style = MaterialTheme.typography.bodySmall)
                        }
                        Text(clp(item.price * qty), fontWeight = FontWeight.Medium)
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = method.isNotEmpty(), onClick = { register(method) }) { Text("Registrar venta") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Volver") } })
}
