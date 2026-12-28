package com.gyg.ventas

import android.graphics.Bitmap
import androidx.core.graphics.scale
import android.util.Size
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private suspend fun scanReceipt(capture: ImageCapture): InvoiceDraft {
    // Keep the captured image in memory only. Do not block the UI while decoding the JPEG.
    val (bitmap, rotation) = capture.takePicture().use { image ->
        withContext(Dispatchers.Default) {
            image.toBitmap() to image.imageInfo.rotationDegrees
        }
    }
    return recognizeReceipt(bitmap, rotation)
}

internal suspend fun recognizeReceipt(bitmap: Bitmap, rotation: Int): InvoiceDraft =
    withContext(Dispatchers.Default) {
        // Camera rotation describes the phone, not the paper. Reuse one bitmap for all
        // attempts, never mixing the supplier of one reading with the amount of another.
        val side = maxOf(bitmap.width, bitmap.height)
        val scale = (1800 / side).coerceIn(1, 3)
        val input = if (scale == 1) bitmap else bitmap.scale(bitmap.width * scale, bitmap.height * scale)
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { reader ->
            suspend fun read(offset: Int): InvoiceDraft {
                val image = InputImage.fromBitmap(input, (rotation + offset) % 360)
                return readInvoice(reader.process(image).await())
            }
            var best = read(0)
            if (best.needsRotation()) {
                // A slow second pass must not lose the first, editable result.
                kotlinx.coroutines.withTimeoutOrNull(12_000L) {
                    for (angle in listOf(270, 90, 180)) {
                        val candidate = read(angle)
                        if (candidate.readingScore() > best.readingScore()) best = candidate
                        if (!best.needsRotation()) break
                    }
                }
            }
            best
        }
    }

@Composable
internal fun ReceiptCamera(cancel: () -> Unit, done: (InvoiceDraft) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    key(attempt) {
        ReceiptCapture(cancel, done, retry = { attempt++ })
    }
}

@Composable
private fun ReceiptCapture(cancel: () -> Unit, done: (InvoiceDraft) -> Unit, retry: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val view = remember { PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FIT_CENTER
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    } }
    val capture = remember {
        val resolution = ResolutionStrategy(Size(2560, 1920), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
        ImageCapture.Builder()
            .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(resolution).build())
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var streaming by remember { mutableStateOf(false) }
    var delayed by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    LaunchedEffect(streaming) {
        delayed = false
        if (!streaming) {
            delay(15_000)
            delayed = true
        }
    }
    val openingFailed = !streaming && (delayed || message.isNotBlank())
    DisposableEffect(owner, view) {
        val future = ProcessCameraProvider.getInstance(context)
        val preview = Preview.Builder().build()
        var provider: ProcessCameraProvider? = null
        var disposed = false
        val observer = androidx.lifecycle.Observer<PreviewView.StreamState> {
            streaming = it == PreviewView.StreamState.STREAMING
        }
        view.previewStreamState.observe(owner, observer)
        future.addListener({
            if (!disposed) try {
                val available = future.get()
                provider = available
                preview.setSurfaceProvider(view.surfaceProvider)
                camera = available.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
            } catch (_: Exception) {
                message = "No se pudo abrir la cámara. Revisa el permiso o añade el gasto manualmente."
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            view.previewStreamState.removeObserver(observer)
            if (torch) camera?.cameraControl?.enableTorch(false)
            provider?.unbind(preview, capture)
            camera = null
        }
    }
    Dialog(onDismissRequest = cancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF10251F)).safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = cancel) { Icon(Icons.Filled.Close, "Cancelar captura", tint = Color.White) }
                Text("Escanear factura", Modifier.weight(1f), color = Color.White,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (camera?.cameraInfo?.hasFlashUnit() == true) {
                    TextButton(enabled = !busy, onClick = {
                        torch = !torch
                        camera?.cameraControl?.enableTorch(torch)
                    }) { Text(if (torch) "Apagar luz" else "Encender luz", color = Color(0xFFFFD486)) }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).background(Color.Black),
                contentAlignment = Alignment.Center) {
                val ratio = if (maxWidth > maxHeight && LocalConfiguration.current.orientation ==
                    android.content.res.Configuration.ORIENTATION_LANDSCAPE) 4f / 3f else 3f / 4f
                Box(Modifier.aspectRatio(ratio)) {
                    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
                    Canvas(Modifier.fillMaxSize().pointerInput(camera, busy) {
                        detectTapGestures { point ->
                            if (!busy) {
                                val focus = view.meteringPointFactory.createPoint(point.x, point.y)
                                camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(focus).build())
                            }
                        }
                    }) {
                        val pad = 10.dp.toPx()
                        val length = 25.dp.toPx()
                        val color = Color(0xFFFFC255)
                        for (x in listOf(1, -1)) for (y in listOf(1, -1)) {
                            val corner = Offset(if (x == 1) pad else size.width - pad, if (y == 1) pad else size.height - pad)
                            drawLine(color, corner, corner + Offset(x * length, 0f), 3.dp.toPx())
                            drawLine(color, corner, corner + Offset(0f, y * length), 3.dp.toPx())
                        }
                    }
                }
                if (!streaming && !openingFailed) CircularProgressIndicator(color = Color.White)
            }
            Text(when {
                busy -> "Buscando proveedor, folio y total…"
                message.isNotEmpty() -> message
                openingFailed -> "La cámara no responde. Vuelve a abrirla o cierra para ingresar el gasto manualmente."
                !streaming -> "Abriendo la cámara…"
                else -> "Encuadra el folio y el total. Toca el papel para enfocar."
            }, Modifier.padding(horizontal = 20.dp, vertical = 14.dp), style = MaterialTheme.typography.bodyMedium,
                color = Color.White, textAlign = TextAlign.Center)
            Button(enabled = (streaming || openingFailed) && !busy, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)
                .fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary, disabledContainerColor = Color(0xFF38564C),
                    disabledContentColor = Color.White),
                onClick = {
                    if (openingFailed) {
                        retry()
                        return@Button
                    }
                    busy = true
                    scope.launch {
                        try {
                            view.display?.let { capture.targetRotation = it.rotation }
                            val draft = withTimeout(30_000) { scanReceipt(capture) }
                            done(draft)
                        } catch (_: TimeoutCancellationException) {
                            message = "La lectura tardó demasiado. Repite la foto o completa el gasto manualmente."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            message = "No se pudo leer. Mantén el teléfono quieto y vuelve a intentarlo."
                        } finally { busy = false }
                    }
                }) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                else GygGlyph("scan", MaterialTheme.colorScheme.onSecondary, 22.dp)
                Spacer(Modifier.width(9.dp))
                Text(when {
                    busy -> "Leyendo factura…"
                    openingFailed -> "Reabrir cámara"
                    else -> "Leer factura"
                }, fontWeight = FontWeight.Bold)
            }
        }
    }
}
