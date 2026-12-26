package net.matsudamper.allintoolscreensaver.feature.imageposition

import android.graphics.Bitmap
import androidx.core.graphics.scale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 輪郭・肌色・彩度から注目度を求める。係数は smartcrop.js の既定値
 * https://github.com/jwagner/smartcrop.js
 */
class SaliencyAnalyzer {
    fun analyze(bitmap: Bitmap): SaliencyProfile {
        val ratio = ANALYZE_SIZE.toFloat() / max(bitmap.width, bitmap.height)
        val width = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val height = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        val scaled = bitmap.scale(width, height)
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        if (scaled !== bitmap) scaled.recycle()
        return analyze(pixels = pixels, width = width, height = height)
    }

    fun analyze(pixels: IntArray, width: Int, height: Int): SaliencyProfile {
        val luminance = FloatArray(pixels.size) { index ->
            val color = pixels[index]
            0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue
        }
        val columns = FloatArray(width)
        val rows = FloatArray(height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val index = y * width + x
                val hasAllNeighbors = x in 1 until width - 1 && y in 1 until height - 1
                val detail = if (hasAllNeighbors) {
                    abs(
                        luminance[index] * 4 -
                            luminance[index - 1] - luminance[index + 1] -
                            luminance[index - width] - luminance[index + width],
                    ).coerceAtMost(1f)
                } else {
                    0f
                }
                val score = score(color = pixels[index], luminance = luminance[index], detail = detail)
                columns[x] += score
                rows[y] += score
            }
        }
        return SaliencyProfile(columns = columns.toList(), rows = rows.toList())
    }

    private fun score(color: Int, luminance: Float, detail: Float): Float {
        val skin = skinScore(color = color, luminance = luminance)
        val saturation = saturationScore(color = color, luminance = luminance)
        return detail * DETAIL_WEIGHT +
            skin * (detail + SKIN_BIAS) * SKIN_WEIGHT +
            saturation * (detail + SATURATION_BIAS) * SATURATION_WEIGHT
    }

    private fun skinScore(color: Int, luminance: Float): Float {
        if (luminance < SKIN_MIN_LUMINANCE) return 0f
        val red = color.red
        val green = color.green
        val blue = color.blue
        val magnitude = sqrt(red * red + green * green + blue * blue)
        if (magnitude <= 0f) return 0f
        val redDistance = red / magnitude - SKIN_RED
        val greenDistance = green / magnitude - SKIN_GREEN
        val blueDistance = blue / magnitude - SKIN_BLUE
        val similarity = 1 - sqrt(
            redDistance * redDistance + greenDistance * greenDistance + blueDistance * blueDistance,
        )
        return ((similarity - SKIN_THRESHOLD) / (1 - SKIN_THRESHOLD)).coerceAtLeast(0f)
    }

    private fun saturationScore(color: Int, luminance: Float): Float {
        if (luminance !in SATURATION_MIN_LUMINANCE..SATURATION_MAX_LUMINANCE) return 0f
        val maximum = max(color.red, max(color.green, color.blue))
        val minimum = min(color.red, min(color.green, color.blue))
        if (maximum == minimum) return 0f
        val sum = maximum + minimum
        val saturation = (maximum - minimum) / if (sum > 1f) 2 - sum else sum
        return ((saturation - SATURATION_THRESHOLD) / (1 - SATURATION_THRESHOLD)).coerceAtLeast(0f)
    }

    private val Int.red: Float get() = ((this shr 16) and 0xFF) / 255f
    private val Int.green: Float get() = ((this shr 8) and 0xFF) / 255f
    private val Int.blue: Float get() = (this and 0xFF) / 255f

    companion object {
        private const val ANALYZE_SIZE = 160
        private const val DETAIL_WEIGHT = 0.2f
        private const val SKIN_RED = 0.78f
        private const val SKIN_GREEN = 0.57f
        private const val SKIN_BLUE = 0.44f
        private const val SKIN_BIAS = 0.01f
        private const val SKIN_MIN_LUMINANCE = 0.2f
        private const val SKIN_THRESHOLD = 0.8f
        private const val SKIN_WEIGHT = 1.8f
        private const val SATURATION_MIN_LUMINANCE = 0.05f
        private const val SATURATION_MAX_LUMINANCE = 0.9f
        private const val SATURATION_THRESHOLD = 0.4f
        private const val SATURATION_BIAS = 0.2f
        private const val SATURATION_WEIGHT = 0.1f
    }
}

data class SaliencyProfile(
    val columns: List<Float>,
    val rows: List<Float>,
)
