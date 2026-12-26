package net.matsudamper.allintoolscreensaver.feature.imageposition

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.min
import kotlin.math.roundToInt

/** 全ての顔が収まるなら顔全体の中央、収まらないなら [focusedFace] が、表示領域の中央に来るようにする */
data class FaceAlignment(
    private val faces: List<NormalizedRect>,
    private val focusedFace: NormalizedRect,
) : Alignment {

    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset {
        return IntOffset(
            x = calculateOffset(
                imageLength = size.width,
                spaceLength = space.width,
                start = faces.minOf { it.left },
                end = faces.maxOf { it.right },
                focusedFaceCenter = focusedFace.centerX,
            ),
            y = calculateOffset(
                imageLength = size.height,
                spaceLength = space.height,
                start = faces.minOf { it.top },
                end = faces.maxOf { it.bottom },
                focusedFaceCenter = focusedFace.centerY,
            ),
        )
    }

    private fun calculateOffset(
        imageLength: Int,
        spaceLength: Int,
        start: Float,
        end: Float,
        focusedFaceCenter: Float,
    ): Int {
        val allFacesFit = (end - start) * imageLength <= spaceLength
        val focus = if (allFacesFit) (start + end) / 2 else focusedFaceCenter
        val offset = (spaceLength / 2f - focus * imageLength).roundToInt()
        return offset.coerceIn(min(spaceLength - imageLength, 0), 0)
    }

    companion object {
        fun createWithRandomFocus(faces: List<NormalizedRect>): Alignment {
            if (faces.isEmpty()) return Alignment.Center
            return FaceAlignment(faces = faces, focusedFace = faces.random())
        }
    }
}
