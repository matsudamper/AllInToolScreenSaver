package net.matsudamper.allintoolscreensaver.feature.imageposition

import androidx.compose.ui.Alignment
import net.matsudamper.allintoolscreensaver.ui.slideshow.PagerItem

data class FaceAlignmentProvider(
    private val faces: List<NormalizedRect>,
) : PagerItem.AlignmentProvider {
    override fun createAlignment(): Alignment = FaceAlignment.createWithRandomFocus(faces)
}
