package net.matsudamper.allintoolscreensaver.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.matsudamper.allintoolscreensaver.feature.imageposition.AnimeFaceModelRepository
import net.matsudamper.allintoolscreensaver.feature.imageposition.FaceDetectionModel
import net.matsudamper.allintoolscreensaver.feature.setting.SettingsRepository
import net.matsudamper.allintoolscreensaver.lib.EventSender
import net.matsudamper.allintoolscreensaver.ui.facedetection.FaceDetectionModelScreenUiState

class FaceDetectionModelScreenViewModel(
    private val modelRepository: AnimeFaceModelRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    private val eventSender = EventSender<Event>()
    val eventHandler = eventSender.asHandler()

    private val deleteDialogVisibleFlow = MutableStateFlow(false)
    private var modelJob: Job? = null

    private val listener = object : FaceDetectionModelScreenUiState.Listener {
        override fun onClickBack() {
            viewModelScope.launch {
                eventSender.send { it.onBack() }
            }
        }

        override fun onClickPreview() {
            viewModelScope.launch {
                eventSender.send { it.onNavigateToPreview() }
            }
        }
    }

    private val deleteDialogListener = object : FaceDetectionModelScreenUiState.DeleteDialogListener {
        override fun onConfirm() {
            deleteDialogVisibleFlow.value = false
            delete()
        }

        override fun onDismiss() {
            deleteDialogVisibleFlow.value = false
        }
    }

    val uiState: StateFlow<FaceDetectionModelScreenUiState> = combine(
        modelRepository.stateFlow,
        settingsRepository.getFaceDetectionModelFlow(),
        deleteDialogVisibleFlow,
        ::createUiState,
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = createUiState(
            state = modelRepository.stateFlow.value,
            savedModel = null,
            deleteDialogVisible = false,
        ),
    )

    private fun createUiState(
        state: AnimeFaceModelRepository.State,
        savedModel: FaceDetectionModel?,
        deleteDialogVisible: Boolean,
    ): FaceDetectionModelScreenUiState {
        val selectedModel = savedModel?.resolveAvailable(state)
        return FaceDetectionModelScreenUiState(
            models = listOf(
                FaceDetectionModelScreenUiState.Model(
                    name = "なし",
                    statusText = "常に中央に表示",
                    isSelected = selectedModel == FaceDetectionModel.None,
                    radioButtonEnabled = true,
                    actions = listOf(),
                    listener = createModelListener(FaceDetectionModel.None),
                ),
                FaceDetectionModelScreenUiState.Model(
                    name = "ML Kit",
                    statusText = "組み込み",
                    isSelected = selectedModel == FaceDetectionModel.MlKit,
                    radioButtonEnabled = true,
                    actions = listOf(createOverviewAction(ML_KIT_OVERVIEW_URL)),
                    listener = createModelListener(FaceDetectionModel.MlKit),
                ),
                createDownloadableModel(
                    state = state,
                    isSelected = selectedModel == FaceDetectionModel.AnimeFace,
                ),
            ),
            deleteDialog = if (deleteDialogVisible) {
                FaceDetectionModelScreenUiState.DeleteDialog(
                    modelName = AnimeFaceModelRepository.MODEL_NAME,
                    listener = deleteDialogListener,
                )
            } else {
                null
            },
            listener = listener,
        )
    }

    private fun createDownloadableModel(
        state: AnimeFaceModelRepository.State,
        isSelected: Boolean,
    ): FaceDetectionModelScreenUiState.Model {
        val sizeText = "${AnimeFaceModelRepository.MODEL_BYTES / 1_000_000}MB"
        return FaceDetectionModelScreenUiState.Model(
            name = AnimeFaceModelRepository.MODEL_NAME,
            statusText = when (state) {
                AnimeFaceModelRepository.State.NotDownloaded -> "未ダウンロード（$sizeText）"
                is AnimeFaceModelRepository.State.Downloading -> "ダウンロード中 ${(state.progress * 100).toInt()}%"
                is AnimeFaceModelRepository.State.Downloaded -> "ダウンロード済み（$sizeText）"
                AnimeFaceModelRepository.State.Failed -> "ダウンロードに失敗しました"
            },
            isSelected = isSelected,
            radioButtonEnabled = state is AnimeFaceModelRepository.State.Downloaded,
            listener = createModelListener(FaceDetectionModel.AnimeFace),
            actions = listOf(
                createOverviewAction(AnimeFaceModelRepository.MODEL_OVERVIEW_URL),
                when (state) {
                    AnimeFaceModelRepository.State.NotDownloaded -> createAction(text = "ダウンロード", action = ::download)
                    is AnimeFaceModelRepository.State.Downloading -> createAction(text = "キャンセル") { modelJob?.cancel() }
                    is AnimeFaceModelRepository.State.Downloaded -> createAction(text = "削除") { deleteDialogVisibleFlow.value = true }
                    AnimeFaceModelRepository.State.Failed -> createAction(text = "再試行", action = ::download)
                },
            ),
        )
    }

    private fun createModelListener(model: FaceDetectionModel): FaceDetectionModelScreenUiState.ModelListener {
        return object : FaceDetectionModelScreenUiState.ModelListener {
            override fun onSelect() {
                viewModelScope.launch { settingsRepository.saveFaceDetectionModel(model) }
            }
        }
    }

    private fun createOverviewAction(url: String): FaceDetectionModelScreenUiState.Action {
        return createAction(text = "概要") {
            viewModelScope.launch {
                eventSender.send { it.onOpenUrl(url) }
            }
        }
    }

    private fun createAction(text: String, action: () -> Unit): FaceDetectionModelScreenUiState.Action {
        return FaceDetectionModelScreenUiState.Action(
            text = text,
            listener = object : FaceDetectionModelScreenUiState.ActionListener {
                override fun onClick() = action()
            },
        )
    }

    private fun download() {
        modelJob = viewModelScope.launch { modelRepository.download() }
    }

    private fun delete() {
        modelJob = viewModelScope.launch {
            if (settingsRepository.getFaceDetectionModelFlow().first() == FaceDetectionModel.AnimeFace) {
                settingsRepository.saveFaceDetectionModel(FaceDetectionModel.MlKit)
            }
            modelRepository.delete()
        }
    }

    interface Event {
        fun onBack()
        fun onNavigateToPreview()
        fun onOpenUrl(url: String)
    }

    companion object {
        private const val ML_KIT_OVERVIEW_URL = "https://developers.google.com/ml-kit/vision/face-detection"
    }
}
