package net.matsudamper.allintoolscreensaver.feature.imageposition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropPositionCalculatorTest {
    @Test
    fun 顔が表示範囲の中央に来る位置を選ぶ() {
        val position = CropPositionCalculator.fromFaces(
            faces = listOf(NormalizedRect(left = 0.4f, top = 0.25f, right = 0.6f, bottom = 0.35f)),
            imageAspectRatio = 1f,
            screenAspectRatio = 2f,
        ) as CropPosition.Cropped

        assertEquals(CropAxis.Vertical, position.axis)
        assertEquals(0.1f, position.fraction, 0.01f)
    }

    @Test
    fun 端の顔は画像の端まで寄せる() {
        val position = CropPositionCalculator.fromFaces(
            faces = listOf(NormalizedRect(left = 0.85f, top = 0.2f, right = 0.95f, bottom = 0.4f)),
            imageAspectRatio = 2f,
            screenAspectRatio = 0.5f,
        ) as CropPosition.Cropped

        assertEquals(CropAxis.Horizontal, position.axis)
        assertTrue(position.fraction > 0.9f)
    }

    @Test
    fun 収まらない複数の顔は大きい方を優先する() {
        val position = CropPositionCalculator.fromFaces(
            faces = listOf(
                NormalizedRect(left = 0f, top = 0f, right = 0.1f, bottom = 0.1f),
                NormalizedRect(left = 0.4f, top = 0.7f, right = 0.7f, bottom = 1f),
            ),
            imageAspectRatio = 1f,
            screenAspectRatio = 2.5f,
        ) as CropPosition.Cropped

        assertEquals(1f, position.fraction, 0.18f)
    }

    @Test
    fun 顔がなければ中央にする() {
        val position = CropPositionCalculator.fromFaces(
            faces = listOf(),
            imageAspectRatio = 1f,
            screenAspectRatio = 2f,
        )

        assertEquals(CropPosition.Cropped(axis = CropAxis.Vertical, fraction = 0.5f), position)
    }

    @Test
    fun 縦横比が同じなら位置を調整しない() {
        val position = CropPositionCalculator.fromSaliency(
            saliency = SaliencyProfile(columns = listOf(1f), rows = listOf(1f)),
            imageAspectRatio = 1.5f,
            screenAspectRatio = 1.5f,
        )

        assertEquals(CropPosition.NotCropped, position)
    }

    @Test
    fun 注目度が高い側に寄せる() {
        val position = CropPositionCalculator.fromSaliency(
            saliency = SaliencyProfile(
                columns = List(10) { 1f },
                rows = List(10) { index -> if (index < 3) 5f else 0f },
            ),
            imageAspectRatio = 1f,
            screenAspectRatio = 2.5f,
        ) as CropPosition.Cropped

        assertTrue(position.fraction < 0.05f)
    }
}
