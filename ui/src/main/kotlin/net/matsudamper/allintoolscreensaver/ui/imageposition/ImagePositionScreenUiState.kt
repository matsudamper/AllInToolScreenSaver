package net.matsudamper.allintoolscreensaver.ui.imageposition

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment

data class ImagePositionScreenUiState(
    val model: Model,
    val screenOrientationOptions: List<ScreenOrientationOption>,
    val inspectionStatusText: String,
    val reloadButtonEnabled: Boolean,
    val images: List<Image>,
    val listener: Listener,
) {
    data class Model(
        val name: String,
        val statusText: String,
        val downloadProgress: Float?,
        val actionButtonText: String,
    )

    data class ScreenOrientationOption(
        val displayText: String,
        val isSelected: Boolean,
        val listener: ScreenOrientationOptionListener,
    )

    data class Image(
        val imageUri: Uri,
        val aspectRatio: Float,
        val faceFrames: List<FaceFrame>,
        val previewAspectRatio: Float,
        val previewColumnCount: Int,
        val previews: List<Preview>,
    )

    /** 位置は画像の幅と高さをそれぞれ1とした値 */
    data class FaceFrame(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val type: FaceFrameType,
    )

    enum class FaceFrameType {
        AnimeModel,
        MlKit,
    }

    data class Preview(
        val title: String,
        val description: String,
        val alignment: Alignment,
    )

    @Immutable
    interface ScreenOrientationOptionListener {
        fun onClick()
    }

    @Immutable
    interface Listener {
        fun onStart()
        fun onClickBack()
        fun onClickModelAction()
        fun onClickReload()
    }
}
