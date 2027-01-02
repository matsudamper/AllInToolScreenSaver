package net.matsudamper.allintoolscreensaver.ui.slideshow

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import net.matsudamper.allintoolscreensaver.ui.component.SuspendLifecycleStartEffect

@Composable
fun SlideShowScreen(
    uiState: SlideshowUiState,
    displayWidthRatio: Float,
    hazeState: HazeState,
    updatedPagerState: (PagerState) -> Unit,
    modifier: Modifier = Modifier,
) {
    SuspendLifecycleStartEffect(uiState.listener) {
        uiState.listener.onStart()
    }
    LaunchedEffect(uiState.listener, displayWidthRatio) {
        uiState.listener.onDisplayWidthRatioChanged(displayWidthRatio)
    }
    if (uiState.pagerItems.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp),
            )
        }
    } else {
        val pagerState = rememberPagerState(
            initialPage = 2,
            pageCount = { 5 },
        )
        LaunchedEffect(updatedPagerState) {
            updatedPagerState(pagerState)
        }
        val coroutineScope = rememberCoroutineScope()
        val listener by rememberUpdatedState(uiState.listener)

        LaunchedEffect(pagerState) {
            snapshotFlow {
                listOf(
                    pagerState.currentPage,
                    pagerState.isScrollInProgress,
                    pagerState.targetPage,
                )
            }.collectLatest {
                if (pagerState.isScrollInProgress) return@collectLatest

                if (pagerState.targetPage == pagerState.currentPage) {
                    listener.onPageChanged(pagerState.targetPage)
                }
            }
        }
        LaunchedEffect(
            uiState.imageSwitchIntervalSeconds,
            // スクロールしたらintervalをリセットする為にcurrentPageを設定
            pagerState.currentPage,
        ) {
            while (isActive) {
                delay(uiState.imageSwitchIntervalSeconds.seconds)
                val currentPage = pagerState.currentPage
                if (currentPage == 2) {
                    listener.onPageChanged(3)
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(3)
                    }
                } else {
                    listener.onPageChanged(currentPage)
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = modifier
                .fillMaxSize()
                .hazeSource(hazeState),
            key = { index -> uiState.pagerItems[index].id },
        ) { page ->
            val item = uiState.pagerItems[page]

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    item.images.isEmpty() -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                        )
                    }

                    else -> {
                        Row(modifier = Modifier.fillMaxSize()) {
                            item.images.forEach { image ->
                                key(image.uri) {
                                    SlideshowImage(
                                        imageUri = image.uri,
                                        alignmentProvider = image.alignmentProvider,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
@Preview
private fun Preview() {
    MaterialTheme {
        SlideShowScreen(
            uiState = SlideshowUiState(
                showAlertDialog = false,
                imageUri = null,
                isLoading = false,
                pagerItems = List(5) { index ->
                    PagerItem(
                        id = index.toString(),
                        images = listOf(),
                    )
                },
                imageSwitchIntervalSeconds = 10,
                listener = object : SlideshowUiState.Listener {
                    override suspend fun onStart() = Unit
                    override fun onPageChanged(newPage: Int) = Unit
                    override fun onDisplayWidthRatioChanged(ratio: Float) = Unit
                },
            ),
            displayWidthRatio = 1f,
            hazeState = remember { HazeState() },
            updatedPagerState = {},
            modifier = Modifier.fillMaxSize(),
        )
    }
}
