package com.gyg.ventas

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gyg.ventas.data.Product

@Composable
internal fun InventoryScreen(
    products: List<Product>, query: String, onQuery: (String) -> Unit,
    onEdit: (Product) -> Unit, onDelete: (Product) -> Unit, restock: (Product) -> Unit, onScan: () -> Unit
) {
    val active = remember(products) { products.filter { it.active } }
    val low = remember(active) { active.filter { it.stock <= it.minStock }.sortedWith(compareBy<Product> { it.stock }.thenBy { it.name }) }
    var mode by rememberSaveable { mutableStateOf("Activos") }
    var listOpen by remember { mutableStateOf(false) }
    val filtered = remember(products, mode, query) {
        searchProducts(when (mode) {
            "Por reponer" -> low
            "Retirados" -> products.filterNot { it.active }
            else -> active
        }, query)
    }
    val focus = LocalFocusManager.current
    if (listOpen) PurchaseList(low) { listOpen = false }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(9.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val filters = listOf("Activos" to active.size, "Por reponer" to low.size, "Retirados" to products.size - active.size)
                    filters.forEach { (label, count) ->
                        FilterChip(selected = mode == label, onClick = { mode = label }, label = { Text("$label $count") })
                    }
                }
                OutlinedTextField(query, onQuery, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    shape = RoundedCornerShape(15.dp), leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text("Buscar por nombre o código", style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = if (query.isEmpty()) null else ({
                        IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, "Borrar búsqueda") }
                    }),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant))
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { focus.clearFocus(); onScan() },
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary)) {
                        GygGlyph("scan", MaterialTheme.colorScheme.onSecondary, 20.dp)
                        Spacer(Modifier.width(7.dp))
                        Text("Sumar stock", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { focus.clearFocus(); onEdit(Product()) },
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp), shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 8.dp)) {
                        Icon(Icons.Filled.Add, null, Modifier.size(19.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Nuevo producto", fontWeight = FontWeight.SemiBold)
                    }
                }
                if (mode == "Por reponer" && low.isNotEmpty()) {
                    TextButton(onClick = { listOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Preparar lista de compras (${low.size})")
                    }
                }
            }
        }
        if (filtered.isEmpty()) item {
            EmptyState("Sin productos en esta vista", "Revisa la búsqueda o selecciona otro filtro.")
        }
        items(filtered, key = { it.id }) { product ->
            InventoryRow(product,
                onEdit = { focus.clearFocus(); onEdit(it) },
                onDelete = { focus.clearFocus(); onDelete(it) },
                restock = { focus.clearFocus(); restock(it) })
        }
    }
}

@Composable
private fun InventoryRow(p: Product, onEdit: (Product) -> Unit, onDelete: (Product) -> Unit, restock: (Product) -> Unit) {
    val low = p.active && p.stock <= p.minStock
    var expanded by remember(p.id) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surface)
        .clickable(onClickLabel = if (p.active) "Editar producto" else "Reactivar producto") {
            if (p.active) onEdit(p) else restock(p)
        }.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(40.dp).background(if (low) Color(0xFFFCE5D8) else colors.primaryContainer,
            RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            GygGlyph("stock", if (low) colors.tertiary else colors.primary, 21.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(p.barcode.ifBlank { "Sin código de barras" }, style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val status = when {
                !p.active -> "Retirado · ${p.stock} unidades"
                p.stock == 0L -> "Agotado · ${clp(p.price)}"
                else -> "${p.stock} en stock  ·  ${clp(p.price)}"
            }
            Text(status, style = MaterialTheme.typography.bodySmall,
                color = if (low) colors.tertiary else colors.onSurfaceVariant,
                fontWeight = if (low) FontWeight.Bold else FontWeight.Normal)
            p.presentations.forEach { pack ->
                Text("${pack.name} · ${pack.units} unidades · ${clp(pack.price)}", style = MaterialTheme.typography.labelSmall,
                    color = colors.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!p.active || p.stock == 0L) TextButton(onClick = { restock(p) }, contentPadding = PaddingValues(4.dp)) {
            Text(if (p.active) "Reponer" else "Reactivar")
        }
        if (p.active) Box {
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.Filled.MoreVert, "Opciones de ${p.name}", tint = colors.onSurfaceVariant)
            }
            DropdownMenu(expanded, { expanded = false }) {
                DropdownMenuItem(text = { Text("Sumar stock") }, onClick = { expanded = false; restock(p) })
                DropdownMenuItem(text = { Text("Editar producto") }, onClick = { expanded = false; onEdit(p) })
                DropdownMenuItem(text = { Text("Retirar del inventario", color = colors.error) },
                    onClick = { expanded = false; onDelete(p) })
            }
        }
    }
}
