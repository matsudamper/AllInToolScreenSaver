package net.matsudamper.allintoolscreensaver.feature.imageposition

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object CropPositionCalculator {
    private const val CANDIDATE_COUNT = 201
    private const val CENTERING_WEIGHT = 0.1f
    private const val NO_CROP_THRESHOLD = 0.999f

    fun fromFaces(
        faces: List<NormalizedRect>,
        imageAspectRatio: Float,
        screenAspectRatio: Float,
    ): CropPosition {
        val crop = createCrop(imageAspectRatio = imageAspectRatio, screenAspectRatio = screenAspectRatio)
            ?: return CropPosition.NotCropped
        val totalArea = faces.sumOf { it.area.toDouble() }.toFloat()
        if (totalArea <= 0f) return crop.toPosition(0.5f)

        val spans = faces.map { face ->
            when (crop.axis) {
                CropAxis.Horizontal -> Span(start = face.left, end = face.right, weight = face.area / totalArea)
                CropAxis.Vertical -> Span(start = face.top, end = face.bottom, weight = face.area / totalArea)
            }
        }
        val facesCenter = spans.sumOf { (it.weight * (it.start + it.end) / 2).toDouble() }.toFloat()

        return crop.findBestPosition { windowStart, windowEnd ->
            val visibleRatio = spans.sumOf { span ->
                val visible = max(0f, min(windowEnd, span.end) - max(windowStart, span.start))
                (span.weight * visible / (span.end - span.start)).toDouble()
            }.toFloat()
            visibleRatio - CENTERING_WEIGHT * abs((windowStart + windowEnd) / 2 - facesCenter)
        }
    }

    fun fromSaliency(
        saliency: SaliencyProfile,
        imageAspectRatio: Float,
        screenAspectRatio: Float,
    ): CropPosition {
        val crop = createCrop(imageAspectRatio = imageAspectRatio, screenAspectRatio = screenAspectRatio)
            ?: return CropPosition.NotCropped
        val profile = when (crop.axis) {
            CropAxis.Horizontal -> saliency.columns
            CropAxis.Vertical -> saliency.rows
        }
        val cumulative = profile.runningFold(0f) { sum, value -> sum + value }
        val total = cumulative.last()
        if (total <= 0f) return crop.toPosition(0.5f)

        fun cumulativeAt(position: Float): Float {
            val index = position.coerceIn(0f, 1f) * profile.size
            val lower = index.toInt().coerceAtMost(profile.size - 1)
            return cumulative[lower] + profile[lower] * (index - lower)
        }

        return crop.findBestPosition { windowStart, windowEnd ->
            val visibleRatio = (cumulativeAt(windowEnd) - cumulativeAt(windowStart)) / total
            visibleRatio - CENTERING_WEIGHT * abs((windowStart + windowEnd) / 2 - 0.5f)
        }
    }

    private fun createCrop(imageAspectRatio: Float, screenAspectRatio: Float): Crop? {
        val crop = if (imageAspectRatio > screenAspectRatio) {
            Crop(axis = CropAxis.Horizontal, visibleRatio = screenAspectRatio / imageAspectRatio)
        } else {
            Crop(axis = CropAxis.Vertical, visibleRatio = imageAspectRatio / screenAspectRatio)
        }
        return crop.takeIf { it.visibleRatio < NO_CROP_THRESHOLD }
    }

    private data class Span(
        val start: Float,
        val end: Float,
        val weight: Float,
    )

    private data class Crop(
        val axis: CropAxis,
        val visibleRatio: Float,
    ) {
        fun toPosition(fraction: Float) = CropPosition.Cropped(axis = axis, fraction = fraction)

        fun findBestPosition(score: (windowStart: Float, windowEnd: Float) -> Float): CropPosition {
            val fraction = (0 until CANDIDATE_COUNT)
                .map { it.toFloat() / (CANDIDATE_COUNT - 1) }
                .maxBy { fraction ->
                    val windowStart = fraction * (1 - visibleRatio)
                    score(windowStart, windowStart + visibleRatio)
                }
            return toPosition(fraction)
        }
    }
}

enum class CropAxis {
    Horizontal,
    Vertical,
}

sealed interface CropPosition {
    data object NotCropped : CropPosition

    /** fraction は 0 が左端または上端、1 が右端または下端に寄せた状態 */
    data class Cropped(
        val axis: CropAxis,
        val fraction: Float,
    ) : CropPosition
}
