package com.gyg.ventas

import java.nio.ByteBuffer
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test

class BarcodeReaderTest {
    @Test fun validatesRetailCodesWithoutDroppingZeros() {
        assertTrue(validGtin("5901234123457", 13))
        assertTrue(validGtin("12345670", 8))
        assertTrue(validGtin("036000291452", 12))
        assertFalse(validGtin("5901234123456", 13))
        assertFalse(validGtin("1234567X", 8))
        assertFalse(validGtin("36000291452", 12))
    }

    @Test fun centeredMeaningOneCodeAndNeverAnAdjacentLabel() {
        val center = LabelCode("A", .5f, .51f)
        val other = LabelCode("B", .63f, .39f)
        val outside = LabelCode("C", .5f, .76f)
        assertNull(centeredCode(listOf(outside)).code)
        assertEquals("A", centeredCode(listOf(center, center, outside)).code)
        assertEquals(ScanResult(ambiguous = true), centeredCode(listOf(center, other)))
    }

    @Test fun needsTwoMatchingFramesAfterFocusOrAmbiguity() {
        val state = BarcodeStability()
        val first = ScanResult("A")
        val second = ScanResult("B")
        assertNull(state.observe(first, 0))
        assertNull(state.observe(first, 60))
        assertNull(state.observe(ScanResult(), 100))
        assertEquals("A", state.observe(first, 180))
        assertNull(state.observe(second, 240))
        assertNull(state.observe(ScanResult(ambiguous = true), 330))
        assertNull(state.observe(second, 460))
        assertNull(state.observe(second, 1400))
        assertEquals("B", state.observe(second, 1610))
    }

    @Test fun viewportAndStripeUseSameCoordinatesAfterRotation() {
        val visible = ScanArea(61, 95, 478, 608)
        val strip = visible.strip(true)
        assertEquals(0, strip.width % 2 + strip.height % 2 + strip.x % 2 + strip.y % 2)
        assertEquals(ScanArea(97, 61, 608, 478), visible.upright(600, 800, 90))
        assertEquals(ScanArea(61, 97, 478, 608), visible.upright(600, 800, 180))
        assertEquals(ScanArea(95, 61, 608, 478), visible.upright(600, 800, 270))
        for (angle in listOf(0, 90, 180, 270)) {
            val original = visible.upright(600, 800, angle)
            val center = visible.strip(angle % 180 != 0).upright(600, 800, angle)
            assertTrue(abs(original.width - center.width) <= 2)
            assertTrue(abs(original.y + original.height / 2 - center.y - center.height / 2) <= 1)
        }
    }

    @Test fun distinguishesNearlyEqualLuminanceUsingBothChromaPlanes() {
        // Neutral luminance is indistinguishable, only one UV plane contains the bars.
        val width = 320
        val height = 100
        val padded = 348
        val empty = ByteBuffer.allocate(padded * height + 3).apply { position(3) }
        val bars = ByteBuffer.allocate(padded * height / 2 + 7).apply { position(7) }
        for (y in 0 until height / 2) for (x in 0 until width / 2) {
            bars.put(7 + y * padded + 2 * x, (if (x % 4 < 2) 125 else 180).toByte())
        }
        val flat = ScanPlane(empty, padded, 1)
        val color = ScanPlane(bars, padded, 2)
        val area = ScanArea(0, 0, width, height)
        val contrast = BarcodeContrast()
        for (planes in listOf(listOf(flat, color, flat), listOf(flat, flat, color))) {
            val direct = contrast.enhance(planes, area, false, false)!!
            assertTrue((direct[120].toInt() and 255) < 30)
            assertTrue((direct[124].toInt() and 255) > 220)
            assertTrue(direct.drop(width * height).all { it == 128.toByte() })
            val inverse = contrast.enhance(planes, area, false, true)!!
            assertTrue((inverse[120].toInt() and 255) > 220)
            assertTrue((inverse[124].toInt() and 255) < 30)
        }
        assertEquals(7, bars.position())
        assertNull(contrast.enhance(listOf(flat, flat, flat), area, false, false))
    }

    @Test fun recoversTwoPixelModulesBetweenEqualBrightnessInks() {
        for (angle in listOf(0, 90, 180, 270)) {
            val label = SyntheticLabel(0xff0000, 0x008200, angle, pixelsPerModule = 2)
            val vertical = angle % 180 != 0
            val strip = label.strip
            val bytes = BarcodeContrast().enhance(label.planes, strip, vertical, invert = false, sharpenChroma = true)!!
            val row = (220..419).map { i ->
                val index = if (vertical) i * strip.width + strip.width / 2 else i + strip.width * (strip.height / 2)
                (bytes[index].toInt() and 255) > 170
            }
            // The standard EAN-13 pattern has 30 bars, each contributing two edges.
            assertEquals(60, row.zipWithNext().count { (a, b) -> a != b })
        }
    }

    @Test fun retainsStripesWithShadowsBlurAndRotation() {
        for ((ink, paper) in listOf(0xff0000 to 0x008200, 0xfff576 to 0xfbf9fc,
            0xc9c9c9 to 0xdedede, 0xfffbbb to 0x101010)) {
            for (angle in listOf(0, 90, 180, 270)) {
                val label = SyntheticLabel(ink, paper, angle, shading = 65, noise = 1, blur = true)
                val sideways = angle % 180 != 0
                val strip = label.strip
                val original = label.bytes.clone()
                val result = BarcodeContrast().enhance(label.planes, strip, sideways, false)!!
                assertArrayEquals(original, label.bytes)
                assertEquals(strip.width * strip.height * 3 / 2, result.size)
                val values = (130..509).map { n ->
                    val index = if (sideways) n * strip.width + strip.width / 2 else n + strip.width * (strip.height / 2)
                    result[index].toInt() and 255
                }
                assertTrue(values.max() - values.min() > 140)
                assertTrue(values.zipWithNext().count { (a, b) -> (a > 145) != (b > 145) } >= 45)
            }
        }
    }

    @Test fun automaticPolarityKeepsGuardBarsDarkWithOppositeInks() {
        for ((ink, paper) in listOf(0xff0000 to 0x008200, 0x008200 to 0xff0000,
            0x101010 to 0xfafafa, 0xfafafa to 0x101010)) {
            for (angle in listOf(0, 90, 180, 270)) {
                val label = SyntheticLabel(ink, paper, angle)
                val rotated = angle % 180 != 0
                val area = label.strip
                val frame = BarcodeContrast().enhance(label.planes, area, rotated,
                    invert = false, autoPolarity = true)!!
                fun at(x: Int) = frame[if (rotated) x * area.width + area.width / 2
                    else area.height / 2 * area.width + x].toInt() and 255
                // The fixture starts with the 101 guard at x=130. Use the middle of each stripe.
                assertTrue("angle=$angle ink=$ink", at(132) < at(136) && at(140) < at(136))
            }
        }
    }
}
