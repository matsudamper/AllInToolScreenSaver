package net.matsudamper.allintoolscreensaver.ui.facedetection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import net.matsudamper.allintoolscreensaver.ui.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaceDetectionModelScreen(
    uiState: FaceDetectionModelScreenUiState,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = "顔検出モデル") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(uiState.models) { model ->
                ModelCard(model = model)
            }
            item {
                Button(
                    onClick = uiState.listener::onClickPreview,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "プレビュー")
                }
            }
        }
    }
}

@Composable
private fun ModelCard(
    model: FaceDetectionModelScreenUiState.Model,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = model.statusText,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            val action = model.action
            if (action != null) {
                TextButton(onClick = action.listener::onClick) {
                    Text(text = action.text)
                }
            }
        }
    }
}

@Composable
@Preview
private fun Preview() {
    MaterialTheme {
        FaceDetectionModelScreen(
            uiState = FaceDetectionModelScreenUiState(
                models = listOf(
                    FaceDetectionModelScreenUiState.Model(
                        name = "ML Kit",
                        statusText = "組み込み",
                        action = null,
                    ),
                    FaceDetectionModelScreenUiState.Model(
                        name = "face_detect_v1.4_n",
                        statusText = "未ダウンロード（12MB）",
                        action = FaceDetectionModelScreenUiState.Action(
                            text = "ダウンロード",
                            listener = object : FaceDetectionModelScreenUiState.ActionListener {
                                override fun onClick() = Unit
                            },
                        ),
                    ),
                ),
                listener = object : FaceDetectionModelScreenUiState.Listener {
                    override fun onClickBack() = Unit
                    override fun onClickPreview() = Unit
                },
            ),
        )
    }
}
