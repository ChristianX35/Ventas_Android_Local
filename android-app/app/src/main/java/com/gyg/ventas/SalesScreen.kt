package com.gyg.ventas

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gyg.ventas.data.Product

@Composable
internal fun SalesScreen(
    products: List<Product>, cart: EditableCart, onSearch: (String) -> Unit, query: String,
    busy: Boolean, catalogReady: Boolean, onNotice: (String?) -> Unit,
    onConfirm: (Long?, String) -> Unit
) {
    val catalog = remember(products) { products.filter { it.active } }
    val changes = if (catalogReady && !busy) cart.revisions(products) else emptyList()
    val blocked = busy || !catalogReady || changes.isNotEmpty()
    val reserved = cart.values.groupBy { it.first.id }.mapValues { (_, rows) -> rows.sumOf { it.first.unitsPerSale * it.second } }
    val shortage = cart.values.firstOrNull { reserved.getValue(it.first.id) > it.first.stock }?.first
    val total = cart.amount()
    val units = cart.unitCount()
    var calculator by remember(cart.toMap(), blocked) { mutableStateOf(false) }
    var paying by remember(cart.toMap(), blocked) { mutableStateOf(false) }
    var scanning by remember(changes.isNotEmpty(), busy) { mutableStateOf(false) }
    var editing by remember(cart.toMap(), blocked) { mutableStateOf<Product?>(null) }
    var clearing by remember(cart.toMap(), busy) { mutableStateOf(false) }
    var reviewing by remember(changes) { mutableStateOf(changes.isNotEmpty()) }
    val warning = when {
        changes.isNotEmpty() -> "Hay cambios pendientes de revisión."
        !catalogReady -> "El carrito se conserva mientras vuelve la conexión."
        shortage != null -> "Quedan ${shortage.stock} un. de ${shortage.name}. Reduce la cantidad."
        cart.size > 56 -> "Máximo 56 productos o formatos distintos por venta."
        cart.values.any { it.second > 10_000L } -> "Máximo 10.000 por formato."
        total > 1_000_000_000L -> "La venta supera el monto permitido."
        else -> ""
    }
    val ready = cart.isNotEmpty() && warning.isEmpty() && !busy
    fun adjust(item: Product, delta: Long): String? {
        if (busy) return "Espera a que termine el cobro."
        if (delta <= 0) return cart.change(item, delta)
        if (blocked) return "Revisa el inventario antes de agregar productos."
        val latest = products.firstOrNull { it.id == item.id }?.optionForBarcode(item.barcode)
        if (latest == null || !item.sameOffer(latest)) return "El producto cambió. Vuelve a seleccionarlo."
        return cart.change(latest, delta)
    }
    val onQty: (Product, Long) -> Unit = { item, delta -> onNotice(adjust(item, delta)) }
    val onScan: () -> Unit = { onNotice(null); scanning = true }
    fun emptyCart() {
        cart.clear()
        onSearch("")
        onNotice(null)
    }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        // Keep the search field in the same composition when the keyboard changes the height.
        val wide = maxWidth >= 520.dp
        val cartLimit = (maxHeight * .58f).coerceAtMost((maxHeight - 102.dp).coerceAtLeast(0.dp))
        val cartPanel = @Composable { modifier: Modifier ->
            SaleCart(modifier, cart, total, units, warning, ready, busy, blocked, wide, onQty,
                onEdit = { editing = it }, onClear = { clearing = true },
                onReview = if (changes.isNotEmpty()) ({ reviewing = true }) else null,
                onChange = { calculator = true }, onPay = { paying = true })
        }
        if (wide) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ProductCatalog(Modifier.weight(1.15f), catalog, cart, onQty, query, onSearch, onScan, blocked)
                cartPanel(Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                ProductCatalog(Modifier.weight(1f), catalog, cart, onQty, query, onSearch, onScan, blocked)
                if (!typing) cartPanel(Modifier.heightIn(max = cartLimit))
            }
        }
    }
    if (calculator && ready) ChangeDialog(total, { calculator = false }) { change ->
        if (calculator) {
            calculator = false
            onConfirm(change, "Efectivo")
        }
    }
    if (paying && ready) PaymentDialog(cart, close = { paying = false }, cash = {
        paying = false
        calculator = true
    }, register = { method ->
        if (paying) {
            paying = false
            onConfirm(null, method)
        }
    })
    if (scanning) BarcodeScannerDialog(products, onBarcode = {}, onDismiss = { scanning = false },
        use = ScanUse.SALE, cart = cart, catalogReady = catalogReady, onAdd = ::adjust)
    editing?.let { item ->
        EditCartLine(item, cart, close = { editing = null }, change = { delta ->
            editing = null
            onQty(item, delta)
        })
    }
    if (reviewing && changes.isNotEmpty()) ReviewCart(changes, apply = {
        changes.forEach { it.applyTo(cart) }
        onNotice(null)
    }, clear = ::emptyCart, close = { reviewing = false })
    if (clearing && !busy) AlertDialog(onDismissRequest = { clearing = false },
        title = { Text("¿Vaciar el carrito?") },
        text = { Text("Se quitarán ${cart.unitCount()} un. de esta venta pendiente. El inventario se mantiene igual.") },
        confirmButton = { Button(onClick = { clearing = false; emptyCart() }) { Text("Sí, vaciar") } },
        dismissButton = { TextButton(onClick = { clearing = false }) { Text("Cancelar") } })
}

