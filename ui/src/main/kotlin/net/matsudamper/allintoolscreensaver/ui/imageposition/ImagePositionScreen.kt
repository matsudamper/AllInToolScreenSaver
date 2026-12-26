package net.matsudamper.allintoolscreensaver.ui.imageposition

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = uiState.listener::onClickBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "戻る",
                        )
                    }
                },
                actions = {
                    TextButton(onClick = uiState.listener::onClickModel) {
                        Text(text = uiState.modelButtonText)
                    }
                    TextButton(
                        onClick = uiState.listener::onClickNextImage,
                        enabled = uiState.nextImageButtonEnabled,
                    ) {
                        Text(text = "別の画像")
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

                    is ImagePositionScreenUiState.Content.Image -> {
                        AsyncImage(
                            model = content.imageUri,
                            contentDescription = null,
                            modifier = Modifier
                                .aspectRatio(content.aspectRatio)
                                .faceFrames(content.faceFrames),
                            contentScale = ContentScale.FillBounds,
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
                    DetectorStatus(detector = detector)
                }
            }
        }
    }
}

@Composable
private fun DetectorStatus(
    detector: ImagePositionScreenUiState.Detector,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(detector.type.color),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "${detector.name}  ${detector.statusText}",
            style = MaterialTheme.typography.bodyMedium,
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
                modelButtonText = "ダウンロード",
                nextImageButtonEnabled = true,
                content = ImagePositionScreenUiState.Content.Image(
                    imageUri = Uri.EMPTY,
                    aspectRatio = 1.5f,
                    faceFrames = ImagePositionScreenUiState.FaceFrameType.entries.mapIndexed { index, type ->
                        ImagePositionScreenUiState.FaceFrame(
                            left = 0.2f + index * 0.3f,
                            top = 0.2f,
                            right = 0.4f + index * 0.3f,
                            bottom = 0.5f,
                            type = type,
                        )
                    },
                ),
                detectors = listOf(
                    ImagePositionScreenUiState.Detector(
                        name = "face_detect_v1.4_n",
                        statusText = "45ms",
                        type = ImagePositionScreenUiState.FaceFrameType.AnimeModel,
                    ),
                    ImagePositionScreenUiState.Detector(
                        name = "ML Kit",
                        statusText = "12ms",
                        type = ImagePositionScreenUiState.FaceFrameType.MlKit,
                    ),
                ),
                listener = object : ImagePositionScreenUiState.Listener {
                    override fun onStart() = Unit
                    override fun onClickBack() = Unit
                    override fun onClickModel() = Unit
                    override fun onClickNextImage() = Unit
                },
            ),
        )
    }
}
