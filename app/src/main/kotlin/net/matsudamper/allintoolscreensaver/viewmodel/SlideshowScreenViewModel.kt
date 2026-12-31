package net.matsudamper.allintoolscreensaver.viewmodel

import android.net.Uri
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
import net.matsudamper.allintoolscreensaver.feature.imageposition.FaceAlignmentProvider
import net.matsudamper.allintoolscreensaver.feature.imageposition.FaceDetectionModel
import net.matsudamper.allintoolscreensaver.feature.imageposition.ImagePositionInspector
import net.matsudamper.allintoolscreensaver.feature.imageposition.NormalizedRect
import net.matsudamper.allintoolscreensaver.feature.setting.SettingsRepository
import net.matsudamper.allintoolscreensaver.feature.slideshow.ImageOrientationReader
import net.matsudamper.allintoolscreensaver.feature.slideshow.SlideshowPages
import net.matsudamper.allintoolscreensaver.ui.slideshow.PagerItem
import net.matsudamper.allintoolscreensaver.ui.slideshow.SlideshowUiState

class SlideshowScreenViewModel(
    private val settingsRepositor: SettingsRepository,
    private val imageManager: ImageManager,
    private val inMemoryCache: InMemoryCache,
    private val clock: Clock,
    private val animeFaceModelRepository: AnimeFaceModelRepository,
    private val imagePositionInspector: ImagePositionInspector,
    private val imageOrientationReader: ImageOrientationReader,
) : ViewModel() {
    private val viewModelStateFlow = MutableStateFlow(
        run {
            val imageInfo = inMemoryCache.imageInfo
            if (imageInfo != null) {
                ViewModelState(
                    shuffledImages = imageInfo.shuffledImageUris,
                    pages = SlideshowPages(imageInfo.shuffledImageUris),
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

        override fun onDisplayWidthRatioChanged(ratio: Float) {
            viewModelStateFlow.update { it.copy(pairsPortrait = ratio > 0.5f) }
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
                        imageUri = viewModelState.pages.getImages(viewModelState.currentPage).firstOrNull(),
                        isLoading = viewModelState.isLoading,
                        pagerItems = createPagerItems(viewModelState),
                        imageSwitchIntervalSeconds = viewModelState.imageSwitchIntervalSeconds
                            ?: defaultSlideshowDuration.inWholeSeconds.toInt(),
                    )
                }
            }
        }
        viewModelScope.launch {
            viewModelStateFlow
                .distinctUntilChanged { old, new ->
                    old.pages === new.pages &&
                        old.currentPage == new.currentPage &&
                        old.pairsPortrait == new.pairsPortrait
                }
                .collectLatest { viewModelState -> addMissingPage(viewModelState) }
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
        if (viewModelState.shuffledImages.isEmpty()) {
            return listOf(
                PagerItem(id = "left2", images = listOf()),
                PagerItem(id = "left1", images = listOf()),
                PagerItem(id = "center", images = listOf()),
                PagerItem(id = "right1", images = listOf()),
                PagerItem(id = "right2", images = listOf()),
            )
        }

        val indexedUris = (-SlideshowPages.PRELOAD_PAGE_COUNT..SlideshowPages.PRELOAD_PAGE_COUNT).map { offset ->
            val index = viewModelState.currentPage + offset
            index to viewModelState.pages.getImages(index)
        }

        requestFaceDetection(indexedUris.flatMap { (_, uris) -> uris })

        return indexedUris.map { (index, uris) ->
            PagerItem(
                id = index.toString(),
                images = uris.map { uri ->
                    PagerItem.Image(
                        uri = uri,
                        alignmentProvider = FaceAlignmentProvider(
                            faces = viewModelState.detectedFacesCache[uri].orEmpty(),
                        ),
                    )
                },
            )
        }
    }

    private suspend fun addMissingPage(viewModelState: ViewModelState) {
        val pairsPortrait = viewModelState.pairsPortrait ?: return
        val newPages = viewModelState.pages.addMissingPage(
            currentPage = viewModelState.currentPage,
            pairsPortrait = pairsPortrait,
            isPortrait = { uri -> imageOrientationReader.isPortrait(uri) },
        )
        viewModelStateFlow.update {
            if (it.pages === viewModelState.pages) it.copy(pages = newPages) else it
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
            viewModelState.copy(currentPage = viewModelState.currentPage + offset)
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
        if (viewModelStateFlow.value.shuffledImages.size > 1000 &&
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

        if (viewModelStateFlow.value.shuffledImages.isEmpty()) {
            val firstSize = 10
            val uris = buildList {
                imageManager.getImageUrisFromDirectory(directoryUri).collect { uri ->
                    add(uri)
                    if (size == firstSize) {
                        val firstList = shuffled()
                        viewModelStateFlow.update { viewModelState ->
                            viewModelState.copy(
                                shuffledImages = firstList,
                                pages = SlideshowPages(firstList),
                                currentPage = 0,
                                imagesLastUpdate = Instant.now(clock),
                                isLoading = false,
                            )
                        }
                        updateInMemoryCache()
                    }
                }
            }

            val remainingImages = uris.drop(viewModelStateFlow.value.shuffledImages.size).shuffled()
            viewModelStateFlow.update { viewModelState ->
                val shuffledImages = viewModelState.shuffledImages + remainingImages
                viewModelState.copy(
                    shuffledImages = shuffledImages,
                    pages = viewModelState.pages.withOrder(shuffledImages),
                    imagesLastUpdate = Instant.now(clock),
                    isLoading = false,
                )
            }
            updateInMemoryCache()
        } else {
            val uris = imageManager.getImageUrisFromDirectory(directoryUri).toList().shuffled()

            viewModelStateFlow.update { viewModelState ->
                viewModelState.copy(
                    shuffledImages = uris,
                    pages = SlideshowPages(uris),
                    currentPage = 0,
                    imagesLastUpdate = Instant.now(clock),
                    isLoading = false,
                )
            }
        }
    }

    private fun updateInMemoryCache() {
        val state = viewModelStateFlow.value
        val currentImage = state.pages.getImages(state.currentPage).firstOrNull()
        val currentImageIndex = state.shuffledImages.indexOf(currentImage).takeIf { it >= 0 } ?: 0
        inMemoryCache.imageInfo = InMemoryCache.ImageInfo(
            shuffledImageUris = state.shuffledImages.drop(currentImageIndex) +
                state.shuffledImages.take(currentImageIndex),
        )
    }

    data class ViewModelState(
        val shuffledImages: List<Uri> = listOf(),
        val pages: SlideshowPages<Uri> = SlideshowPages(listOf()),
        val currentPage: Int = 0,
        /** 表示領域の幅が分かるまでは null。組み直しを避けるため、それまでページを組み立てない */
        val pairsPortrait: Boolean? = null,
        val imagesLastUpdate: Instant = Instant.MIN,
        val isLoading: Boolean = true,
        val imageSwitchIntervalSeconds: Int? = null,
        val faceDetectionModel: FaceDetectionModel? = null,
        val detectedFacesCache: Map<Uri, List<NormalizedRect>> = mapOf(),
    )

    companion object {
        val defaultSlideshowDuration = 30.seconds
    }
}
