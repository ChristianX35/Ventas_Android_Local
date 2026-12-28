package com.gyg.ventas

import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

/** Used only on the serial camera worker. Do not return image buffers until processing completes. */
internal class ProductBarcodeReader : AutoCloseable {
    private val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E, Barcode.FORMAT_CODE_128, Barcode.FORMAT_ITF)
        .build())
    private val contrast = BarcodeContrast()
    private var lastRetry = 0L
    private var mode = 0

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    fun read(proxy: ImageProxy): ScanResult {
        val media = proxy.image ?: return ScanResult()
        val crop = proxy.cropRect
        val viewport = ScanArea(crop.left, crop.top, crop.width(), crop.height())
        val planes = proxy.planes.map { ScanPlane(it.buffer.duplicate(), it.rowStride, it.pixelStride) }
        return read(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees), viewport, planes)
    }

    fun read(input: InputImage, viewport: ScanArea, planes: List<ScanPlane>): ScanResult {
        val angle = input.rotationDegrees
        val visible = viewport.upright(input.width, input.height, angle)
        val original = decode(input, visible)
        if (original.code != null || original.ambiguous) {
            mode = 0
            return original
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastRetry < 110L) return original
        lastRetry = now
        val sideways = angle % 180 != 0
        val strip = viewport.strip(sideways)
        val bytes = contrast.enhance(planes, strip, sideways,
            invert = mode % 2 == 1, sharpenChroma = mode >= 2, autoPolarity = true) ?: return original
        val retry = InputImage.fromByteArray(bytes, strip.width, strip.height, angle, InputImage.IMAGE_FORMAT_NV21)
        val region = strip.upright(input.width, input.height, angle)
        val result = decode(retry, visible, region.x, region.y)
        // Keep a working polarity for subsequent confirmations of the same label.
        if (result.code == null) mode = (mode + 1) % 4
        return result
    }

    private fun decode(image: InputImage, visible: ScanArea, dx: Int = 0, dy: Int = 0): ScanResult {
        val labels = Tasks.await(scanner.process(image))
        return centeredCode(labels.mapNotNull { barcode ->
            val value = barcode.rawValue?.takeIf {
                it.isNotBlank() && it.length <= 32 && it.none(Char::isISOControl)
            } ?: return@mapNotNull null
            val valid = when (barcode.format) {
                Barcode.FORMAT_EAN_13 -> validGtin(value, 13)
                Barcode.FORMAT_EAN_8 -> validGtin(value, 8)
                Barcode.FORMAT_UPC_A -> validGtin(value, 12)
                // UPC-E has its own compressed check digit. Keep ML Kit's decoded value intact.
                else -> true
            }
            if (!valid) return@mapNotNull null
            val box = barcode.boundingBox ?: return@mapNotNull null
            LabelCode(value, (box.exactCenterX() + dx - visible.x) / visible.width,
                (box.exactCenterY() + dy - visible.y) / visible.height)
        })
    }

    override fun close() = scanner.close()
}
