package net.matsudamper.allintoolscreensaver.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import net.matsudamper.allintoolscreensaver.feature.imageposition.AnimeFaceModelRepository
import net.matsudamper.allintoolscreensaver.lib.EventSender
import net.matsudamper.allintoolscreensaver.ui.facedetection.FaceDetectionModelScreenUiState

class FaceDetectionModelScreenViewModel(
    private val modelRepository: AnimeFaceModelRepository,
) : ViewModel() {
    private val eventSender = EventSender<Event>()
    val eventHandler = eventSender.asHandler()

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

    val uiState: StateFlow<FaceDetectionModelScreenUiState> = modelRepository.stateFlow
        .map(::createUiState)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = createUiState(modelRepository.stateFlow.value),
        )

    private fun createUiState(state: AnimeFaceModelRepository.State): FaceDetectionModelScreenUiState {
        return FaceDetectionModelScreenUiState(
            models = listOf(
                FaceDetectionModelScreenUiState.Model(
                    name = "ML Kit",
                    statusText = "組み込み",
                    action = null,
                ),
                createDownloadableModel(state),
            ),
            listener = listener,
        )
    }

    private fun createDownloadableModel(
        state: AnimeFaceModelRepository.State,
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
            action = when (state) {
                AnimeFaceModelRepository.State.NotDownloaded -> createAction(text = "ダウンロード", action = ::download)
                is AnimeFaceModelRepository.State.Downloading -> createAction(text = "キャンセル") { modelJob?.cancel() }
                is AnimeFaceModelRepository.State.Downloaded -> createAction(text = "削除", action = ::delete)
                AnimeFaceModelRepository.State.Failed -> createAction(text = "再試行", action = ::download)
            },
        )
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
        modelJob = viewModelScope.launch { modelRepository.delete() }
    }

    interface Event {
        fun onBack()
        fun onNavigateToPreview()
    }
}
