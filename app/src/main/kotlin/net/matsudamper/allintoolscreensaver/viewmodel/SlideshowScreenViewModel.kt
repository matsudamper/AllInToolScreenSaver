package net.matsudamper.allintoolscreensaver.viewmodel

import android.net.Uri
import androidx.compose.ui.Alignment
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.Clock
import java.time.Instant
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.matsudamper.allintoolscreensaver.feature.ImageManager
import net.matsudamper.allintoolscreensaver.feature.InMemoryCache
import net.matsudamper.allintoolscreensaver.feature.imageposition.AnimeFaceModelRepository
import net.matsudamper.allintoolscreensaver.feature.imageposition.FaceAlignment
import net.matsudamper.allintoolscreensaver.feature.imageposition.FaceDetectionModel
import net.matsudamper.allintoolscreensaver.feature.imageposition.ImagePositionInspector
import net.matsudamper.allintoolscreensaver.feature.imageposition.NormalizedRect
import net.matsudamper.allintoolscreensaver.feature.setting.SettingsRepository
import net.matsudamper.allintoolscreensaver.ui.slideshow.PagerItem
import net.matsudamper.allintoolscreensaver.ui.slideshow.SlideshowUiState

class SlideshowScreenViewModel(
    private val settingsRepositor: SettingsRepository,
    private val imageManager: ImageManager,
    private val inMemoryCache: InMemoryCache,
    private val clock: Clock,
    private val animeFaceModelRepository: AnimeFaceModelRepository,
    private val imagePositionInspector: ImagePositionInspector,
) : ViewModel() {
    private val viewModelStateFlow = MutableStateFlow(
        run {
            val imageInfo = inMemoryCache.imageInfo
            if (imageInfo != null) {
                ViewModelState(
                    images = imageInfo.imageUris,
                    imagesShuffledIndex = imageInfo.imagesShuffledIndex,
                    currentIndex = imageInfo.currentIndex,
                    imagesLastUpdate = Instant.now(clock),
                    isLoading = false,
                )
            } else {
                ViewModelState()
            }
        },
    )

    private val listener = object : SlideshowUiState.Listener {
        override suspend fun onStart() {
            updateImages()
        }

        override fun onPageChanged(newPage: Int) {
            val centerPage = 2
            val offset = newPage - centerPage
            if (offset != 0) {
                moveByOffset(offset)
            }
        }
    }

    val uiState: StateFlow<SlideshowUiState> = MutableStateFlow(
        SlideshowUiState(
            showAlertDialog = false,
            imageUri = null,
            isLoading = true,
            pagerItems = listOf(),
            imageSwitchIntervalSeconds = defaultSlideshowDuration.inWholeSeconds.toInt(),
            listener = listener,
        ),
    ).also { uiStateFlow ->
        viewModelScope.launch {
            viewModelStateFlow.collectLatest { viewModelState ->
                uiStateFlow.update { uiState ->
                    uiState.copy(
                        imageUri = if (viewModelState.images.isEmpty()) {
                            null
                        } else {
                            viewModelState.getPagerImage(viewModelState.currentIndex)
                        },
                        isLoading = viewModelState.isLoading,
                        pagerItems = createPagerItems(viewModelState),
                        imageSwitchIntervalSeconds = viewModelState.imageSwitchIntervalSeconds
                            ?: defaultSlideshowDuration.inWholeSeconds.toInt(),
                    )
                }
            }
        }
        viewModelScope.launch {
            settingsRepositor.getImageSwitchIntervalSecondsFlow().collectLatest { intervalSeconds ->
                viewModelStateFlow.update { viewModelState ->
                    viewModelState.copy(
                        imageSwitchIntervalSeconds = intervalSeconds,
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                settingsRepositor.getFaceDetectionModelFlow(),
                animeFaceModelRepository.stateFlow,
            ) { model, animeModelState ->
                model.resolveAvailable(animeModelState)
            }.distinctUntilChanged().collectLatest { model ->
                viewModelStateFlow.update { viewModelState ->
                    viewModelState.copy(
                        faceDetectionModel = model,
                        detectedFacesCache = mapOf(),
                    )
                }
            }
        }
    }.asStateFlow()

    private fun createPagerItems(viewModelState: ViewModelState): List<PagerItem> {
        if (viewModelState.images.isEmpty()) {
            return listOf(
                PagerItem(id = "left2", imageUri = null, alignmentProvider = FaceAlignmentProvider(listOf())),
                PagerItem(id = "left1", imageUri = null, alignmentProvider = FaceAlignmentProvider(listOf())),
                PagerItem(id = "center", imageUri = null, alignmentProvider = FaceAlignmentProvider(listOf())),
                PagerItem(id = "right1", imageUri = null, alignmentProvider = FaceAlignmentProvider(listOf())),
                PagerItem(id = "right2", imageUri = null, alignmentProvider = FaceAlignmentProvider(listOf())),
            )
        }

        val indexedUris = (-2..2).map { offset ->
            val index = viewModelState.currentIndex + offset
            index to viewModelState.getPagerImage(index)
        }

        requestFaceDetection(indexedUris.map { (_, uri) -> uri })

        return indexedUris.map { (index, uri) ->
            PagerItem(
                id = index.toString(),
                imageUri = uri,
                alignmentProvider = FaceAlignmentProvider(
                    faces = viewModelState.detectedFacesCache[uri].orEmpty(),
                ),
            )
        }
    }

    private val requestFaceDetectionMutex = Mutex()
    private fun requestFaceDetection(uris: List<Uri>) {
        viewModelScope.launch {
            requestFaceDetectionMutex.withLock {
                uris.forEach { uri ->
                    val viewModelState = viewModelStateFlow.value
                    val model = viewModelState.faceDetectionModel
                    if (model == null || viewModelState.detectedFacesCache.containsKey(uri)) return@forEach
                    val animeModelState = animeFaceModelRepository.stateFlow.value
                    val faces = imagePositionInspector.detectFaces(
                        uri = uri,
                        model = model,
                        animeModelFile = (animeModelState as? AnimeFaceModelRepository.State.Downloaded)?.file,
                    )
                    viewModelStateFlow.update {
                        if (it.faceDetectionModel == model) {
                            it.copy(
                                detectedFacesCache = it.detectedFacesCache.plus(uri to faces),
                            )
                        } else {
                            it
                        }
                    }
                }
            }
        }
    }

    private fun moveByOffset(offset: Int) {
        viewModelStateFlow.update { viewModelState ->
            viewModelState.copy(currentIndex = viewModelState.currentIndex + offset)
        }
    }

    private suspend fun updateImages() {
        fun updateLoadingFalse() {
            viewModelStateFlow.update { viewModelState ->
                viewModelState.copy(
                    isLoading = false,
                )
            }
        }

        // 1000枚以上の場合は負荷を軽減する為に更新頻度を設定
        if (viewModelStateFlow.value.images.size > 1000 &&
            viewModelStateFlow.value.imagesLastUpdate
                .plusMillis(1.hours.inWholeMilliseconds)
                .isAfter(Instant.now(clock))
        ) {
            return
        }

        val directoryUri = settingsRepositor.settingsFlow.first().imageDirectoryUri
            .takeIf { it.isNotEmpty() }
            ?.toUri()
        if (directoryUri == null) {
            updateLoadingFalse()
            return
        }

        if (viewModelStateFlow.value.images.isEmpty()) {
            val firstSize = 10
            val firstImagesShuffledIndex = (0 until firstSize).shuffled()
            val uris = buildList {
                imageManager.getImageUrisFromDirectory(directoryUri).collect { uri ->
                    add(uri)
                    if (size == firstSize) {
                        val firstList = toList()
                        viewModelStateFlow.update { viewModelState ->
                            viewModelState.copy(
                                images = firstList,
                                imagesShuffledIndex = firstImagesShuffledIndex,
                                currentIndex = 0,
                                imagesLastUpdate = Instant.now(clock),
                                isLoading = false,
                            )
                        }
                        updateInMemoryCache()
                    }
                }
            }

            viewModelStateFlow.update { viewModelState ->
                viewModelState.copy(
                    images = uris,
                    imagesShuffledIndex = if (uris.size < firstSize) {
                        uris.indices.shuffled()
                    } else {
                        firstImagesShuffledIndex + (firstSize until uris.size).shuffled()
                    },
                    imagesLastUpdate = Instant.now(clock),
                    isLoading = false,
                )
            }
            updateInMemoryCache()
        } else {
            val uris = imageManager.getImageUrisFromDirectory(directoryUri).toList()

            viewModelStateFlow.update { viewModelState ->
                viewModelState.copy(
                    images = uris,
                    imagesShuffledIndex = uris.indices.shuffled(),
                    currentIndex = 0,
                    imagesLastUpdate = Instant.now(clock),
                    isLoading = false,
                )
            }
        }
    }

    private fun updateInMemoryCache() {
        val state = viewModelStateFlow.value
        inMemoryCache.imageInfo = InMemoryCache.ImageInfo(
            imageUris = state.images,
            imagesShuffledIndex = state.imagesShuffledIndex,
            currentIndex = state.currentIndex,
        )
    }

    private data class FaceAlignmentProvider(
        private val faces: List<NormalizedRect>,
    ) : PagerItem.AlignmentProvider {
        override fun createAlignment(): Alignment = FaceAlignment.createWithRandomFocus(faces)
    }

    data class ViewModelState(
        val images: List<Uri> = listOf(),
        val imagesShuffledIndex: List<Int> = listOf(),
        val currentIndex: Int = 0,
        val imagesLastUpdate: Instant = Instant.MIN,
        val isLoading: Boolean = true,
        val imageSwitchIntervalSeconds: Int? = null,
        val faceDetectionModel: FaceDetectionModel? = null,
        val detectedFacesCache: Map<Uri, List<NormalizedRect>> = mapOf(),
    ) {
        fun getPagerImage(index: Int): Uri {
            return images[imagesShuffledIndex[index.mod(imagesShuffledIndex.size)]]
        }
    }

    companion object {
        val defaultSlideshowDuration = 30.seconds
    }
}
