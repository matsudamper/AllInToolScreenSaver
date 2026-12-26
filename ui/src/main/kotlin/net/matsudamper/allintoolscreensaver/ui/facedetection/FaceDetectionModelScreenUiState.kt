package net.matsudamper.allintoolscreensaver.ui.facedetection

import androidx.compose.runtime.Immutable

data class FaceDetectionModelScreenUiState(
    val models: List<Model>,
    val listener: Listener,
) {
    data class Model(
        val name: String,
        val statusText: String,
        val action: Action?,
    )

    data class Action(
        val text: String,
        val listener: ActionListener,
    )

    @Immutable
    interface ActionListener {
        fun onClick()
    }

    @Immutable
    interface Listener {
        fun onClickBack()
        fun onClickPreview()
    }
}
