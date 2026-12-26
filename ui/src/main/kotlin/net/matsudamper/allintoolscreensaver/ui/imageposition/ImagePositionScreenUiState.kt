package net.matsudamper.allintoolscreensaver.ui.imageposition

import android.net.Uri
import androidx.compose.runtime.Immutable

data class ImagePositionScreenUiState(
    val modelButtonText: String,
    val nextImageButtonEnabled: Boolean,
    val content: Content,
    val detectors: List<Detector>,
    val listener: Listener,
) {
    sealed interface Content {
        data class Message(val text: String) : Content

        data class Image(
            val imageUri: Uri,
            val aspectRatio: Float,
            val faceFrames: List<FaceFrame>,
        ) : Content
    }

    /** 位置は画像の幅と高さをそれぞれ1とした値 */
    data class FaceFrame(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val type: FaceFrameType,
    )

    data class Detector(
        val name: String,
        val statusText: String,
        val type: FaceFrameType,
    )

    enum class FaceFrameType {
        AnimeModel,
        MlKit,
    }

    @Immutable
    interface Listener {
        fun onStart()
        fun onClickBack()
        fun onClickModel()
        fun onClickNextImage()
    }
}
