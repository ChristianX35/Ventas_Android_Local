package com.gyg.ventas

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.gyg.ventas.data.Expense
import com.gyg.ventas.data.Product
import com.gyg.ventas.data.Supplier
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDate = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("es-CL"))

@Composable
internal fun ExpensesScreen(
    products: List<Product>, vendors: List<Supplier>, expenses: List<Expense>, month: YearMonth,
    loading: Boolean, failed: Boolean, onMonthChange: (YearMonth) -> Unit,
    onAddManual: () -> Unit, onScanInvoice: () -> Unit
) {
    val total = remember(expenses) { expenses.sumOf { it.amount } }
    val till = remember(expenses) { expenses.sumOf { if (it.fromTill) it.amount else 0L } }
    val byId = remember(products) { products.associateBy { it.id } }
    val suppliers = remember(vendors) { vendors.associateBy { it.id } }
    fun display(value: Long) = if (loading || failed) "—" else clp(value)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        item {
            MonthPicker(month, onMonthChange)
            LedgerSummary("Total de gastos", display(total), "Desde caja" to display(till),
                "Fuera de caja" to display(total - till))
        }
        item {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                val compact = maxWidth < 310.dp || LocalDensity.current.fontScale > 1.2f
                val scan = @Composable { modifier: Modifier ->
                    Button(onClick = onScanInvoice, modifier = modifier.heightIn(min = 54.dp),
                        shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary)) {
                        GygGlyph("receipt", MaterialTheme.colorScheme.onSecondary, 21.dp)
                        Spacer(Modifier.width(7.dp))
                        Text("Leer factura", fontWeight = FontWeight.Bold)
                    }
                }
                val manual = @Composable { modifier: Modifier ->
                    OutlinedButton(onClick = onAddManual, modifier = modifier.heightIn(min = 54.dp),
                        shape = RoundedCornerShape(14.dp), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
                        Icon(Icons.Filled.Add, null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Añadir gasto", fontWeight = FontWeight.SemiBold)
                    }
                }
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        scan(Modifier.fillMaxWidth())
                        manual(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        scan(Modifier.weight(1.13f))
                        manual(Modifier.weight(1f))
                    }
                }
            }
        }
        when {
            loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            failed -> item { Text("No se pudieron cargar los gastos. Revisa tu conexión.", color = MaterialTheme.colorScheme.error) }
            expenses.isEmpty() -> item {
                Column(Modifier.fillMaxWidth().padding(top = 34.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(18.dp)).padding(16.dp)) {
                        GygGlyph("receipt", MaterialTheme.colorScheme.primary, 28.dp)
                    }
                    Text("Sin gastos este mes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Escanea una factura o añade un gasto.", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            else -> {
                item {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Movimientos", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(if (expenses.size == 1) "1 registro" else "${expenses.size} registros",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    }
                }
                items(expenses, key = { it.id }) { expense ->
                    ExpenseRow(expense, suppliers[expense.supplier], byId)
                }
            }
        }
    }
}

@Composable
private fun ExpenseRow(expense: Expense, vendor: Supplier?, products: Map<String, Product>) {
    var expanded by remember(expense.id) { mutableStateOf(false) }
    val date = remember(expense.dayKey) {
        runCatching { LocalDate.parse(expense.dayKey).format(shortDate) }.getOrDefault(expense.dayKey)
    }
    val invoice = expense.source.contains("OCR")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
        .clickable(onClickLabel = if (expanded) "Ocultar detalle" else "Ver detalle") { expanded = !expanded }.padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Box(Modifier.size(40.dp).background(if (invoice) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                GygGlyph(if (invoice) "receipt" else "sale", if (invoice) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.primary, 21.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(expense.description, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                    maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                Text(if (expense.folio.isNotBlank()) "Folio ${expense.folio} · $date" else "${expense.category} · $date", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(clp(expense.amount), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(if (expense.fromTill) "Desde caja" else "Fuera de caja",
                    color = if (expense.fromTill) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        if (expanded) {
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text((if (invoice) "Factura escaneada" else "Registro manual") + " · " + expense.category,
                style = MaterialTheme.typography.labelLarge)
            if (expense.supplier.isNotBlank()) Text((vendor?.name ?: "Proveedor") +
                if (expense.folio.isBlank()) "" else " · Folio ${expense.folio}", style = MaterialTheme.typography.bodyMedium)
            expense.received.forEach { (id, qty) ->
                Text("+$qty un. · " + (products[id]?.name ?: "Producto retirado"), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
