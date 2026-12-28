package com.gyg.ventas

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.gyg.ventas.data.Product

@Composable
internal fun ReceiptItems(
    products: List<Product>, scan: ((String) -> Unit) -> Unit, saving: Boolean,
    quantities: MutableMap<String, String>, formats: MutableMap<String, Product>,
    received: Map<String, Long>, onError: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val latest by rememberUpdatedState(products)
    fun include(item: Product) {
        val key = cartKey(item)
        if (formats[key]?.sameFormat(item) == false) {
            onError("Cambió el formato de ${item.name}. Quítalo y vuelve a agregarlo.")
            return
        }
        val count = if (key in quantities) quantities[key]?.toLongOrNull() else 0L
        if (count == null || count !in 0L..9_999_999L || (item.id !in received && received.size >= 50)) {
            onError("Revisa la cantidad. Máximo 50 productos distintos por recepción.")
            return
        }
        if (key !in formats) formats[key] = item
        quantities[key] = (count + 1L).toString()
        search = ""
        onError("")
    }
    OutlinedButton(enabled = !saving, modifier = Modifier.fillMaxWidth(), onClick = {
        scan { code ->
            val match = latest.lookupLabel(code)
            val problem = match.rejection(ScanUse.RECEIPT, null, emptyMap())
            if (problem != null) onError(problem) else match.item?.let(::include)
        }
    }) { Text("Escanear unidad o pack") }
    OutlinedTextField(search, { search = it }, label = { Text("Nombre o código") },
        modifier = Modifier.fillMaxWidth(), enabled = !saving, singleLine = true)
    if (search.isNotBlank()) searchProducts(products.filter { it.active }, search).take(5).forEach { item ->
        Text(item.name, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            TextButton(enabled = !saving, onClick = { include(item) }) { Text("+ Unidad") }
            item.presentations.forEach { pack ->
                TextButton(enabled = !saving, onClick = { item.optionForBarcode(pack.barcode)?.let { include(it) } }) {
                    Text("+ ${pack.name} × ${pack.units}")
                }
            }
        }
    }
    if (received.isNotEmpty()) Text("Ingreso total · ${received.values.sum()} unidades", fontWeight = FontWeight.Bold)
    received.forEach { (id, units) ->
        val current = products.find { it.id == id }
        HorizontalDivider()
        Text(current?.name ?: "Producto retirado", fontWeight = FontWeight.Bold)
        formats.values.filter { it.id == id }.forEach { item ->
            val key = cartKey(item)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(quantities[key].orEmpty(), { quantities[key] = it; onError("") }, enabled = !saving,
                    modifier = Modifier.weight(1f), label = { Text(if (item.unitsPerSale == 1L) "Unidades" else "${item.saleLabel} × ${item.unitsPerSale}") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                TextButton(enabled = !saving, onClick = { quantities.remove(key); formats.remove(key); onError("") }) { Text("Quitar") }
            }
        }
        val problem = current.receiptWarning(formats.values.filter { it.id == id }, units)
        if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
        else if (current != null) Text("Stock  ${current.stock} + $units = ${current.stock + units}", color = MaterialTheme.colorScheme.primary)
    }
}
