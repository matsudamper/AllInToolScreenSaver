package net.matsudamper.allintoolscreensaver.ui.imageposition

import android.net.Uri
import androidx.compose.runtime.Immutable
import net.matsudamper.allintoolscreensaver.ui.slideshow.PagerItem

data class ImagePositionScreenUiState(
    val detectors: List<Detector>,
    val content: Content,
    val enlargedImage: EnlargedImage?,
    val listener: Listener,
) {
    sealed interface Content {
        data class Message(val text: String) : Content
        data class Images(val images: List<Image>) : Content
    }

    data class Image(
        val imageUri: Uri,
        val state: ImageState,
        val listener: ImageListener,
    )

    data class EnlargedImage(
        val imageUri: Uri,
        val alignmentProvider: PagerItem.AlignmentProvider,
    )

    sealed interface ImageState {
        data class Message(val text: String) : ImageState

        data class Detected(
            val aspectRatio: Float,
            val faceFrames: List<FaceFrame>,
            val detectionTimes: List<DetectionTime>,
        ) : ImageState
    }

    data class DetectionTime(
        val text: String,
        val type: FaceFrameType,
    )

    /** 位置は画像の幅と高さをそれぞれ1とした値 */
    data class FaceFrame(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val type: FaceFrameType,
    )

    data class Detector(
        val text: String,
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
        fun onReachEnd()
        fun onCloseEnlargedImage()
    }

    @Immutable
    interface ImageListener {
        fun onClick()
    }
}
