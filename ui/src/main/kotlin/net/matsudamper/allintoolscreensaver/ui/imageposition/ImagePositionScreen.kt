package net.matsudamper.allintoolscreensaver.ui.imageposition

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import coil.compose.AsyncImage
import net.matsudamper.allintoolscreensaver.ui.R
import net.matsudamper.allintoolscreensaver.ui.slideshow.SlideshowImage

private val AnimeModelFrameColor = Color(0xFFFF4081)
private val MlKitFrameColor = Color(0xFF00B0FF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImagePositionScreen(
    uiState: ImagePositionScreenUiState,
    modifier: Modifier = Modifier,
) {
    LifecycleStartEffect(uiState.listener) {
        uiState.listener.onStart()
        onStopOrDispose { }
    }
    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = { Text(text = "プレビュー") },
                    navigationIcon = {
                        IconButton(onClick = uiState.listener::onClickBack) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_back),
                                contentDescription = "戻る",
                            )
                        }
                    },
                )
            },
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    when (val content = uiState.content) {
                        is ImagePositionScreenUiState.Content.Message -> {
                            Text(text = content.text)
                        }

                        is ImagePositionScreenUiState.Content.Images -> {
                            ImageGrid(
                                images = content.images,
                                onReachEnd = uiState.listener::onReachEnd,
                            )
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                ) {
                    uiState.detectors.forEach { detector ->
                        ColorLabel(
                            text = detector.text,
                            color = detector.type.color,
                        )
                    }
                }
            }
        }
        val enlargedImage = uiState.enlargedImage
        if (enlargedImage != null) {
            BackHandler(onBack = uiState.listener::onCloseEnlargedImage)
            SlideshowImage(
                imageUri = enlargedImage.imageUri,
                alignmentProvider = enlargedImage.alignmentProvider,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .clickable(
                        onClickLabel = "閉じる",
                        onClick = uiState.listener::onCloseEnlargedImage,
                    ),
            )
        }
    }
}

@Composable
private fun ImageGrid(
    images: List<ImagePositionScreenUiState.Image>,
    onReachEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    val latestOnReachEnd by rememberUpdatedState(onReachEnd)
    LaunchedEffect(gridState, images.size) {
        snapshotFlow {
            val lastVisibleIndex = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisibleIndex >= images.lastIndex
        }.collect { isEndVisible ->
            if (isEndVisible) latestOnReachEnd()
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        modifier = modifier.fillMaxSize(),
        state = gridState,
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(
            items = images,
            key = { it.imageUri.toString() },
        ) { image ->
            ImageCell(image = image)
        }
    }
}

@Composable
private fun ImageCell(
    image: ImagePositionScreenUiState.Image,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            when (val state = image.state) {
                is ImagePositionScreenUiState.ImageState.Message -> {
                    Text(
                        text = state.text,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                is ImagePositionScreenUiState.ImageState.Detected -> {
                    AsyncImage(
                        model = image.imageUri,
                        contentDescription = null,
                        modifier = Modifier
                            .aspectRatio(state.aspectRatio)
                            .faceFrames(state.faceFrames)
                            .clickable(
                                onClickLabel = "拡大",
                                onClick = image.listener::onClick,
                            ),
                        contentScale = ContentScale.FillBounds,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val state = image.state
            if (state is ImagePositionScreenUiState.ImageState.Detected) {
                state.detectionTimes.forEach { time ->
                    ColorLabel(
                        text = time.text,
                        color = time.type.color,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorLabel(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private val ImagePositionScreenUiState.FaceFrameType.color: Color
    get() = when (this) {
        ImagePositionScreenUiState.FaceFrameType.AnimeModel -> AnimeModelFrameColor
        ImagePositionScreenUiState.FaceFrameType.MlKit -> MlKitFrameColor
    }

private val ImagePositionScreenUiState.FaceFrameType.strokeWidth: Dp
    get() = when (this) {
        ImagePositionScreenUiState.FaceFrameType.AnimeModel -> 2.dp
        ImagePositionScreenUiState.FaceFrameType.MlKit -> 6.dp
    }

private fun Modifier.faceFrames(frames: List<ImagePositionScreenUiState.FaceFrame>): Modifier {
    return drawWithContent {
        drawContent()
        // 枠が完全に重なっても両方の色が見えるよう、太い枠から順に描く
        frames.sortedByDescending { it.type.strokeWidth }.forEach { frame ->
            drawRect(
                color = frame.type.color,
                topLeft = Offset(x = frame.left * size.width, y = frame.top * size.height),
                size = Size(
                    width = (frame.right - frame.left) * size.width,
                    height = (frame.bottom - frame.top) * size.height,
                ),
                style = Stroke(width = frame.type.strokeWidth.toPx()),
            )
        }
    }
}

@Composable
@Preview(widthDp = 600, heightDp = 700)
private fun Preview() {
    MaterialTheme {
        ImagePositionScreen(
            uiState = ImagePositionScreenUiState(
                detectors = listOf(
                    ImagePositionScreenUiState.Detector(
                        text = "face_detect_v1.4_n",
                        type = ImagePositionScreenUiState.FaceFrameType.AnimeModel,
                    ),
                    ImagePositionScreenUiState.Detector(
                        text = "ML Kit",
                        type = ImagePositionScreenUiState.FaceFrameType.MlKit,
                    ),
                ),
                content = ImagePositionScreenUiState.Content.Images(
                    images = List(6) { index ->
                        ImagePositionScreenUiState.Image(
                            imageUri = Uri.parse("preview:$index"),
                            state = ImagePositionScreenUiState.ImageState.Detected(
                                aspectRatio = if (index % 2 == 0) 1.5f else 0.7f,
                                faceFrames = ImagePositionScreenUiState.FaceFrameType.entries.map { type ->
                                    ImagePositionScreenUiState.FaceFrame(
                                        left = 0.3f,
                                        top = 0.2f,
                                        right = 0.6f,
                                        bottom = 0.5f,
                                        type = type,
                                    )
                                },
                                detectionTimes = ImagePositionScreenUiState.FaceFrameType.entries.map { type ->
                                    ImagePositionScreenUiState.DetectionTime(text = "45ms", type = type)
                                },
                            ),
                            listener = object : ImagePositionScreenUiState.ImageListener {
                                override fun onClick() = Unit
                            },
                        )
                    },
                ),
                enlargedImage = null,
                listener = object : ImagePositionScreenUiState.Listener {
                    override fun onStart() = Unit
                    override fun onClickBack() = Unit
                    override fun onReachEnd() = Unit
                    override fun onCloseEnlargedImage() = Unit
                },
            ),
        )
    }
}
