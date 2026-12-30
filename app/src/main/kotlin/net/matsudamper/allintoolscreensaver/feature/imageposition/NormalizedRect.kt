package net.matsudamper.allintoolscreensaver.feature.imageposition

/** 画像の幅と高さをそれぞれ1とした座標 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val centerX: Float get() = (left + right) / 2
    val centerY: Float get() = (top + bottom) / 2
    val area: Float get() = (right - left) * (bottom - top)
}
