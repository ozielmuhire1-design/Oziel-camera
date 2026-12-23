package com.oziel.camera

import kotlin.math.roundToInt

/**
 * Pure Kotlin pixel mathematics for natural photo enhancement.
 * Contains no Android dependencies, so it can be JVM-tested.
 */
internal object NaturalPhotoToneCurve {

    private const val CONTRAST = 1.025f
    private const val MAX_SHADOW_LIFT = 0.025f
    private const val SHADOW_LIMIT = 0.45f

    fun enhancePixel(pixel: Int): Int {
        val alpha = (pixel ushr 24) and 0xFF
        val red = (pixel ushr 16) and 0xFF
        val green = (pixel ushr 8) and 0xFF
        val blue = pixel and 0xFF

        val luminance = (
            0.2126f * red +
            0.7152f * green +
            0.0722f * blue
        ) / 255f

        val shadowFactor = if (luminance < SHADOW_LIMIT) {
            1f - luminance / SHADOW_LIMIT
        } else {
            0f
        }

        val lift = MAX_SHADOW_LIFT * shadowFactor

        val newRed = adjustChannel(red, lift)
        val newGreen = adjustChannel(green, lift)
        val newBlue = adjustChannel(blue, lift)

        return (alpha shl 24) or
            (newRed shl 16) or
            (newGreen shl 8) or
            newBlue
    }

    fun shadowLiftForLuminance(luminance: Float): Float {
        val factor = if (luminance < SHADOW_LIMIT) {
            1f - luminance / SHADOW_LIMIT
        } else {
            0f
        }
        return MAX_SHADOW_LIFT * factor
    }

    private fun adjustChannel(value: Int, shadowLift: Float): Int {
        val normalized = value / 255f
        val contrasted = (normalized - 0.5f) * CONTRAST + 0.5f
        val lifted = contrasted + shadowLift

        return (lifted * 255f)
            .roundToInt()
            .coerceIn(0, 255)
    }
}
