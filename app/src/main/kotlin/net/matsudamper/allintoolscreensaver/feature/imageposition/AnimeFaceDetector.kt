package net.matsudamper.allintoolscreensaver.feature.imageposition

import android.graphics.Bitmap
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession

class AnimeFaceDetector(modelFile: File) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment()
    private val session = OrtSession.SessionOptions().use { options ->
        environment.createSession(modelFile.absolutePath, options)
    }

    fun detect(bitmap: Bitmap): List<Face> {
        val inputWidth = alignToStride(bitmap.width)
        val inputHeight = alignToStride(bitmap.height)
        val shape = longArrayOf(1, 3, inputHeight.toLong(), inputWidth.toLong())
        val input = createInput(bitmap = bitmap, inputWidth = inputWidth, inputHeight = inputHeight)

        val candidates = OnnxTensor.createTensor(environment, input, shape).use { tensor ->
            session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                val output = result.get(0) as OnnxTensor
                parseOutput(
                    values = output.floatBuffer,
                    anchorCount = output.info.shape[2].toInt(),
                    imageWidth = bitmap.width,
                    imageHeight = bitmap.height,
                )
            }
        }
        return removeOverlaps(candidates)
    }

    override fun close() {
        session.close()
    }

    private fun alignToStride(size: Int): Int = (size + STRIDE - 1) / STRIDE * STRIDE

    private fun createInput(bitmap: Bitmap, inputWidth: Int, inputHeight: Int): FloatBuffer {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val planeSize = inputWidth * inputHeight
        val input = FloatArray(planeSize * 3) { PADDING_COLOR }
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val color = pixels[y * bitmap.width + x]
                val index = y * inputWidth + x
                input[index] = ((color shr 16) and 0xFF) / 255f
                input[planeSize + index] = ((color shr 8) and 0xFF) / 255f
                input[planeSize * 2 + index] = (color and 0xFF) / 255f
            }
        }
        return FloatBuffer.wrap(input)
    }

    private fun parseOutput(
        values: FloatBuffer,
        anchorCount: Int,
        imageWidth: Int,
        imageHeight: Int,
    ): List<Face> {
        return (0 until anchorCount).mapNotNull { anchor ->
            val score = values.get(anchorCount * 4 + anchor)
            if (score < SCORE_THRESHOLD) return@mapNotNull null
            val centerX = values.get(anchor)
            val centerY = values.get(anchorCount + anchor)
            val halfWidth = values.get(anchorCount * 2 + anchor) / 2
            val halfHeight = values.get(anchorCount * 3 + anchor) / 2
            Face(
                rect = NormalizedRect(
                    left = ((centerX - halfWidth) / imageWidth).coerceIn(0f, 1f),
                    top = ((centerY - halfHeight) / imageHeight).coerceIn(0f, 1f),
                    right = ((centerX + halfWidth) / imageWidth).coerceIn(0f, 1f),
                    bottom = ((centerY + halfHeight) / imageHeight).coerceIn(0f, 1f),
                ),
                score = score,
            ).takeIf { it.rect.area > 0f }
        }
    }

    private fun removeOverlaps(candidates: List<Face>): List<Face> {
        return candidates.sortedByDescending { it.score }
            .fold(listOf()) { accepted, candidate ->
                if (accepted.any { intersectionOverUnion(it.rect, candidate.rect) > IOU_THRESHOLD }) {
                    accepted
                } else {
                    accepted + candidate
                }
            }
    }

    private fun intersectionOverUnion(first: NormalizedRect, second: NormalizedRect): Float {
        val width = max(0f, min(first.right, second.right) - max(first.left, second.left))
        val height = max(0f, min(first.bottom, second.bottom) - max(first.top, second.top))
        val intersection = width * height
        return intersection / (first.area + second.area - intersection)
    }

    data class Face(
        val rect: NormalizedRect,
        val score: Float,
    )

    companion object {
        const val INPUT_MAX_SIZE = 640
        private const val STRIDE = 32
        private const val SCORE_THRESHOLD = 0.278f
        private const val IOU_THRESHOLD = 0.7f
        private const val PADDING_COLOR = 114 / 255f
    }
}
