package net.matsudamper.allintoolscreensaver.viewmodel

import android.app.Application
import android.net.Uri
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.matsudamper.allintoolscreensaver.feature.FaceDetectionManager
import net.matsudamper.allintoolscreensaver.feature.ImageManager
import net.matsudamper.allintoolscreensaver.feature.imageposition.AnimeFaceModelRepository
import net.matsudamper.allintoolscreensaver.feature.imageposition.CropAxis
import net.matsudamper.allintoolscreensaver.feature.imageposition.CropPosition
import net.matsudamper.allintoolscreensaver.feature.imageposition.CropPositionCalculator
import net.matsudamper.allintoolscreensaver.feature.imageposition.ImagePositionInspector
import net.matsudamper.allintoolscreensaver.feature.imageposition.NormalizedRect
import net.matsudamper.allintoolscreensaver.feature.setting.SettingsRepository
import net.matsudamper.allintoolscreensaver.lib.EventSender
import net.matsudamper.allintoolscreensaver.ui.imageposition.ImagePositionScreenUiState

class ImagePositionScreenViewModel(
    private val application: Application,
    private val settingsRepository: SettingsRepository,
    private val imageManager: ImageManager,
    private val modelRepository: AnimeFaceModelRepository,
    private val inspector: ImagePositionInspector,
) : ViewModel() {
    private val eventSender = EventSender<Event>()
    val eventHandler = eventSender.asHandler()

    private val viewModelStateFlow = MutableStateFlow(
        ViewModelState(
            imageLoadState = ImageLoadState.Loading,
            inspectedCount = 0,
            inspections = listOf(),
            screenOrientation = application.resources.displayMetrics.let { metrics ->
                if (metrics.widthPixels > metrics.heightPixels) {
                    ScreenOrientation.Landscape
                } else {
                    ScreenOrientation.Portrait
                }
            },
        ),
    )

    private var modelJob: Job? = null
    private var inspectionJob: Job? = null
    private var modelObserveJob: Job? = null

    private val listener = object : ImagePositionScreenUiState.Listener {
        override fun onStart() {
            if (modelObserveJob != null) return
            loadImages()
            modelObserveJob = viewModelScope.launch {
                modelRepository.stateFlow
                    .map { it is AnimeFaceModelRepository.State.Downloaded }
                    .distinctUntilChanged()
                    .collect { restartInspection() }
            }
        }

        override fun onClickBack() {
            viewModelScope.launch {
                eventSender.send { it.onBack() }
            }
        }

        override fun onClickModelAction() {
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

        override fun onClickReload() {
            loadImages()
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

    private fun loadImages() {
        inspectionJob?.cancel()
        viewModelStateFlow.update {
            it.copy(imageLoadState = ImageLoadState.Loading, inspectedCount = 0, inspections = listOf())
        }
        inspectionJob = viewModelScope.launch {
            val directoryUri = settingsRepository.settingsFlow.first().imageDirectoryUri
            if (directoryUri.isEmpty()) {
                viewModelStateFlow.update { it.copy(imageLoadState = ImageLoadState.DirectoryNotSelected) }
                return@launch
            }
            val uris = imageManager.getImageUrisFromDirectory(directoryUri.toUri())
                .take(IMAGE_COUNT)
                .toList()
            viewModelStateFlow.update { it.copy(imageLoadState = ImageLoadState.Loaded(uris)) }
            inspect(uris)
        }
    }

    private fun restartInspection() {
        val imageLoadState = viewModelStateFlow.value.imageLoadState
        if (imageLoadState !is ImageLoadState.Loaded) return
        inspectionJob?.cancel()
        inspectionJob = viewModelScope.launch {
            viewModelStateFlow.update { it.copy(inspectedCount = 0, inspections = listOf()) }
            inspect(imageLoadState.uris)
        }
    }

    private suspend fun inspect(uris: List<Uri>) {
        val modelState = modelRepository.stateFlow.value
        val modelFile = (modelState as? AnimeFaceModelRepository.State.Downloaded)?.file
        inspector.inspect(uris = uris, animeModelFile = modelFile).collect { inspection ->
            viewModelStateFlow.update {
                it.copy(
                    inspectedCount = it.inspectedCount + 1,
                    inspections = it.inspections + listOfNotNull(inspection),
                )
            }
        }
    }

    private fun createUiState(
        viewModelState: ViewModelState,
        modelState: AnimeFaceModelRepository.State,
    ): ImagePositionScreenUiState {
        return ImagePositionScreenUiState(
            model = createModelUiState(modelState),
            screenOrientationOptions = ScreenOrientation.entries.map { orientation ->
                ImagePositionScreenUiState.ScreenOrientationOption(
                    displayText = when (orientation) {
                        ScreenOrientation.Portrait -> "縦画面"
                        ScreenOrientation.Landscape -> "横画面"
                    },
                    isSelected = orientation == viewModelState.screenOrientation,
                    listener = object : ImagePositionScreenUiState.ScreenOrientationOptionListener {
                        override fun onClick() {
                            viewModelStateFlow.update { it.copy(screenOrientation = orientation) }
                        }
                    },
                )
            },
            inspectionStatusText = createInspectionStatusText(viewModelState),
            reloadButtonEnabled = viewModelState.imageLoadState != ImageLoadState.Loading,
            images = viewModelState.inspections.map { inspection ->
                createImageUiState(
                    inspection = inspection,
                    screenOrientation = viewModelState.screenOrientation,
                )
            },
            listener = listener,
        )
    }

    private fun createModelUiState(state: AnimeFaceModelRepository.State): ImagePositionScreenUiState.Model {
        val sizeText = "${AnimeFaceModelRepository.MODEL_BYTES / 1_000_000}MB"
        return ImagePositionScreenUiState.Model(
            name = AnimeFaceModelRepository.MODEL_NAME,
            statusText = when (state) {
                AnimeFaceModelRepository.State.NotDownloaded -> "未ダウンロード（$sizeText）"
                is AnimeFaceModelRepository.State.Downloading -> "ダウンロード中 ${(state.progress * 100).toInt()}%"
                is AnimeFaceModelRepository.State.Downloaded -> "ダウンロード済み（$sizeText）"
                AnimeFaceModelRepository.State.Failed -> "ダウンロードに失敗しました"
            },
            downloadProgress = (state as? AnimeFaceModelRepository.State.Downloading)?.progress,
            actionButtonText = when (state) {
                AnimeFaceModelRepository.State.NotDownloaded -> "ダウンロード"
                is AnimeFaceModelRepository.State.Downloading -> "キャンセル"
                is AnimeFaceModelRepository.State.Downloaded -> "削除"
                AnimeFaceModelRepository.State.Failed -> "再試行"
            },
        )
    }

    private fun createInspectionStatusText(state: ViewModelState): String {
        return when (val imageLoadState = state.imageLoadState) {
            ImageLoadState.Loading -> "画像を読み込み中"

            ImageLoadState.DirectoryNotSelected -> "表示フォルダを選択してください"

            is ImageLoadState.Loaded -> {
                val totalCount = imageLoadState.uris.size
                val unreadableCount = state.inspectedCount - state.inspections.size
                val unreadableText = if (unreadableCount > 0) "（読み込み失敗 ${unreadableCount}枚）" else ""
                when {
                    totalCount == 0 -> "画像がありません"
                    state.inspectedCount < totalCount -> "判定中 ${state.inspectedCount}/$totalCount$unreadableText"
                    else -> "判定済み ${totalCount}枚$unreadableText"
                }
            }
        }
    }

    private fun createImageUiState(
        inspection: ImagePositionInspector.Inspection,
        screenOrientation: ScreenOrientation,
    ): ImagePositionScreenUiState.Image {
        val metrics = application.resources.displayMetrics
        val longSide = max(metrics.widthPixels, metrics.heightPixels).toFloat()
        val shortSide = min(metrics.widthPixels, metrics.heightPixels).toFloat()
        val screenAspectRatio = when (screenOrientation) {
            ScreenOrientation.Portrait -> shortSide / longSide
            ScreenOrientation.Landscape -> longSide / shortSide
        }
        val animeFaces = (inspection.animeFaces as? ImagePositionInspector.AnimeFaceResult.Detected)?.faces.orEmpty()

        return ImagePositionScreenUiState.Image(
            imageUri = inspection.uri,
            aspectRatio = inspection.aspectRatio,
            faceFrames = inspection.mlKit?.faces.orEmpty().map {
                it.toFaceFrame(ImagePositionScreenUiState.FaceFrameType.MlKit)
            } + animeFaces.map {
                it.rect.toFaceFrame(ImagePositionScreenUiState.FaceFrameType.AnimeModel)
            },
            previewAspectRatio = screenAspectRatio,
            previewColumnCount = when (screenOrientation) {
                ScreenOrientation.Portrait -> 4
                ScreenOrientation.Landscape -> 2
            },
            previews = listOf(
                ImagePositionScreenUiState.Preview(
                    title = "中央",
                    description = "判定なし",
                    alignment = Alignment.Center,
                ),
                createCurrentMethodPreview(inspection.mlKit),
                createAnimeFacePreview(inspection = inspection, screenAspectRatio = screenAspectRatio),
                createSaliencyPreview(inspection = inspection, screenAspectRatio = screenAspectRatio),
            ),
        )
    }

    private fun createCurrentMethodPreview(
        result: FaceDetectionManager.DetectionResult?,
    ): ImagePositionScreenUiState.Preview {
        return ImagePositionScreenUiState.Preview(
            title = "現在の方式",
            description = if (result == null) {
                "失敗"
            } else {
                "顔 ${result.faces.size}件\n${result.elapsed.toDisplayText()}"
            },
            alignment = inspector.calculateCurrentAlignment(result),
        )
    }

    private fun createAnimeFacePreview(
        inspection: ImagePositionInspector.Inspection,
        screenAspectRatio: Float,
    ): ImagePositionScreenUiState.Preview {
        val title = "アニメ顔モデル"
        return when (val result = inspection.animeFaces) {
            ImagePositionInspector.AnimeFaceResult.ModelMissing -> ImagePositionScreenUiState.Preview(
                title = title,
                description = "モデル未取得",
                alignment = Alignment.Center,
            )

            ImagePositionInspector.AnimeFaceResult.Failed -> ImagePositionScreenUiState.Preview(
                title = title,
                description = "失敗",
                alignment = Alignment.Center,
            )

            is ImagePositionInspector.AnimeFaceResult.Detected -> {
                val position = CropPositionCalculator.fromFaces(
                    faces = result.faces.map { it.rect },
                    imageAspectRatio = inspection.aspectRatio,
                    screenAspectRatio = screenAspectRatio,
                )
                val maxScore = result.faces.maxOfOrNull { it.score }
                val scoreText = if (maxScore != null) "（最高 ${(maxScore * 100).roundToInt()}%）" else ""
                ImagePositionScreenUiState.Preview(
                    title = title,
                    description = listOf(
                        "顔 ${result.faces.size}件$scoreText",
                        position.toDisplayText(),
                        result.elapsed.toDisplayText(),
                    ).joinToString("\n"),
                    alignment = position.toAlignment(),
                )
            }
        }
    }

    private fun createSaliencyPreview(
        inspection: ImagePositionInspector.Inspection,
        screenAspectRatio: Float,
    ): ImagePositionScreenUiState.Preview {
        val position = CropPositionCalculator.fromSaliency(
            saliency = inspection.saliency,
            imageAspectRatio = inspection.aspectRatio,
            screenAspectRatio = screenAspectRatio,
        )
        return ImagePositionScreenUiState.Preview(
            title = "画像処理",
            description = "${position.toDisplayText()}\n${inspection.saliencyElapsed.toDisplayText()}",
            alignment = position.toAlignment(),
        )
    }

    private fun CropPosition.toAlignment(): Alignment {
        return when (this) {
            CropPosition.NotCropped -> Alignment.Center

            is CropPosition.Cropped -> {
                val bias = fraction * 2 - 1
                when (axis) {
                    CropAxis.Horizontal -> BiasAlignment(horizontalBias = bias, verticalBias = 0f)
                    CropAxis.Vertical -> BiasAlignment(horizontalBias = 0f, verticalBias = bias)
                }
            }
        }
    }

    private fun CropPosition.toDisplayText(): String {
        return when (this) {
            CropPosition.NotCropped -> "調整不要"

            is CropPosition.Cropped -> {
                val percent = (fraction * 100).roundToInt()
                when (axis) {
                    CropAxis.Horizontal -> "左から $percent%"
                    CropAxis.Vertical -> "上から $percent%"
                }
            }
        }
    }

    private fun Duration.toDisplayText(): String = "${inWholeMilliseconds}ms"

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
        val imageLoadState: ImageLoadState,
        val inspectedCount: Int,
        val inspections: List<ImagePositionInspector.Inspection>,
        val screenOrientation: ScreenOrientation,
    )

    private sealed interface ImageLoadState {
        data object Loading : ImageLoadState
        data object DirectoryNotSelected : ImageLoadState
        data class Loaded(val uris: List<Uri>) : ImageLoadState
    }

    private enum class ScreenOrientation {
        Portrait,
        Landscape,
    }

    companion object {
        private const val IMAGE_COUNT = 10
    }
}
