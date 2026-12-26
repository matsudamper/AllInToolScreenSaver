package net.matsudamper.allintoolscreensaver.feature.imageposition

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class FaceAlignmentTest {
    private val imageSize = IntSize(width = 100, height = 200)
    private val space = IntSize(width = 100, height = 50)

    @Test
    fun 顔が表示領域の中央に来る() {
        assertEquals(IntOffset(x = 0, y = -35), align(face(top = 0.25f, bottom = 0.35f)))
    }

    @Test
    fun 端の顔でも画像の外側は表示しない() {
        assertEquals(IntOffset(x = 0, y = 0), align(face(top = 0f, bottom = 0.1f)))
        assertEquals(IntOffset(x = 0, y = -150), align(face(top = 0.9f, bottom = 1f)))
    }

    @Test
    fun 全ての顔が収まるなら全体の中央に合わせる() {
        assertEquals(
            IntOffset(x = 0, y = -75),
            align(face(top = 0.4f, bottom = 0.5f), face(top = 0.5f, bottom = 0.6f)),
        )
    }

    @Test
    fun 収まらないならいずれか1つの顔をランダムに選ぶ() {
        val faces = arrayOf(face(top = 0.1f, bottom = 0.3f), face(top = 0.6f, bottom = 0.8f))

        val offsets = List(100) { align(*faces) }.toSet()

        assertEquals(setOf(IntOffset(x = 0, y = -15), IntOffset(x = 0, y = -115)), offsets)
    }

    @Test
    fun 顔がなければ画像の中央を表示する() {
        assertEquals(IntOffset(x = 0, y = -75), align())
    }

    private fun align(vararg faces: NormalizedRect): IntOffset {
        return FaceAlignment.createWithRandomFocus(faces.toList()).align(
            size = imageSize,
            space = space,
            layoutDirection = LayoutDirection.Ltr,
        )
    }

    private fun face(top: Float, bottom: Float) = NormalizedRect(left = 0.4f, top = top, right = 0.6f, bottom = bottom)
}
