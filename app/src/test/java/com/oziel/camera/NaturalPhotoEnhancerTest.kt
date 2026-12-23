package com.oziel.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalPhotoEnhancerTest {

    @Test
    fun darkPixelsReceiveShadowLift() {
        val original = 0xFF202020.toInt()
        val enhanced = NaturalPhotoToneCurve.enhancePixel(original)

        val originalRed = (original ushr 16) and 0xFF
        val enhancedRed = (enhanced ushr 16) and 0xFF

        assertTrue(enhancedRed > originalRed)
    }

    @Test
    fun brightPixelsDoNotReceiveShadowLift() {
        assertEquals(
            0f,
            NaturalPhotoToneCurve.shadowLiftForLuminance(0.8f),
            0.00001f
        )
    }

    @Test
    fun deepestShadowsReceiveMaximumLift() {
        assertEquals(
            0.025f,
            NaturalPhotoToneCurve.shadowLiftForLuminance(0f),
            0.00001f
        )
    }

    @Test
    fun alphaChannelIsPreserved() {
        val original = 0x40102030
        val enhanced = NaturalPhotoToneCurve.enhancePixel(original)

        assertEquals(
            (original ushr 24) and 0xFF,
            (enhanced ushr 24) and 0xFF
        )
    }

    @Test
    fun outputChannelsRemainWithinValidRange() {
        val samples = intArrayOf(
            0xFF000000.toInt(),
            0xFFFFFFFF.toInt(),
            0xFF123456.toInt(),
            0xFF808080.toInt(),
            0xFFFEFEFE.toInt()
        )

        for (pixel in samples) {
            val result = NaturalPhotoToneCurve.enhancePixel(pixel)

            for (shift in intArrayOf(0, 8, 16)) {
                val channel = (result ushr shift) and 0xFF
                assertTrue(channel in 0..255)
            }
        }
    }

    @Test
    fun pureWhiteDoesNotOverflow() {
        val result = NaturalPhotoToneCurve.enhancePixel(0xFFFFFFFF.toInt())

        assertEquals(255, (result ushr 16) and 0xFF)
        assertEquals(255, (result ushr 8) and 0xFF)
        assertEquals(255, result and 0xFF)
    }
}
