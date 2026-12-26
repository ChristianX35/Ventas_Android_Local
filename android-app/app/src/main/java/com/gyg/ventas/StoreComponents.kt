package com.gyg.ventas

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class Tab(val label: String, val glyph: String) {
    INVENTORY("Inventario", "stock"), SALE("Venta", "sale"), HISTORY("Historial", "history")
}

@Composable
internal fun StoreBar(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Image(painterResource(R.drawable.ic_launcher_art), contentDescription = null,
            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)))
        Column {
            Text("GYG BOTILLERÍA", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.25.sp,
                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Text(title, fontSize = 21.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
internal fun StoreNavigation(selected: Tab, onPick: (Tab) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
        NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
            Tab.entries.forEach { tab ->
                val active = selected == tab
                NavigationBarItem(
                    selected = active,
                    onClick = { onPick(tab) },
                    icon = {
                        GygGlyph(tab.glyph, if (active) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant, 22.dp)
                    },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primary,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}

@Composable
internal fun MonthPicker(month: YearMonth, onChange: (YearMonth) -> Unit) {
    val current = YearMonth.now(ZoneId.of("America/Santiago"))
    val label = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("es-CL")))
        .replaceFirstChar { it.uppercase(Locale.forLanguageTag("es-CL")) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(month.minusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Mes anterior", modifier = Modifier.size(20.dp))
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        IconButton(enabled = month < current, onClick = { onChange(month.plusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, "Mes siguiente", modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun LedgerSummary(label: String, amount: String, first: Pair<String, String>, second: Pair<String, String>) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
        .padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color(0xFFD3E6DA))
        Text(amount, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 39.sp, color = Color.White)
        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color.White.copy(alpha = .20f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(first, second).forEachIndexed { index, (name, value) ->
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodySmall, color = Color(0xFFD3E6DA))
                    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        color = if (index == 0) Color(0xFFFFD486) else Color.White)
                }
            }
        }
    }
}
