package net.matsudamper.allintoolscreensaver.ui.imageposition

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
                title = { Text(text = "表示位置の判定") },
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ModelCard(
                    model = uiState.model,
                    onClickAction = uiState.listener::onClickModelAction,
                )
            }
            item {
                InspectionControl(uiState = uiState)
            }
            items(uiState.images) { image ->
                ImageCard(image = image)
            }
        }
    }
}

@Composable
private fun ModelCard(
    model: ImagePositionScreenUiState.Model,
    onClickAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "アニメ顔検出モデル",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = model.name,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = model.statusText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = onClickAction) {
                    Text(text = model.actionButtonText)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                val progress = model.downloadProgress
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun InspectionControl(
    uiState: ImagePositionScreenUiState,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            uiState.screenOrientationOptions.forEach { option ->
                FilterChip(
                    selected = option.isSelected,
                    onClick = option.listener::onClick,
                    label = { Text(text = option.displayText) },
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Button(
                onClick = uiState.listener::onClickReload,
                enabled = uiState.reloadButtonEnabled,
            ) {
                Text(text = "別の画像")
            }
        }
        Text(
            text = uiState.inspectionStatusText,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FrameLegend(color = AnimeModelFrameColor, text = "アニメ顔モデル")
            FrameLegend(color = MlKitFrameColor, text = "ML Kit")
        }
    }
}

@Composable
private fun FrameLegend(
    color: Color,
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(color),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun ImageCard(
    image: ImagePositionScreenUiState.Image,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = image.imageUri,
                    contentDescription = null,
                    modifier = Modifier
                        .aspectRatio(image.aspectRatio)
                        .faceFrames(image.faceFrames),
                    contentScale = ContentScale.FillBounds,
                )
            }
            image.previews.chunked(image.previewColumnCount).forEach { previews ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    previews.forEach { preview ->
                        PositionPreview(
                            imageUri = image.imageUri,
                            aspectRatio = image.previewAspectRatio,
                            preview = preview,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PositionPreview(
    imageUri: Uri,
    aspectRatio: Float,
    preview: ImagePositionScreenUiState.Preview,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        AsyncImage(
            model = imageUri,
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio),
            contentScale = ContentScale.Crop,
            alignment = preview.alignment,
        )
        Text(
            text = preview.title,
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = preview.description,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun Modifier.faceFrames(frames: List<ImagePositionScreenUiState.FaceFrame>): Modifier {
    return drawWithContent {
        drawContent()
        frames.forEach { frame ->
            drawRect(
                color = when (frame.type) {
                    ImagePositionScreenUiState.FaceFrameType.AnimeModel -> AnimeModelFrameColor
                    ImagePositionScreenUiState.FaceFrameType.MlKit -> MlKitFrameColor
                },
                topLeft = Offset(x = frame.left * size.width, y = frame.top * size.height),
                size = Size(
                    width = (frame.right - frame.left) * size.width,
                    height = (frame.bottom - frame.top) * size.height,
                ),
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}

@Composable
@Preview
private fun Preview() {
    MaterialTheme {
        ImagePositionScreen(
            uiState = ImagePositionScreenUiState(
                model = ImagePositionScreenUiState.Model(
                    name = "face_detect_v1.4_n",
                    statusText = "ダウンロード中 40%",
                    downloadProgress = 0.4f,
                    actionButtonText = "キャンセル",
                ),
                screenOrientationOptions = listOf("縦画面", "横画面").mapIndexed { index, text ->
                    ImagePositionScreenUiState.ScreenOrientationOption(
                        displayText = text,
                        isSelected = index == 0,
                        listener = object : ImagePositionScreenUiState.ScreenOrientationOptionListener {
                            override fun onClick() = Unit
                        },
                    )
                },
                inspectionStatusText = "判定中 1/10",
                reloadButtonEnabled = false,
                images = listOf(
                    ImagePositionScreenUiState.Image(
                        imageUri = Uri.EMPTY,
                        aspectRatio = 1.5f,
                        faceFrames = listOf(
                            ImagePositionScreenUiState.FaceFrame(
                                left = 0.6f,
                                top = 0.2f,
                                right = 0.8f,
                                bottom = 0.5f,
                                type = ImagePositionScreenUiState.FaceFrameType.AnimeModel,
                            ),
                        ),
                        previewAspectRatio = 0.5f,
                        previewColumnCount = 4,
                        previews = listOf("中央", "現在の方式", "アニメ顔", "古典的手法").map { title ->
                            ImagePositionScreenUiState.Preview(
                                title = title,
                                description = "左右 80%\n12ms",
                                alignment = Alignment.Center,
                            )
                        },
                    ),
                ),
                listener = object : ImagePositionScreenUiState.Listener {
                    override fun onStart() = Unit
                    override fun onClickBack() = Unit
                    override fun onClickModelAction() = Unit
                    override fun onClickReload() = Unit
                },
            ),
        )
    }
}
