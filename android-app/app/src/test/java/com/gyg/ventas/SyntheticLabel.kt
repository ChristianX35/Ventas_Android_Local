package com.gyg.ventas

import java.nio.ByteBuffer

/** Offline camera fixture. Known EAN-13 and EAN-8; no photos or store data. */
internal class SyntheticLabel(
    ink: Int,
    paper: Int,
    val angle: Int = 0,
    val code: String = "5901234123457",
    pixelsPerModule: Int = 4,
    shading: Int = 0,
    slant: Int = 0,
    noise: Int = 0,
    blur: Boolean = false,
    val offsetY: Int = 0
) {
    private val rotated = angle % 180 != 0
    val width = if (rotated) 480 else 640
    val height = if (rotated) 640 else 480
    val viewport = ScanArea(0, 0, width, height)
    val bytes = ByteArray(width * height * 3 / 2)
    val planes: List<ScanPlane>
    val strip = viewport.strip(rotated)

    init {
        val pattern = encode(code)
        val start = (640 - pattern.length * pixelsPerModule) / 2
        val yuv = listOf(paper, ink).map { rgb ->
            val r = (rgb shr 16) and 255
            val g = (rgb shr 8) and 255
            val b = rgb and 255
            intArrayOf(16 + ((66 * r + 129 * g + 25 * b + 128) shr 8),
                128 + ((-38 * r - 74 * g + 112 * b + 128) shr 8),
                128 + ((112 * r - 94 * g - 18 * b + 128) shr 8))
        }
        val random = java.util.Random(71)
        fun isInk(x: Int): Int = if (x >= 0 && x < pixelsPerModule * pattern.length &&
            pattern[x / pixelsPerModule] == '1') 1 else 0
        for (row in 0 until height step 2) for (col in 0 until width step 2) {
            var cb = 0
            var cr = 0
            for (j in 0..1) for (i in 0..1) {
                val x = when (angle) { 90 -> height - row - j - 1; 180 -> width - col - i - 1
                    270 -> row + j; else -> col + i }
                val y = when (angle) { 90 -> col + i; 180 -> height - row - j - 1
                    270 -> width - col - i - 1; else -> row + j }
                val pos = x - start - (y - 240) * slant / 160
                val mix = when {
                    y - offsetY !in 156..323 -> 0
                    blur -> isInk(pos - 1) + 2 * isInk(pos) + isInk(pos + 1)
                    else -> isInk(pos) * 4
                }
                fun channel(k: Int) = ((4 - mix) * yuv[0][k] + mix * yuv[1][k]) / 4
                val grain = if (noise > 0) random.nextInt(2 * noise + 1) - noise else 0
                val yy = channel(0) + (x - 320) * shading / 640 + grain
                bytes[(row + j) * width + col + i] = yy.coerceIn(0, 255).toByte()
                cb += channel(1)
                cr += channel(2)
            }
            val index = width * height + row / 2 * width + col
            bytes[index] = (cr / 4).toByte()
            bytes[index + 1] = (cb / 4).toByte()
        }
        fun buffer(index: Int) = ByteBuffer.wrap(bytes).apply { position(index) }
        planes = listOf(ScanPlane(buffer(0), width, 1), ScanPlane(buffer(width * height + 1), width, 2),
            ScanPlane(buffer(width * height), width, 2))
    }

    private fun encode(value: String): String {
        val patterns = listOf("0001101", "0011001", "0010011", "0111101", "0100011",
            "0110001", "0101111", "0111011", "0110111", "0001011")
        fun inverse(pattern: String) = pattern.map { if (it == '0') '1' else '0' }.joinToString("")
        val parity = when (value) {
            "5901234123457" -> "LGGLLG"
            "12345670" -> "LLLL"
            else -> error("Unknown test code")
        }
        val digits = value.takeLast(2 * parity.length)
        return buildString {
            append("101")
            parity.forEachIndexed { i, char ->
                val bits = patterns[digits[i] - '0']
                append(if (char == 'G') inverse(bits).reversed() else bits)
            }
            append("01010")
            digits.takeLast(parity.length).forEach { append(inverse(patterns[it - '0'])) }
            append("101")
        }
    }
}
