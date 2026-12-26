package com.gyg.ventas

import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

@Composable
internal fun ReceiptCamera(cancel: () -> Unit, done: (InvoiceDraft) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(context) }
    val capture = remember { ImageCapture.Builder().build() }
    val executor = ContextCompat.getMainExecutor(context)
    var message by remember { mutableStateOf("Encuadra el proveedor y el total") }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        val preview = Preview.Builder().build()
        var provider: ProcessCameraProvider? = null
        var disposed = false
        future.addListener({
            if (!disposed) try {
                provider = future.get()
                preview.setSurfaceProvider(view.surfaceProvider)
                provider!!.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                ready = true
            } catch (_: Exception) { message = "Cámara no disponible" }
        }, executor)
        onDispose { disposed = true; ready = false; provider?.unbind(preview, capture) }
    }
    Dialog(onDismissRequest = cancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                AndroidView(factory = { view }, modifier = Modifier.fillMaxWidth().weight(1f))
                Text(if (busy) "Leyendo factura…" else message)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    TextButton(onClick = cancel) { Text("Cancelar") }
                    Button(enabled = ready && !busy, onClick = {
                        busy = true
                        capture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                            override fun onError(exception: ImageCaptureException) {
                                busy = false
                                message = "No se pudo capturar. Intenta otra vez."
                            }
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val reader = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                                try {
                                    val frame = InputImage.fromBitmap(image.toBitmap(), image.imageInfo.rotationDegrees)
                                    reader.process(frame).addOnCompleteListener { task ->
                                        reader.close()
                                        busy = false
                                        if (ready && task.isSuccessful) done(readInvoice(task.result))
                                        else message = "No se pudo leer. Intenta otra vez."
                                    }
                                } catch (_: Exception) {
                                    reader.close()
                                    busy = false
                                    message = "Repite la captura con buena luz."
                                } finally { image.close() }
                            }
                        })
                    }) { Text("Leer factura") }
                }
            }
        }
    }
}
