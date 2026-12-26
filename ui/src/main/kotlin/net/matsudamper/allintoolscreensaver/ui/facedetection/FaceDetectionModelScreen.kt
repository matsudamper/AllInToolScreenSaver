package net.matsudamper.allintoolscreensaver.ui.facedetection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import net.matsudamper.allintoolscreensaver.ui.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FaceDetectionModelScreen(
    uiState: FaceDetectionModelScreenUiState,
    modifier: Modifier = Modifier,
) {
    val deleteDialog = uiState.deleteDialog
    if (deleteDialog != null) {
        DeleteConfirmDialog(deleteDialog = deleteDialog)
    }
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
private fun DeleteConfirmDialog(
    deleteDialog: FaceDetectionModelScreenUiState.DeleteDialog,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        modifier = modifier,
        onDismissRequest = deleteDialog.listener::onDismiss,
        title = { Text(text = "モデルを削除しますか？") },
        text = { Text(text = "${deleteDialog.modelName} を削除します。使うには再度ダウンロードが必要です。") },
        confirmButton = {
            TextButton(onClick = deleteDialog.listener::onConfirm) {
                Text(text = "削除")
            }
        },
        dismissButton = {
            TextButton(onClick = deleteDialog.listener::onDismiss) {
                Text(text = "キャンセル")
            }
        },
    )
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
                .selectable(
                    selected = model.isSelected,
                    enabled = model.radioButtonEnabled,
                    role = Role.RadioButton,
                    onClick = model.listener::onSelect,
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = model.isSelected,
                onClick = null,
                enabled = model.radioButtonEnabled,
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.name,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = model.statusText,
                    style = MaterialTheme.typography.bodySmall,
                )
                if (model.actions.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        model.actions.forEach { action ->
                            TextButton(onClick = action.listener::onClick) {
                                Text(text = action.text)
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
    val modelListener = object : FaceDetectionModelScreenUiState.ModelListener {
        override fun onSelect() = Unit
    }
    fun createAction(text: String) = FaceDetectionModelScreenUiState.Action(
        text = text,
        listener = object : FaceDetectionModelScreenUiState.ActionListener {
            override fun onClick() = Unit
        },
    )
    MaterialTheme {
        FaceDetectionModelScreen(
            uiState = FaceDetectionModelScreenUiState(
                models = listOf(
                    FaceDetectionModelScreenUiState.Model(
                        name = "なし",
                        statusText = "常に中央に表示",
                        isSelected = false,
                        radioButtonEnabled = true,
                        actions = listOf(),
                        listener = modelListener,
                    ),
                    FaceDetectionModelScreenUiState.Model(
                        name = "ML Kit",
                        statusText = "組み込み",
                        isSelected = true,
                        radioButtonEnabled = true,
                        actions = listOf(createAction("概要")),
                        listener = modelListener,
                    ),
                    FaceDetectionModelScreenUiState.Model(
                        name = "face_detect_v1.4_n",
                        statusText = "未ダウンロード（12MB）",
                        isSelected = false,
                        radioButtonEnabled = false,
                        listener = modelListener,
                        actions = listOf("概要", "ダウンロード").map(::createAction),
                    ),
                ),
                deleteDialog = null,
                listener = object : FaceDetectionModelScreenUiState.Listener {
                    override fun onClickBack() = Unit
                    override fun onClickPreview() = Unit
                },
            ),
        )
    }
}
