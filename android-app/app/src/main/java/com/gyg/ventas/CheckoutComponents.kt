package com.gyg.ventas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
internal fun ChangeDialog(total: Long, dismiss: () -> Unit, confirm: (Long) -> Unit) {
    var cash by remember(total) { mutableStateOf("") }
    val received = cash.takeIf { it.length <= 10 && it.all { c -> c in '0'..'9' } }?.toLongOrNull()
    val change = (received ?: 0L) - total
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Cobrar " + clp(total), fontWeight = FontWeight.Bold) },
        text = {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            fun done() {
                focus.clearFocus(force = true)
                keyboard?.hide()
            }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(cash, { cash = it },
                    label = { Text("Efectivo recibido") }, singleLine = true,
                    isError = cash.isNotBlank() && received == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { done() }),
                    modifier = Modifier.fillMaxWidth())
                val options = listOf(1000L, 2000L, 5000L, 10000L, 20000L)
                    .map { (total / it + 1) * it }.distinct().take(3)
                (listOf(total) + options).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pair.forEach { value ->
                            OutlinedButton(onClick = { cash = value.toString(); done() }, modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(4.dp)) {
                                Text(if (value == total) "Exacto" else clp(value))
                            }
                        }
                    }
                }
                if (cash.isNotBlank() && received == null) {
                    Text("Ingresa hasta 10 dígitos, sin puntos ni comas.", color = MaterialTheme.colorScheme.error)
                } else if (received != null) {
                    Surface(color = if (change < 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(if (change < 0) "Falta por recibir" else "Vuelto a entregar")
                            Text(clp(kotlin.math.abs(change)), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(enabled = change >= 0, onClick = { confirm(change) }) { Text("Registrar venta") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Volver") } }
    )
}

@Composable internal fun GygGlyph(kind: String, color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width / 24f
        val stroke = 1.8f * s
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, androidx.compose.ui.geometry.Offset(x1 * s, y1 * s), androidx.compose.ui.geometry.Offset(x2 * s, y2 * s), strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        when (kind) {
            "stock" -> {
                drawRoundRect(color, androidx.compose.ui.geometry.Offset(3*s, 4*s), androidx.compose.ui.geometry.Size(18*s, 16*s), androidx.compose.ui.geometry.CornerRadius(2*s), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                line(3f, 9f, 21f, 9f); line(12f, 9f, 12f, 20f); line(7f, 4f, 7f, 9f); line(17f, 4f, 17f, 9f)
            }
            "sale" -> {
                line(3f, 5f, 6f, 5f); line(6f, 5f, 8f, 16f); line(8f, 16f, 19f, 16f); line(19f, 16f, 21f, 8f); line(7f, 8f, 21f, 8f)
                drawCircle(color, 1.35f*s, androidx.compose.ui.geometry.Offset(10*s, 20*s)); drawCircle(color, 1.35f*s, androidx.compose.ui.geometry.Offset(18*s, 20*s))
            }
            "history" -> {
                drawCircle(color, 9*s, androidx.compose.ui.geometry.Offset(12*s, 12*s), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                line(12f, 6f, 12f, 12f); line(12f, 12f, 17f, 14f); line(3f, 5f, 3f, 10f); line(3f, 5f, 8f, 5f)
            }
            "scan" -> {
                line(4f, 9f, 4f, 4f); line(4f, 4f, 9f, 4f); line(15f, 4f, 20f, 4f); line(20f, 4f, 20f, 9f)
                line(4f, 15f, 4f, 20f); line(4f, 20f, 9f, 20f); line(15f, 20f, 20f, 20f); line(20f, 20f, 20f, 15f)
                line(9f, 8f, 9f, 16f); line(12f, 7f, 12f, 17f); line(15f, 9f, 15f, 15f)
            }
            else -> {
                drawRoundRect(color, androidx.compose.ui.geometry.Offset(5*s, 2*s), androidx.compose.ui.geometry.Size(14*s, 20*s), androidx.compose.ui.geometry.CornerRadius(2*s), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                line(8f, 8f, 16f, 8f); line(8f, 12f, 16f, 12f); line(8f, 16f, 14f, 16f)
            }
        }
    }
}

@Composable internal fun EmptyState(title: String, detail: String) { Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(title, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
