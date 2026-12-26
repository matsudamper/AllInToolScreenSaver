package net.matsudamper.allintoolscreensaver.viewmodel

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Duration
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.matsudamper.allintoolscreensaver.feature.ImageManager
import net.matsudamper.allintoolscreensaver.feature.imageposition.AnimeFaceModelRepository
import net.matsudamper.allintoolscreensaver.feature.imageposition.ImagePositionInspector
import net.matsudamper.allintoolscreensaver.feature.imageposition.NormalizedRect
import net.matsudamper.allintoolscreensaver.feature.setting.SettingsRepository
import net.matsudamper.allintoolscreensaver.lib.EventSender
import net.matsudamper.allintoolscreensaver.ui.imageposition.ImagePositionScreenUiState

class ImagePositionScreenViewModel(
    private val settingsRepository: SettingsRepository,
    private val imageManager: ImageManager,
    private val modelRepository: AnimeFaceModelRepository,
    private val inspector: ImagePositionInspector,
) : ViewModel() {
    private val eventSender = EventSender<Event>()
    val eventHandler = eventSender.asHandler()

    private val viewModelStateFlow = MutableStateFlow(
        ViewModelState(
            imageUri = null,
            inspectingUri = null,
            isLoading = true,
            inspection = null,
            message = "読み込み中",
        ),
    )

    private var modelJob: Job? = null
    private var inspectionJob: Job? = null
    private var modelObserveJob: Job? = null

    private val listener = object : ImagePositionScreenUiState.Listener {
        override fun onStart() {
            if (modelObserveJob != null) return
            showNextImage()
            modelObserveJob = viewModelScope.launch {
                modelRepository.stateFlow
                    .map { it is AnimeFaceModelRepository.State.Downloaded }
                    .distinctUntilChanged()
                    .collect { inspectCurrentImageAgain() }
            }
        }

        override fun onClickBack() {
            viewModelScope.launch {
                eventSender.send { it.onBack() }
            }
        }

        override fun onClickModel() {
            when (modelRepository.stateFlow.value) {
                is AnimeFaceModelRepository.State.Downloading -> modelJob?.cancel()

                is AnimeFaceModelRepository.State.Downloaded -> {
                    modelJob = viewModelScope.launch { modelRepository.delete() }
                }

                AnimeFaceModelRepository.State.NotDownloaded,
                AnimeFaceModelRepository.State.Failed,
                -> {
                    modelJob = viewModelScope.launch { modelRepository.download() }
                }
            }
        }

        override fun onClickNextImage() {
            showNextImage()
        }
    }

    val uiState: StateFlow<ImagePositionScreenUiState> = combine(
        viewModelStateFlow,
        modelRepository.stateFlow,
        ::createUiState,
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = createUiState(viewModelStateFlow.value, modelRepository.stateFlow.value),
    )

    private fun showNextImage() {
        val previousUri = viewModelStateFlow.value.imageUri
        inspectionJob?.cancel()
        viewModelStateFlow.update { it.copy(inspectingUri = null, isLoading = true) }
        inspectionJob = viewModelScope.launch {
            val directoryUri = settingsRepository.settingsFlow.first().imageDirectoryUri
            if (directoryUri.isEmpty()) {
                showMessage("表示フォルダを選択してください")
                return@launch
            }
            val uri = imageManager.getImageUrisFromDirectory(directoryUri.toUri())
                .firstOrNull { it != previousUri }
                ?: previousUri
            if (uri != null) {
                inspect(uri)
            } else {
                showMessage("画像がありません")
            }
        }
    }

    private fun inspectCurrentImageAgain() {
        val uri = viewModelStateFlow.value.inspectingUri
        if (uri != null) {
            inspectionJob?.cancel()
            viewModelStateFlow.update { it.copy(isLoading = true) }
            inspectionJob = viewModelScope.launch { inspect(uri) }
        }
    }

    private suspend fun inspect(uri: Uri) {
        viewModelStateFlow.update { it.copy(inspectingUri = uri) }
        val modelState = modelRepository.stateFlow.value
        val modelFile = (modelState as? AnimeFaceModelRepository.State.Downloaded)?.file
        val inspection = inspector.inspect(uri = uri, animeModelFile = modelFile)
        viewModelStateFlow.update {
            it.copy(
                imageUri = uri,
                isLoading = false,
                inspection = inspection,
                message = if (inspection == null) "画像を読み込めませんでした" else "",
            )
        }
    }

    private fun showMessage(text: String) {
        viewModelStateFlow.update {
            it.copy(isLoading = false, inspection = null, message = text)
        }
    }

    private fun createUiState(
        viewModelState: ViewModelState,
        modelState: AnimeFaceModelRepository.State,
    ): ImagePositionScreenUiState {
        return ImagePositionScreenUiState(
            modelButtonText = when (modelState) {
                AnimeFaceModelRepository.State.NotDownloaded -> "ダウンロード"
                is AnimeFaceModelRepository.State.Downloading -> "キャンセル"
                is AnimeFaceModelRepository.State.Downloaded -> "モデルを削除"
                AnimeFaceModelRepository.State.Failed -> "再試行"
            },
            nextImageButtonEnabled = !viewModelState.isLoading,
            content = createContent(viewModelState),
            detectors = listOf(
                ImagePositionScreenUiState.Detector(
                    name = AnimeFaceModelRepository.MODEL_NAME,
                    statusText = when (modelState) {
                        AnimeFaceModelRepository.State.NotDownloaded -> "未取得"

                        is AnimeFaceModelRepository.State.Downloading -> "取得中 ${(modelState.progress * 100).toInt()}%"

                        AnimeFaceModelRepository.State.Failed -> "取得失敗"

                        is AnimeFaceModelRepository.State.Downloaded -> createElapsedText(
                            viewModelState = viewModelState,
                            elapsed = viewModelState.inspection?.animeModel?.elapsed,
                        )
                    },
                    type = ImagePositionScreenUiState.FaceFrameType.AnimeModel,
                ),
                ImagePositionScreenUiState.Detector(
                    name = "ML Kit",
                    statusText = createElapsedText(
                        viewModelState = viewModelState,
                        elapsed = viewModelState.inspection?.mlKit?.elapsed,
                    ),
                    type = ImagePositionScreenUiState.FaceFrameType.MlKit,
                ),
            ),
            listener = listener,
        )
    }

    private fun createElapsedText(viewModelState: ViewModelState, elapsed: Duration?): String {
        return when {
            viewModelState.isLoading -> "検出中"
            elapsed != null -> "${elapsed.inWholeMilliseconds}ms"
            viewModelState.inspection != null -> "検出失敗"
            else -> "-"
        }
    }

    private fun createContent(viewModelState: ViewModelState): ImagePositionScreenUiState.Content {
        val uri = viewModelState.imageUri
        val inspection = viewModelState.inspection
        if (uri == null || inspection == null) {
            return ImagePositionScreenUiState.Content.Message(viewModelState.message)
        }
        return ImagePositionScreenUiState.Content.Image(
            imageUri = uri,
            aspectRatio = inspection.aspectRatio,
            faceFrames = inspection.mlKit?.faces.orEmpty().map { face ->
                face.toFaceFrame(ImagePositionScreenUiState.FaceFrameType.MlKit)
            } + inspection.animeModel?.faces.orEmpty().map { face ->
                face.toFaceFrame(ImagePositionScreenUiState.FaceFrameType.AnimeModel)
            },
        )
    }

    private fun NormalizedRect.toFaceFrame(
        type: ImagePositionScreenUiState.FaceFrameType,
    ): ImagePositionScreenUiState.FaceFrame {
        return ImagePositionScreenUiState.FaceFrame(
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            type = type,
        )
    }

    interface Event {
        fun onBack()
    }

    private data class ViewModelState(
        val imageUri: Uri?,
        val inspectingUri: Uri?,
        val isLoading: Boolean,
        val inspection: ImagePositionInspector.Inspection?,
        val message: String,
    )
}
