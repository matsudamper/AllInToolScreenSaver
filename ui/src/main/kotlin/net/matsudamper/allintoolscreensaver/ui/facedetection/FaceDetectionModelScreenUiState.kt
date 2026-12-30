package net.matsudamper.allintoolscreensaver.ui.facedetection

import androidx.compose.runtime.Immutable

data class FaceDetectionModelScreenUiState(
    val models: List<Model>,
    val deleteDialog: DeleteDialog?,
    val listener: Listener,
) {
    data class Model(
        val name: String,
        val statusText: String,
        val isSelected: Boolean,
        val radioButtonEnabled: Boolean,
        val actions: List<Action>,
        val listener: ModelListener,
    )

    data class DeleteDialog(
        val modelName: String,
        val listener: DeleteDialogListener,
    )

    data class Action(
        val text: String,
        val listener: ActionListener,
    )

    @Immutable
    interface ModelListener {
        fun onSelect()
    }

    @Immutable
    interface DeleteDialogListener {
        fun onConfirm()
        fun onDismiss()
    }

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
