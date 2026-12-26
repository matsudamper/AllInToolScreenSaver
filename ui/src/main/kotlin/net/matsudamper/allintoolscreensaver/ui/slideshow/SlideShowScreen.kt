package net.matsudamper.allintoolscreensaver.ui.slideshow

import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import net.matsudamper.allintoolscreensaver.ui.component.SuspendLifecycleStartEffect

@Composable
fun SlideShowScreen(
    uiState: SlideshowUiState,
    hazeState: HazeState,
    updatedPagerState: (PagerState) -> Unit,
    modifier: Modifier = Modifier,
) {
    SuspendLifecycleStartEffect(uiState.listener) {
        uiState.listener.onStart()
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
            val alignment = remember(item.alignmentProvider) { item.alignmentProvider.createAlignment() }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    item.imageUri == null -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                        )
                    }

                    else -> {
                        AsyncImage(
                            model = item.imageUri,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            alignment = alignment,
                        )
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
                        imageUri = null,
                        alignmentProvider = object : PagerItem.AlignmentProvider {
                            override fun createAlignment() = Alignment.Center
                        },
                    )
                },
                imageSwitchIntervalSeconds = 10,
                listener = object : SlideshowUiState.Listener {
                    override suspend fun onStart() = Unit
                    override fun onPageChanged(newPage: Int) = Unit
                },
            ),
            hazeState = remember { HazeState() },
            updatedPagerState = {},
            modifier = Modifier.fillMaxSize(),
        )
    }
}
