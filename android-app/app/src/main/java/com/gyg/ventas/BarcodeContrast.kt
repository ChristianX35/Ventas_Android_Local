package com.gyg.ventas

import java.nio.ByteBuffer
import kotlin.math.abs

/** Coordinates in the camera buffer, before CameraX rotates it for display. */
internal data class ScanArea(val x: Int, val y: Int, val width: Int, val height: Int) {
    fun upright(frameWidth: Int, frameHeight: Int, rotation: Int): ScanArea = when (rotation) {
        90 -> ScanArea(frameHeight - y - height, x, height, width)
        180 -> ScanArea(frameWidth - x - width, frameHeight - y - height, width, height)
        270 -> ScanArea(y, frameWidth - x - width, height, width)
        else -> this
    }

    // Preserve the horizontal quiet zones. Align the crop to the 2x2 chroma grid.
    fun strip(sideways: Boolean): ScanArea {
        val dx = if (sideways) width / 5 else 0
        val dy = if (sideways) 0 else height / 5
        val left = (x + dx + 1) and -2
        val top = (y + dy + 1) and -2
        return ScanArea(left, top, (x + width - dx - left) and -2, (y + height - dy - top) and -2)
    }
}

/** Plane buffers may be interleaved (UV or VU), padded or start at a nonzero position. */
internal class ScanPlane(private val bytes: ByteBuffer, val rowStride: Int, val pixelStride: Int) {
    private val offset = bytes.position()
    fun value(x: Int, y: Int): Int =
        bytes.get(offset + y * rowStride + x * pixelStride).toInt() and 255
}

/**
 * Recover stripes that disappear in a grayscale camera preview. Y is full resolution;
 * Cb and Cr retain contrasts between equally bright inks. Sample at the same physical
 * spacing before picking a plane. No conversion of the full frame to RGB is needed.
 * One instance per serial analyzer. The output is reused after ML Kit finishes.
 */
internal class BarcodeContrast {
    private var nv21 = ByteArray(0)
    private var row = IntArray(0)

    fun enhance(
        planes: List<ScanPlane>, area: ScanArea, sideways: Boolean, invert: Boolean,
        sharpenChroma: Boolean = false, autoPolarity: Boolean = false
    ): ByteArray? {
        val length = if (sideways) area.height else area.width
        val rows = if (sideways) area.width else area.height
        if (length < 96 || rows < 32 || planes.size != 3) return null
        var best = 0
        var strength = 0L
        var gain = 1
        for (channel in 0..2) {
            val plane = planes[channel]
            val shift = if (channel == 0) 0 else 1
            var edges = 0
            var sum = 0L
            // A label border alone should not win over many faint, repeated bars.
            for (line in 2..6) {
                val across = rows * line / 8
                var previous = -1
                for (along in length / 10 until length * 9 / 10 step 2) {
                    val x = area.x + if (sideways) across else along
                    val y = area.y + if (sideways) along else across
                    val value = plane.value(x shr shift, y shr shift)
                    val change = abs(value - previous)
                    if (previous >= 0 && change >= 6) {
                        edges++
                        sum += change.coerceAtMost(90)
                    }
                    previous = value
                }
            }
            // Prefer the sharper Y samples when intensities are comparable.
            val score = if (channel == 0) sum * 5 / 4 else sum
            if (edges >= 40 && score > strength) {
                best = channel
                strength = score
                // A step spans both sides of the local mean; allow headroom for unbalanced bars.
                gain = (300L * edges / sum).toInt().coerceIn(2, 30)
            }
        }
        if (strength == 0L) return null

        val size = length * rows
        if (nv21.size != size + size / 2) nv21 = ByteArray(size + size / 2) { 128.toByte() }
        if (row.size < length) row = IntArray(length)
        val plane = planes[best]
        val shift = if (best == 0) 0 else 1
        val radius = (length / 22).coerceIn(12, 64)
        // The ink may be lighter than the paper in the selected Y, Cb or Cr plane.
        // Look at the entry/exit edges around quiet zones before trying the other polarity.
        val brightInk = autoPolarity && lightBars(plane, area, sideways, shift, (140 / gain).coerceIn(6, 32))
        val scale = if (invert != brightInk) -gain else gain

        for (line in 0 until rows) {
            val start = if (sideways) line else line * length
            val step = if (sideways) rows else 1
            if (shift == 1 && line % 2 == 1) {
                // Both rows share the same chroma samples in YUV_420_888.
                val previous = if (sideways) start - 1 else start - length
                for (i in 0 until length) nv21[start + i * step] = nv21[previous + i * step]
                continue
            }
            for (i in 0 until length) {
                val x = area.x + if (sideways) line else i
                val y = area.y + if (sideways) i else line
                row[i] = plane.value(x shr shift, y shr shift)
            }
            if (sharpenChroma && shift == 1) resolveChromaEdges(length)
            // Remove slow lighting changes across bottles with a sliding local mean.
            var sum = 0
            var left = 0
            var end = 0
            for (i in 0 until length) {
                while (end < length && end <= i + radius) sum += row[end++]
                if (left < i - radius) sum -= row[left++]
                val centered = row[i] - sum / (end - left)
                nv21[start + i * step] = (150 + centered * scale).coerceIn(0, 255).toByte()
            }
        }
        return nv21
    }

    private fun lightBars(plane: ScanPlane, area: ScanArea, sideways: Boolean, shift: Int, threshold: Int): Boolean {
        val length = if (sideways) area.height else area.width
        val rows = if (sideways) area.width else area.height
        val quiet = (length / 32).coerceIn(12, 48)
        var votes = 0
        for (line in 2..6) {
            val across = rows * line / 8
            var previous = 0
            var lastEdge = -1
            var opening = 0
            var closing = 0
            var edges = 0
            for (along in 0 until length step 2) {
                val x = area.x + if (sideways) across else along
                val y = area.y + if (sideways) along else across
                val value = plane.value(x shr shift, y shr shift)
                val delta = value - previous
                previous = value
                if (along == 0 || abs(delta) < threshold) continue
                if (lastEdge < 0 || along - lastEdge >= quiet) {
                    if (edges >= 16) votes += opening - closing
                    opening = delta.compareTo(0)
                    edges = 0
                }
                lastEdge = along
                closing = delta.compareTo(0)
                edges++
            }
            if (edges >= 16) votes += opening - closing
        }
        return votes > 0
    }

    // At two pixels per module a 4:2:0 sample can straddle two different bars.
    // Try removing that half-sample blur only after both normal polarities failed.
    // Equal neighbours reset the filter, preventing drift into the next edge.
    private fun resolveChromaEdges(length: Int) {
        var low = 255
        var high = 0
        for (i in 0 until length step 2) {
            low = minOf(low, row[i])
            high = maxOf(high, row[i])
        }
        if (high - low < 16) return
        val tolerance = (high - low) / 12
        var previous = row[0]
        for (i in 0 until length step 2) {
            val sample = row[i]
            val next = when {
                sample <= low + tolerance || sample >= high - tolerance -> sample
                else -> (sample * 2 - previous).coerceIn(low, high)
            }
            row[i] = previous
            row[i + 1] = next
            previous = next
        }
    }
}