@Composable
private fun ProductCatalog(
    modifier: Modifier, products: List<Product>, cart: Cart, onQty: (Product, Long) -> Unit,
    query: String, onSearch: (String) -> Unit, onScan: () -> Unit, busy: Boolean
) {
    val filtered = remember(products, query) { searchProducts(products, query) }
    val focus = LocalFocusManager.current
    val results = rememberLazyListState()
    LaunchedEffect(query) { results.scrollToItem(0) }
    Column(modifier.fillMaxHeight()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < 340.dp * LocalDensity.current.fontScale
            Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(query, onSearch, modifier = Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(15.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = if (query.isEmpty()) null else ({
                        IconButton(onClick = { onSearch("") }) { Icon(Icons.Filled.Close, "Borrar búsqueda") }
                    }),
                    placeholder = { Text("Buscar producto", style = MaterialTheme.typography.bodyMedium, maxLines = 1) },
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant))
                Button(onClick = { focus.clearFocus(); onScan() }, enabled = !busy,
                    modifier = Modifier.heightIn(min = 56.dp).semantics { contentDescription = "Escanear código de barras" },
                    shape = RoundedCornerShape(15.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp), colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)) {
                    GygGlyph("scan", MaterialTheme.colorScheme.onSecondary, 21.dp)
                    if (!compact) {
                        Spacer(Modifier.width(6.dp))
                        Text("Escanear", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f), state = results, verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 6.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Productos", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${filtered.size} " + if (filtered.size == 1) "artículo" else "artículos",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (filtered.isEmpty()) item {
                EmptyState(if (query.isBlank()) "Sin productos" else "Sin coincidencias",
                    if (query.isBlank()) "Agrega el primer producto en Inventario." else "Prueba con otro nombre o código.")
            }
            items(filtered, key = { it.id }) { p ->
                val capacity = cart.capacityFor(p)
                val available = capacity.available
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(when {
                                p.stock == 0L -> "Agotado"
                                available == 0L -> "Todo en carrito"
                                available == 1L -> "1 disponible"
                                else -> "$available disponibles"
                            }, style = MaterialTheme.typography.bodySmall,
                                color = if (available <= p.minStock) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(clp(p.price), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary)
                        FilledTonalIconButton(onClick = { focus.clearFocus(); onQty(p, 1) }, enabled = !busy && capacity.maximum > 0,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                            Icon(Icons.Filled.Add, "Añadir una unidad de ${p.name}")
                        }
                    }
                    p.presentations.forEach { pack ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = 5.dp))
                        val option = p.optionForBarcode(pack.barcode)
                        TextButton(enabled = !busy && option != null && cart.capacityFor(option).maximum > 0,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            onClick = { focus.clearFocus(); option?.let { onQty(it, 1) } },
                            contentPadding = PaddingValues(start = 0.dp, end = 12.dp)) {
                            Text("${pack.name} · ${pack.units} un.", Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(clp(pack.price), fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(20.dp))
                            Icon(Icons.Filled.Add, "Añadir ${pack.name} de ${p.name}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaleCart(
    modifier: Modifier, cart: Cart, total: Long,
    units: Long, warning: String, ready: Boolean, busy: Boolean, blocked: Boolean, wide: Boolean,
    onQty: (Product, Long) -> Unit, onEdit: (Product) -> Unit, onClear: () -> Unit,
    onReview: (() -> Unit)?, onChange: () -> Unit, onPay: () -> Unit
) {
    var expanded by remember { mutableStateOf(true) }
    BoxWithConstraints(modifier) {
        val compact = maxHeight < 220.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        if (cart.isEmpty()) {
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(16.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Filled.ShoppingCart, null, tint = MaterialTheme.colorScheme.primary)
                Text("Carrito vacío", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                Text(clp(0), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        } else {
            val shell = if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier
            Column(shell.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.primary).padding(horizontal = 14.dp)) {
                Row(Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) "Contraer carrito" else "Expandir carrito") {
                    expanded = !expanded
                }.heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.ShoppingCart, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Text(if (units == 1L) "1 unidad" else "$units unidades", Modifier.weight(1f), color = Color.White,
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(clp(total), color = Color.White,
                        style = if (total >= 10_000_000L) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold)
                    IconButton(onClick = onClear, enabled = !busy, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, "Vaciar carrito", tint = Color.White)
                    }
                    Text(if (expanded) "▴" else "▾", color = Color.White)
                }
                if (expanded || warning.isNotEmpty()) {
                    HorizontalDivider(color = Color.White.copy(alpha = .18f))
                    val lines = if (compact) Modifier else Modifier.weight(1f, fill = false)
                    Column(lines.heightIn(max = if (wide) 480.dp else 184.dp).verticalScroll(rememberScrollState())) {
                        cart.values.forEach { (p, qty) ->
                            val name = if (p.unitsPerSale > 1) "${p.name} · ${p.formatName()}" else p.name
                            Text(name, Modifier.fillMaxWidth().padding(top = 4.dp), color = Color.White, maxLines = 2,
                                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onQty(p, -1) }, enabled = !busy,
                                    modifier = Modifier.semantics { contentDescription = "Quitar uno de $name" }) {
                                    Text("−", style = MaterialTheme.typography.titleLarge, color = Color.White)
                                }
                                TextButton(onClick = { onEdit(p) }, enabled = !blocked, contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.semantics { contentDescription = "Editar cantidad de $name, $qty" },
                                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White,
                                        containerColor = Color.White.copy(alpha = .13f), disabledContentColor = Color.White)) {
                                    Text("$qty", fontWeight = FontWeight.Bold)
                                }
                                val canAdd = !blocked && cart.capacityFor(p).maximum > 0L
                                IconButton(onClick = { onQty(p, 1) }, enabled = canAdd) {
                                    Icon(Icons.Filled.Add, "Sumar uno de $name", tint = Color.White.copy(alpha = if (canAdd) 1f else .4f))
                                }
                                Spacer(Modifier.weight(1f))
                                Text(clp(p.price * qty), color = Color.White, fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                if (warning.isNotEmpty()) Text(warning, color = Color(0xFFFFD486),
                    modifier = Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
                if (onReview != null) {
                    Button(onClick = onReview, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary)) { Text("Revisar cambios") }
                } else Row(Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(enabled = ready, onClick = { onChange() }, modifier = Modifier.weight(0.85f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Vuelto") }
                    Button(onClick = { onPay() }, enabled = ready, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)) {
                        Text(if (busy) "Guardando…" else "Cobrar", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
