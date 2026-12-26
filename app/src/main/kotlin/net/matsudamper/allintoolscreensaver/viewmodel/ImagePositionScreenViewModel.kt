package net.matsudamper.allintoolscreensaver.viewmodel

import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.matsudamper.allintoolscreensaver.feature.ImageManager
import net.matsudamper.allintoolscreensaver.feature.imageposition.AnimeFaceModelRepository
import net.matsudamper.allintoolscreensaver.feature.imageposition.FaceAlignmentProvider
import net.matsudamper.allintoolscreensaver.feature.imageposition.FaceDetectionModel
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
            images = listOf(),
            enlargedImageUri = null,
            message = "読み込み中",
        ),
    )

    private var directoryObserveJob: Job? = null
    private var pageJob: Job? = null
    private var inspectionJob: Job? = null
    private var remainingImages: ReceiveChannel<Uri>? = null

    private val listener = object : ImagePositionScreenUiState.Listener {
        override fun onStart() {
            viewModelStateFlow.update { it.copy(enlargedImageUri = null) }
            if (directoryObserveJob != null) return
            directoryObserveJob = viewModelScope.launch {
                settingsRepository.settingsFlow
                    .map { it.imageDirectoryUri }
                    .distinctUntilChanged()
                    .collect { showDirectory(it) }
            }
            viewModelScope.launch {
                modelRepository.stateFlow
                    .map { it is AnimeFaceModelRepository.State.Downloaded }
                    .distinctUntilChanged()
                    .collect { inspectAllImagesAgain() }
            }
        }

        override fun onClickBack() {
            viewModelScope.launch {
                eventSender.send { it.onBack() }
            }
        }

        override fun onReachEnd() {
            loadNextPage()
        }

        override fun onCloseEnlargedImage() {
            viewModelStateFlow.update { it.copy(enlargedImageUri = null) }
        }
    }

    val uiState: StateFlow<ImagePositionScreenUiState> = combine(
        viewModelStateFlow,
        modelRepository.stateFlow,
        settingsRepository.getFaceDetectionModelFlow(),
        ::createUiState,
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = createUiState(
            viewModelState = viewModelStateFlow.value,
            modelState = modelRepository.stateFlow.value,
            savedModel = FaceDetectionModel.MlKit,
        ),
    )

    private fun showDirectory(directoryUri: String) {
        pageJob?.cancel()
        inspectionJob?.cancel()
        remainingImages?.cancel()
        if (directoryUri.isEmpty()) {
            remainingImages = null
            viewModelStateFlow.value = ViewModelState(images = listOf(), enlargedImageUri = null, message = "表示フォルダを選択してください")
            return
        }
        viewModelStateFlow.value = ViewModelState(images = listOf(), enlargedImageUri = null, message = "読み込み中")
        remainingImages = imageManager.getImageUrisFromDirectory(directoryUri.toUri())
            .produceIn(viewModelScope)
        loadNextPage()
    }

    private fun loadNextPage() {
        val channel = remainingImages
        if (channel == null || pageJob?.isActive == true) return
        pageJob = viewModelScope.launch {
            val uris = channel.consumePage()
            viewModelStateFlow.update { state ->
                state.copy(
                    images = state.images + uris.map { InspectedImage(uri = it, state = InspectionState.Waiting) },
                    message = "画像がありません",
                )
            }
            if (uris.isNotEmpty()) inspectWaitingImages()
        }
    }

    private suspend fun ReceiveChannel<Uri>.consumePage(): List<Uri> {
        val channel = this
        return buildList {
            while (size < PAGE_SIZE) {
                val uri = channel.receiveCatching().getOrNull() ?: break
                add(uri)
            }
        }
    }

    private fun inspectAllImagesAgain() {
        viewModelStateFlow.update { state ->
            state.copy(images = state.images.map { it.copy(state = InspectionState.Waiting) })
        }
        inspectWaitingImages()
    }

    private fun inspectWaitingImages() {
        inspectionJob?.cancel()
        inspectionJob = viewModelScope.launch {
            val modelState = modelRepository.stateFlow.value
            val modelFile = (modelState as? AnimeFaceModelRepository.State.Downloaded)?.file
            val waitingUris = viewModelStateFlow.value.images
                .filter { it.state == InspectionState.Waiting }
                .map { it.uri }
            inspector.inspect(uris = waitingUris, animeModelFile = modelFile).collect { result ->
                viewModelStateFlow.update { state ->
                    state.copy(
                        images = state.images.map { image ->
                            if (image.uri == result.uri) {
                                image.copy(
                                    state = InspectionState.Finished(
                                        inspection = result.inspection,
                                        animeModelUsed = modelFile != null,
                                    ),
                                )
                            } else {
                                image
                            }
                        },
                    )
                }
            }
        }
    }

    private fun createUiState(
        viewModelState: ViewModelState,
        modelState: AnimeFaceModelRepository.State,
        savedModel: FaceDetectionModel,
    ): ImagePositionScreenUiState {
        return ImagePositionScreenUiState(
            detectors = listOf(
                ImagePositionScreenUiState.Detector(
                    text = when (modelState) {
                        AnimeFaceModelRepository.State.NotDownloaded -> "$MODEL_NAME 未取得"
                        is AnimeFaceModelRepository.State.Downloading -> "$MODEL_NAME 取得中 ${(modelState.progress * 100).toInt()}%"
                        AnimeFaceModelRepository.State.Failed -> "$MODEL_NAME 取得失敗"
                        is AnimeFaceModelRepository.State.Downloaded -> MODEL_NAME
                    },
                    type = ImagePositionScreenUiState.FaceFrameType.AnimeModel,
                ),
                ImagePositionScreenUiState.Detector(
                    text = "ML Kit",
                    type = ImagePositionScreenUiState.FaceFrameType.MlKit,
                ),
            ),
            content = if (viewModelState.images.isEmpty()) {
                ImagePositionScreenUiState.Content.Message(viewModelState.message)
            } else {
                ImagePositionScreenUiState.Content.Images(
                    images = viewModelState.images.map { image ->
                        ImagePositionScreenUiState.Image(
                            imageUri = image.uri,
                            state = createImageState(image.state),
                            listener = object : ImagePositionScreenUiState.ImageListener {
                                override fun onClick() {
                                    viewModelStateFlow.update { it.copy(enlargedImageUri = image.uri) }
                                }
                            },
                        )
                    },
                )
            },
            enlargedImage = createEnlargedImage(
                viewModelState = viewModelState,
                selectedModel = savedModel.resolveAvailable(modelState),
            ),
            listener = listener,
        )
    }

    private fun createEnlargedImage(
        viewModelState: ViewModelState,
        selectedModel: FaceDetectionModel,
    ): ImagePositionScreenUiState.EnlargedImage? {
        val image = viewModelState.images.find { it.uri == viewModelState.enlargedImageUri }
        return if (image == null) {
            null
        } else {
            val inspection = (image.state as? InspectionState.Finished)?.inspection
            val detection = when (selectedModel) {
                FaceDetectionModel.None -> null
                FaceDetectionModel.MlKit -> inspection?.mlKit
                FaceDetectionModel.AnimeFace -> inspection?.animeModel
            }
            ImagePositionScreenUiState.EnlargedImage(
                imageUri = image.uri,
                alignmentProvider = FaceAlignmentProvider(faces = detection?.faces.orEmpty()),
            )
        }
    }

    private fun createImageState(state: InspectionState): ImagePositionScreenUiState.ImageState {
        return when (state) {
            InspectionState.Waiting -> ImagePositionScreenUiState.ImageState.Message("検出中")

            is InspectionState.Finished -> {
                val inspection = state.inspection
                if (inspection == null) {
                    ImagePositionScreenUiState.ImageState.Message("読み込み失敗")
                } else {
                    createDetectedState(inspection = inspection, animeModelUsed = state.animeModelUsed)
                }
            }
        }
    }

    private fun createDetectedState(
        inspection: ImagePositionInspector.Inspection,
        animeModelUsed: Boolean,
    ): ImagePositionScreenUiState.ImageState.Detected {
        val detections = buildList {
            if (animeModelUsed) {
                add(ImagePositionScreenUiState.FaceFrameType.AnimeModel to inspection.animeModel)
            }
            add(ImagePositionScreenUiState.FaceFrameType.MlKit to inspection.mlKit)
        }
        return ImagePositionScreenUiState.ImageState.Detected(
            aspectRatio = inspection.aspectRatio,
            faceFrames = detections.flatMap { (type, detection) ->
                detection?.faces.orEmpty().map { it.toFaceFrame(type) }
            },
            detectionTimes = detections.map { (type, detection) ->
                ImagePositionScreenUiState.DetectionTime(
                    text = if (detection == null) "失敗" else "${detection.elapsed.inWholeMilliseconds}ms",
                    type = type,
                )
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
        val images: List<InspectedImage>,
        val enlargedImageUri: Uri?,
        val message: String,
    )

    private data class InspectedImage(
        val uri: Uri,
        val state: InspectionState,
    )

    private sealed interface InspectionState {
        data object Waiting : InspectionState

        data class Finished(
            val inspection: ImagePositionInspector.Inspection?,
            val animeModelUsed: Boolean,
        ) : InspectionState
    }

    companion object {
        private const val PAGE_SIZE = 20
        private const val MODEL_NAME = AnimeFaceModelRepository.MODEL_NAME
    }
}
