package com.gyg.ventas

internal data class LabelCode(val value: String, val x: Float, val y: Float)
internal data class ScanResult(val code: String? = null, val ambiguous: Boolean = false)

internal fun centeredCode(labels: List<LabelCode>): ScanResult {
    val matches = labels.filter { it.x in 0.23f..0.77f && it.y in 0.25f..0.75f }
        .map { it.value }.distinct()
    return ScanResult(matches.singleOrNull(), matches.size > 1)
}

internal fun validGtin(code: String, length: Int): Boolean {
    if (code.length != length || code.any { it !in '0'..'9' }) return false
    var sum = 0
    for (i in code.indices) {
        val weight = if ((length - i) % 2 == 0) 3 else 1
        sum += (code[i] - '0') * weight
    }
    return sum % 10 == 0
}

/** Only accept matching readings from distinct camera frames. A brief reflection may hide one. */
internal class BarcodeStability(private val ignore: String? = null) {
    private val alternative = ignore?.let(::equivalentGtin)
    private var previous: String? = null
    private var firstAt = 0L
    private var lastAt = 0L

    fun observe(result: ScanResult, now: Long): String? {
        if (result.ambiguous || now - lastAt > 700L) previous = null
        if (result.ambiguous) return null
        val code = result.code ?: return null
        if (code == ignore || code == alternative) {
            previous = null
            return null
        }
        lastAt = now
        if (code != previous) {
            previous = code
            firstAt = now
            return null
        }
        return code.takeIf { now - firstAt >= 170L }
    }
}
