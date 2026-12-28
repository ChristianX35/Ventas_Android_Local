package com.gyg.ventas

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gyg.ventas.data.Product
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@Composable
internal fun BarcodeScannerDialog(
    products: List<Product>?, onBarcode: (String) -> Unit, onDismiss: () -> Unit,
    use: ScanUse = ScanUse.TRIAL, editId: String? = null, cart: Cart = emptyMap(),
    catalogReady: Boolean = true, onAdd: ((Product, Long) -> String?)? = null
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context,
        Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }

    var detected by remember { mutableStateOf<String?>(null) }
    var manual by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    var previous by remember { mutableStateOf<ScanAddition?>(null) }
    var message by remember { mutableStateOf("") }
    val code = detected
    val sale = use == ScanUse.SALE
    val last = previous
    fun readAgain() {
        detected = null
        message = ""
    }
    fun read(value: String) {
        message = ""
        detected = value
    }
    fun back() {
        when {
            detected != null -> readAgain()
            manual -> { manual = false; message = "" }
            else -> onDismiss()
        }
    }
    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(code, manual) {
            focus.clearFocus(force = true)
            keyboard?.hide()
        }
        Surface(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(12.dp),
            shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
            val scroll = rememberScrollState()
            LaunchedEffect(code, manual) { scroll.scrollTo(0) }
            Column(Modifier.verticalScroll(scroll).imePadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(when {
                        code != null && sale -> "Añadir al carrito"
                        code != null -> "Revisar código"
                        sale -> "Escanear venta"
                        use == ScanUse.PACK_CODE -> "Código del pack"
                        use == ScanUse.UNIT_CODE -> "Código de la unidad"
                        else -> "Código de barras"
                    }, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Cerrar lector") }
                }
                if (code != null) {
                    val match = remember(code, products) { products.orEmpty().lookupLabel(code) }
                    val item = match.item
                    val notice = if (catalogReady) match.rejection(use, editId, cart)
                        else "Esperando el inventario actualizado. Revisa tu conexión."
                    val capacity = if (item != null && sale) cart.capacityFor(item) else null
                    var quantity by remember(code, item?.id, item?.price, item?.unitsPerSale) { mutableStateOf("1") }
                    val n = quantity.toLongOrNull() ?: 0L
                    val allowed = notice == null && (!sale || item != null && n in 1L..(capacity?.maximum ?: 0L))
                    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (item != null) {
                                Text(item.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("${item.formatName()}  ·  ${clp(item.price)}", style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary)
                                if (capacity != null && item.active) {
                                    Text("${capacity.available} un. disponibles  ·  ${cart.unitsOf(item.id)} en carrito",
                                        style = MaterialTheme.typography.bodyMedium)
                                } else if (!item.active) Text("Producto retirado", color = MaterialTheme.colorScheme.tertiary)
                                else if (use == ScanUse.INVENTORY) Text("Stock actual · ${item.stock} un.")
                            } else if (notice == null) {
                                Text(when (use) {
                                    ScanUse.TRIAL -> "Prueba local · Sin acceso al inventario"
                                    ScanUse.INVENTORY -> "Código nuevo en el inventario"
                                    else -> "Código disponible"
                                }, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(code, fontWeight = FontWeight.SemiBold,
                                style = if (use == ScanUse.TRIAL) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge)
                            if (match.equivalent) Text("En inventario figura como ${item?.barcode}.",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (notice != null) Text(notice, color = MaterialTheme.colorScheme.error)
                    if (notice == null && sale && item != null && capacity != null) {
                        QuantityPicker(quantity, capacity.maximum) { quantity = it; message = "" }
                        if (allowed) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("${n * item.unitsPerSale} un. en total", Modifier.weight(1f))
                                Text(clp(n * item.price), fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                    if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
                    fun confirm(more: Boolean) {
                        if (!allowed || detected != code) return
                        if (!sale) {
                            detected = null
                            onBarcode(item?.barcode ?: code)
                            return
                        }
                        if (item == null || onAdd == null) return
                        val error = onAdd(item, n)
                        if (error != null) { message = error; return }
                        previous = ScanAddition(item, n, cart[cartKey(item)]?.second ?: n)
                        typed = ""
                        manual = false
                        readAgain()
                        if (!more) onDismiss()
                    }
                    if (notice == null) {
                        Button(onClick = { confirm(false) }, enabled = allowed,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(when (use) {
                                ScanUse.TRIAL -> "Terminar prueba"
                                ScanUse.SALE -> "Añadir y ver carrito"
                                ScanUse.INVENTORY -> when {
                                    item == null -> "Registrar producto"
                                    !item.active -> "Revisar reactivación"
                                    else -> "Ingresar stock"
                                }
                                ScanUse.RECEIPT -> "Sumar a la recepción"
                                else -> "Usar este código"
                            })
                        }
                        if (sale) OutlinedButton(onClick = { confirm(true) }, enabled = allowed,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Añadir y seguir escaneando") }
                    }
                    TextButton(onClick = ::readAgain, modifier = Modifier.fillMaxWidth()) {
                        Text(if (manual) "Corregir código" else "Volver a escanear")
                    }
                } else if (manual) {
                    OutlinedTextField(typed, { typed = it.filterNot(Char::isISOControl) },
                        label = { Text("Código del envase") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        isError = typed.trim().length > 32, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
                    if (typed.trim().length > 32) Text("El código admite hasta 32 caracteres.",
                        color = MaterialTheme.colorScheme.error)
                    Button(onClick = {
                        focus.clearFocus(force = true)
                        keyboard?.hide()
                        read(typed.trim())
                    }, enabled = typed.trim().length in 1..32,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Revisar código") }
                    TextButton(onClick = { manual = false }, modifier = Modifier.fillMaxWidth()) { Text("Volver al lector") }
                } else {
                    if (last != null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("+ ${last.quantity} × ${last.product.name}", fontWeight = FontWeight.Bold)
                                Text("${last.product.formatName()} · ${clp(last.product.price * last.quantity)}")
                            }
                            TextButton(enabled = last.canUndo(cart), onClick = {
                                val live = cart[cartKey(last.product)]?.first
                                if (live != null && last.canUndo(cart)) {
                                    val error = onAdd?.invoke(live, -last.quantity)
                                    if (error == null) previous = null else message = error
                                }
                            }) { Text("Deshacer") }
                        }
                    }
                    if (granted) {
                        key(attempt, last?.product?.barcode) {
                            BarcodeCamera(retry = { attempt++ }, found = ::read, ignore = last?.product?.barcode)
                        }
                    } else {
                        Text("El lector necesita permiso para usar la cámara.")
                        OutlinedButton(onClick = { permission.launch(Manifest.permission.CAMERA) }) { Text("Permitir cámara") }
                    }
                    if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
                    if (last != null) {
                        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) {
                            Text("Ver carrito · ${clp(cart.amount())}")
                        }
                        TextButton(onClick = { read(last.product.barcode) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Repetir el último producto")
                        }
                    }
                    TextButton(onClick = { manual = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Escribir código a mano")
                    }
                }
            }
        }
    }
}

@Composable
private fun BarcodeCamera(retry: () -> Unit, found: (String) -> Unit, ignore: String?) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FILL_CENTER
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    } }
    val onFound by rememberUpdatedState(found)
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    var closeUp by remember { mutableStateOf(false) }
    var multiple by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf(false) }
    var slow by remember { mutableStateOf(false) }
    var streaming by remember { mutableStateOf(false) }
    LaunchedEffect(streaming) {
        slow = false
        if (streaming) {
            kotlinx.coroutines.delay(4_000L)
            slow = true
        } else {
            kotlinx.coroutines.delay(12_000L)
            failure = true
        }
    }

    fun focus(x: Float, y: Float) {
        val point = view.meteringPointFactory.createPoint(x, y)
        camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point)
            .setAutoCancelDuration(3, TimeUnit.SECONDS).build())
    }

    DisposableEffect(view, owner) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        val stopped = AtomicBoolean(false)
        val gate = BarcodeStability(ignore)
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val preview = Preview.Builder().build()
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy(Size(1280, 960),
                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build())
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        var reader: ProductBarcodeReader? = null
        var failures = 0
        val streamObserver = androidx.lifecycle.Observer<PreviewView.StreamState> {
            streaming = it == PreviewView.StreamState.STREAMING
            if (streaming) failure = false
        }
        view.previewStreamState.observe(owner, streamObserver)
        view.doOnLayout {
            future.addListener({
                if (stopped.get()) return@addListener
                try {
                    val available = future.get()
                    provider = available
                    preview.setSurfaceProvider(view.surfaceProvider)
                    val group = UseCaseGroup.Builder().addUseCase(preview).addUseCase(analysis)
                        .setViewPort(requireNotNull(view.viewPort)).build()
                    camera = available.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group)
                    focus(view.width / 2f, view.height / 2f)
                    analysis.setAnalyzer(worker) { proxy ->
                        try {
                            if (stopped.get()) return@setAnalyzer
                            val decoder = reader ?: ProductBarcodeReader().also { reader = it }
                            val result = decoder.read(proxy)
                            val code = gate.observe(result, SystemClock.elapsedRealtime())
                            failures = 0
                            main.execute {
                                if (!stopped.get()) {
                                    multiple = result.ambiguous
                                    if (code != null && stopped.compareAndSet(false, true)) onFound(code)
                                }
                            }
                        } catch (_: Exception) {
                            if (++failures >= 4) main.execute {
                                if (stopped.compareAndSet(false, true)) failure = true
                            }
                        } finally {
                            proxy.close()
                        }
                    }
                } catch (_: Exception) {
                    failure = true
                }
            }, main)
        }
        onDispose {
            stopped.set(true)
            view.previewStreamState.removeObserver(streamObserver)
            analysis.clearAnalyzer()
            if (torch) camera?.cameraControl?.enableTorch(false)
            provider?.unbind(preview, analysis)
            worker.execute { reader?.close() }
            worker.shutdown()
        }
    }

    val landscape = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val accent = MaterialTheme.colorScheme.secondary
    Box(Modifier.fillMaxWidth().height(if (landscape) 174.dp else 248.dp)
        .clip(RoundedCornerShape(16.dp)).background(Color.Black)) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize().pointerInput(view) { detectTapGestures { focus(it.x, it.y) } }) {
            val margin = size.width * .06f
            val inset = size.height * .25f
            val shade = Color.Black.copy(alpha = .48f)
            drawRect(shade, size = DrawSize(size.width, inset))
            drawRect(shade, Offset(0f, size.height - inset), DrawSize(size.width, inset))
            drawRect(shade, Offset(0f, inset), DrawSize(margin, inset * 2))
            drawRect(shade, Offset(size.width - margin, inset), DrawSize(margin, inset * 2))
            for (sign in listOf(-1, 1)) for (direction in listOf(-1, 1)) {
                val corner = Offset(center.x + sign * (center.x - margin), center.y + direction * inset)
                drawLine(accent, corner, corner - Offset(sign * 20.dp.toPx(), 0f), 3.dp.toPx())
                drawLine(accent, corner, corner - Offset(0f, direction * 20.dp.toPx()), 3.dp.toPx())
            }
        }
        Text("Toca para enfocar", color = Color.White, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp))
        val current = camera
        if (current != null && (current.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f) >= 2f) {
            TextButton(onClick = {
                val requested = !closeUp
                val task = current.cameraControl.setZoomRatio(if (requested) 2f else 1f)
                task.addListener({
                    if (runCatching { task.get() }.isSuccess) {
                        closeUp = requested
                        focus(view.width / 2f, view.height / 2f)
                    }
                }, ContextCompat.getMainExecutor(context))
            }, modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White, containerColor = Color.Black.copy(.62f))) {
                Text(if (closeUp) "Volver a 1×" else "Acercar 2×")
            }
        }
        if (current?.cameraInfo?.hasFlashUnit() == true) {
            TextButton(onClick = {
                val enable = !torch
                val task = current.cameraControl.enableTorch(enable)
                task.addListener({ torch = runCatching { task.get(); enable }.getOrDefault(false) },
                    ContextCompat.getMainExecutor(context))
            }, modifier = Modifier.align(Alignment.TopEnd).padding(end = 6.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = Color.White, containerColor = Color.Black.copy(.62f))) {
                Text(if (torch) "Apagar luz" else "Encender luz")
            }
        }
    }
    if (failure) {
        Text("No se pudo leer la cámara.", color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = retry) { Text("Reintentar") }
    } else {
        Text(when {
            multiple -> "Hay dos códigos en el centro. Acerca la cámara a uno solo."
            ignore != null -> "Apunta a otro código o pulsa Repetir el último producto."
            slow -> "Acerca el envase sin cortar las barras. Si hay reflejos, inclínalo un poco."
            else -> "Centra un solo código entre las marcas amarillas."
        }, style = MaterialTheme.typography.bodyMedium, minLines = 2)
    }
}
