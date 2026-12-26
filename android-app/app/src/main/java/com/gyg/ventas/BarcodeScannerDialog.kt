package com.gyg.ventas

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
internal fun BarcodeScannerDialog(onBarcode: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var permissionDenied by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf("") }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    val scanned = remember { AtomicBoolean(false) }
    val candidateValue = remember { AtomicReference<String?>(null) }
    val candidateFrames = remember { AtomicInteger(0) }
    val candidateSince = remember { AtomicLong(0L) }
    val boundCamera = remember { AtomicReference<Camera?>(null) }
    var detectedBarcode by remember { mutableStateOf<String?>(null) }
    val currentOnBarcode by rememberUpdatedState(onBarcode)
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }
    LaunchedEffect(Unit) { if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }

    val scanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_ITF
            ).build()
        BarcodeScanning.getClient(options)
    }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(scanner, cameraExecutor) { onDispose { scanner.close(); cameraExecutor.shutdown() } }
    DisposableEffect(previewView, hasPermission, lifecycleOwner) {
        val view = previewView
        var provider: ProcessCameraProvider? = null
        var disposed = false
        var bound = emptyArray<androidx.camera.core.UseCase>()
        if (view != null && hasPermission) {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (disposed) return@addListener
                try {
                    provider = future.get()
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                            .setResolutionStrategy(ResolutionStrategy(Size(960, 540),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                            .build())
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    analysis.setAnalyzer(cameraExecutor) { proxy ->
                        if (scanned.get()) {
                            proxy.close()
                            return@setAnalyzer
                        }
                        val mediaImage = proxy.image
                        if (mediaImage == null) {
                            proxy.close()
                        } else {
                            val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
                            scanner.process(image)
                                .addOnSuccessListener { barcodes ->
                                    if (!disposed && !scanned.get()) {
                                        val rotated = proxy.imageInfo.rotationDegrees % 180 != 0
                                        val frameWidth = (if (rotated) proxy.height else proxy.width).toFloat()
                                        val frameHeight = (if (rotated) proxy.width else proxy.height).toFloat()
                                        val centerCandidate = barcodes.mapNotNull { barcode ->
                                            val value = barcode.rawValue?.takeIf(String::isNotBlank) ?: return@mapNotNull null
                                            val bounds = barcode.boundingBox ?: return@mapNotNull null
                                            val x = bounds.exactCenterX() / frameWidth
                                            val y = bounds.exactCenterY() / frameHeight
                                            // Mantiene la lectura dentro del recuadro visual más estrecho.
                                            if (x !in 0.29f..0.71f || y !in 0.29f..0.71f) return@mapNotNull null
                                            val distance = kotlin.math.abs(x - 0.5f) + kotlin.math.abs(y - 0.5f)
                                            value to distance
                                        }.minByOrNull { it.second }?.first
                                        val now = System.currentTimeMillis()
                                        if (centerCandidate == null) {
                                            candidateValue.set(null)
                                            candidateFrames.set(0)
                                            candidateSince.set(0L)
                                        } else if (candidateValue.get() == centerCandidate) {
                                            val frames = candidateFrames.incrementAndGet()
                                            if (frames >= 2 && now - candidateSince.get() >= 280L && scanned.compareAndSet(false, true)) {
                                                detectedBarcode = centerCandidate
                                            }
                                        } else {
                                            candidateValue.set(centerCandidate)
                                            candidateFrames.set(1)
                                            candidateSince.set(now)
                                        }
                                    }
                                }
                                .addOnCompleteListener { proxy.close() }
                        }
                    }
                    bound = arrayOf(preview, analysis)
                    val camera = provider?.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    boundCamera.set(camera)
                    if (view.width > 0 && view.height > 0) {
                        val point = view.meteringPointFactory.createPoint(view.width / 2f, view.height / 2f)
                        camera?.cameraControl?.startFocusAndMetering(
                            FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                .setAutoCancelDuration(2, TimeUnit.SECONDS)
                                .build()
                        )
                    }
                } catch (e: Exception) {
                    cameraError = e.localizedMessage ?: "No se pudo iniciar la cámara."
                }
            }, ContextCompat.getMainExecutor(context))
        }
        onDispose {
            disposed = true
            boundCamera.set(null)
            provider?.unbind(*bound)
        }
    }

    val landscape = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Escanear código", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (hasPermission) {
                    Box(
                        Modifier.fillMaxWidth().height(if (landscape) 150.dp else 248.dp)
                            .clip(RoundedCornerShape(16.dp)).background(Color.Black)
                            .pointerInput(previewView) {
                                detectTapGestures { tap ->
                                    val view = previewView ?: return@detectTapGestures
                                    val point = view.meteringPointFactory.createPoint(tap.x, tap.y)
                                    boundCamera.get()?.cameraControl?.startFocusAndMetering(
                                        FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                            .setAutoCancelDuration(2, TimeUnit.SECONDS)
                                            .build()
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { ctx -> PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER; implementationMode = PreviewView.ImplementationMode.COMPATIBLE }.also { previewView = it } },
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(color = Color.Transparent, shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(2.dp, MaterialTheme.colorScheme.secondary),
                            modifier = Modifier.fillMaxWidth(.85f).height(if (landscape) 92.dp else 120.dp)) {}
                        if (!landscape && detectedBarcode == null) {
                            Text("Toca para enfocar", color = Color.White, style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
                                    .background(Color.Black.copy(alpha = .72f), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 12.dp, vertical = 5.dp))
                        }
                    }
                    if (detectedBarcode == null) {
                        Text("Centra un solo código de barras dentro del recuadro.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Text(detectedBarcode.orEmpty(), fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                        Text("Comprueba el código antes de usarlo.", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text(if (permissionDenied) "Se necesita permiso de cámara para leer los códigos. Actívalo y vuelve a intentarlo." else "Solicitando permiso de cámara…")
                    if (permissionDenied) TextButton(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Permitir cámara") }
                }
                if (cameraError.isNotBlank()) Text(cameraError, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            if (detectedBarcode == null) TextButton(onClick = onDismiss) { Text("Cerrar") }
            else Button(onClick = { detectedBarcode?.let(currentOnBarcode) }) { Text("Usar este código") }
        },
        dismissButton = {
            if (detectedBarcode != null) TextButton(onClick = {
                scanned.set(false)
                detectedBarcode = null
                candidateValue.set(null)
                candidateFrames.set(0)
                candidateSince.set(0L)
            }) { Text("Repetir") }
        }
    )
}
