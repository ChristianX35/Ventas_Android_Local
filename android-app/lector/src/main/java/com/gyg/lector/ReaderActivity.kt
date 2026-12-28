package com.gyg.lector

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Alignment
import com.gyg.ventas.SalesScreen
import com.gyg.ventas.amount
import com.gyg.ventas.clp
import com.gyg.ventas.unitsOf
import com.gyg.ventas.unitCount
import com.gyg.ventas.data.Product
import com.gyg.ventas.data.ProductPresentation
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.common.InputImage
import com.gyg.ventas.BarcodeScannerDialog
import com.gyg.ventas.BarcodeStability
import com.gyg.ventas.ProductBarcodeReader
import com.gyg.ventas.SyntheticLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ReaderActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            com.gyg.ventas.GygTheme { Trial() }
        }
    }
}

@Composable
private fun Trial() {
    var practice by remember { mutableStateOf(false) }
    if (practice) {
        PracticeRegister { practice = false }
        return
    }
    var scanner by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    LaunchedEffect(message.isNotEmpty(), busy) {
        if (message.isNotEmpty()) {
            withFrameNanos { }
            scroll.animateScrollTo(scroll.maxValue)
        }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(scroll).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("GYG    /    PRUEBA LOCAL", style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Lector y caja", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("Escanea un envase y compara el número que aparece con el impreso bajo las barras.")
            Button(onClick = { scanner = true }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Escanear un envase") }
            OutlinedButton(onClick = { practice = true }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Practicar una venta") }
            Text("Sin Internet. Usa productos de ejemplo y no guarda fotos, ventas ni cambios de stock.")
            HorizontalDivider()
            Text("Prueba sin cámara", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Prueba 22 etiquetas y 2 imágenes de control en este teléfono. Tarda unos 15 segundos.")
            OutlinedButton(onClick = {
                busy = true
                scope.launch {
                    try {
                        val failed = mutableListOf<String>()
                        for ((i, sample) in samples.withIndex()) {
                            message = if (sample.positive) "Etiqueta ${i + 1} de 22 · ${sample.name}"
                                else "Control ${i - 21} de 2 · ${sample.name}"
                            if (!trySample(sample)) failed.add(sample.name)
                        }
                        message = if (failed.isEmpty()) "22 de 22 etiquetas reconocidas.\n2 controles sin lectura accidental."
                            else "${samples.size - failed.size} de ${samples.size} pruebas correctas. Revisa\n" + failed.joinToString(", ")
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        message = "No se pudo completar la prueba. Vuelve a intentarlo."
                    } finally {
                        busy = false
                    }
                }
            }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(if (busy) "Comprobando…" else "Probar etiquetas de ejemplo")
            }
            if (message.isNotBlank()) {
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color(0xFFE1EBE6)) {
                    Text(message, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    if (scanner) BarcodeScannerDialog(null, onBarcode = { scanner = false }, onDismiss = { scanner = false })
}

private fun practiceCatalog() = listOf(
    Product("lager", "Lager de prueba", "5901234123457", 1200, 8, minStock = 2,
        presentations = listOf(ProductPresentation("Pack", "12345670", 6000, 6))),
    Product("agua", "Agua sin gas", "036000291452", 850, 12),
    Product("jugo", "Jugo de naranja", "4006381333931", 1600, 0)
)

@Composable
private fun PracticeRegister(exit: () -> Unit) {
    var products by remember { mutableStateOf(practiceCatalog()) }
    var query by remember { mutableStateOf("") }
    val cart = remember { mutableStateMapOf<String, Pair<Product, Long>>() }
    var error by remember { mutableStateOf("") }
    var receipt by remember { mutableStateOf("") }
    var help by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    fun goBack() {
        if (cart.isEmpty()) exit() else leaving = true
    }
    BackHandler { goBack() }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = ::goBack) { Text("Volver") }
                Text("Caja de práctica", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                TextButton(onClick = { help = true }) { Text("Códigos") }
            }
            if (error.isNotEmpty()) Text(error, Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
            SalesScreen(products, cart, { query = it }, query, busy = false, catalogReady = true,
                onNotice = { error = it.orEmpty() }, onConfirm = { change, payment ->
                    if (cart.isNotEmpty()) {
                        receipt = "${cart.unitCount()} un. · $payment · ${clp(cart.amount())}" +
                            (if (change == null) "" else "\nVuelto ${clp(change)}") +
                            "\n\nSolo se descontó stock de ejemplo."
                        products = products.map { it.copy(stock = it.stock - cart.unitsOf(it.id)) }
                        cart.clear()
                        query = ""
                        error = ""
                    }
                })
        }
    }
    fun reset() {
        products = practiceCatalog()
        cart.clear()
        query = ""
        error = ""
        help = false
        receipt = ""
    }
    if (receipt.isNotEmpty() || help) AlertDialog(onDismissRequest = { receipt = ""; help = false },
        title = { Text(if (help) "Códigos de prueba" else "Venta simulada") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (help) {
                    Text("En el lector puedes escribir uno de estos códigos. Prueba con un pack y dos latas.")
                    for (p in products) {
                        Text(p.name + " · ${p.stock} un.", fontWeight = FontWeight.Bold)
                        Text(p.barcode)
                        for (pack in p.presentations) Text("${pack.name} de ${pack.units} · ${pack.barcode}")
                    }
                    Text("Al salir se reinicia la práctica.")
                } else Text(receipt)
            }
        },
        confirmButton = { Button(onClick = { receipt = ""; help = false }) { Text("Continuar") } },
        dismissButton = { if (cart.isEmpty()) TextButton(onClick = ::reset) { Text("Reiniciar") } })
    if (leaving) AlertDialog(onDismissRequest = { leaving = false }, title = { Text("¿Salir de la práctica?") },
        text = { Text("Se vaciará el carrito de ejemplo.") },
        confirmButton = { Button(onClick = exit) { Text("Salir") } },
        dismissButton = { TextButton(onClick = { leaving = false }) { Text("Volver") } })
}

private class Sample(val name: String, val positive: Boolean = true, val make: () -> SyntheticLabel)

private val samples = buildList {
    add(Sample("Negro") { SyntheticLabel(0x101010, 0xfafafa) })
    add(Sample("Rojo") { SyntheticLabel(0xff1f20, 0xffffff, angle = 90, blur = true) })
    add(Sample("Amarillo claro") { SyntheticLabel(0xfff576, 0xfbf9fc, angle = 270, noise = 3, slant = 13, blur = true) })
    add(Sample("Verde con sombra") { SyntheticLabel(0x33a459, 0xeafacc, angle = 180, noise = 2, shading = 110) })
    add(Sample("Azul") { SyntheticLabel(0x193888, 0xf4f6e9, noise = 2, shading = 70, slant = -18) })
    for (angle in listOf(0, 90, 180, 270)) {
        add(Sample("Rojo sobre verde · brillo similar · $angle°") {
            SyntheticLabel(0xff0000, 0x008200, angle, blur = true, shading = 20, noise = 3, slant = 16)
        })
    }
    add(Sample("Impresión fina") { SyntheticLabel(0xff0000, 0x008200, 90, pixelsPerModule = 3, blur = true, slant = -11) })
    add(Sample("Barras claras") { SyntheticLabel(0xfffbbb, 0x101010, 90, slant = -10) })
    add(Sample("Gris claro") { SyntheticLabel(0xc9c9c9, 0xdedede, 270, shading = 72, noise = 1, blur = true) })
    add(Sample("Código corto") { SyntheticLabel(0x008200, 0xff0000, 90, code = "12345670", pixelsPerModule = 6) })
    add(Sample("Contraste bajo") { SyntheticLabel(0xd3d3d3, 0xdfdfdf, noise = 1) })
    add(Sample("Naranja sobre rojo") {
        SyntheticLabel(0xf99d4d, 0x9b1907, 270, pixelsPerModule = 3, noise = 4, slant = -16, blur = true)
    })
    add(Sample("Verde sobre rojo") {
        SyntheticLabel(0x008200, 0xff0000, noise = 5, blur = true, slant = 20, pixelsPerModule = 3)
    })
    add(Sample("Gris con sombras") {
        SyntheticLabel(0x9a9a9a, 0xcdcdcd, 90, shading = 140, noise = 6, slant = 24, blur = true, pixelsPerModule = 3)
    })
    add(Sample("Rosado sobre amarillo") { SyntheticLabel(0xc8a1aa, 0xb3b552, 90, noise = 4, slant = -14, blur = true) })
    add(Sample("Violeta sobre verde") {
        SyntheticLabel(0x421698, 0x185055, 180, noise = 5, slant = 14, blur = true, pixelsPerModule = 3)
    })
    add(Sample("Barras de dos píxeles") { SyntheticLabel(0xff0000, 0x008200, 90, pixelsPerModule = 2) })
    add(Sample("Etiqueta inclinada") {
        SyntheticLabel(0xffe200, 0xf8f8e2, 270, slant = 20, blur = true, noise = 4, pixelsPerModule = 3, offsetY = -68)
    })
    add(Sample("Azul oscuro") { SyntheticLabel(0x101030, 0x05052a, 90, noise = 2) })
    add(Sample("Código fuera del centro", false) { SyntheticLabel(0x282828, 0xffffff, offsetY = 165) })
    add(Sample("Imagen sin código", false) { SyntheticLabel(0x959595, 0x959595, noise = 4) })
}

private suspend fun trySample(sample: Sample) = withContext(Dispatchers.Default) {
    val label = sample.make()
    val image = InputImage.fromByteArray(label.bytes, label.width, label.height, label.angle, InputImage.IMAGE_FORMAT_NV21)
    val gate = BarcodeStability()
    ProductBarcodeReader().use { reader ->
        repeat(9) {
            val observation = reader.read(image, label.viewport, label.planes)
            if (observation.code != null && observation.code != label.code) return@withContext false
            val result = gate.observe(observation, SystemClock.elapsedRealtime())
            if (result != null) return@withContext sample.positive && result == label.code
            delay(125)
        }
    }
    !sample.positive
}
