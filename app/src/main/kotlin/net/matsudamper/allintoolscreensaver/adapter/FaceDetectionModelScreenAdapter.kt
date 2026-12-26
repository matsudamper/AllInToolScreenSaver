package net.matsudamper.allintoolscreensaver.adapter

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import net.matsudamper.allintoolscreensaver.navigation.NavKeys
import net.matsudamper.allintoolscreensaver.ui.facedetection.FaceDetectionModelScreen
import net.matsudamper.allintoolscreensaver.viewmodel.FaceDetectionModelScreenViewModel
import org.koin.core.context.GlobalContext

@Composable
fun FaceDetectionModelScreenAdapter(
    backStack: NavBackStack<NavKey>,
    modifier: Modifier = Modifier,
    viewModel: FaceDetectionModelScreenViewModel = viewModel {
        val koin = GlobalContext.get()
        FaceDetectionModelScreenViewModel(
            modelRepository = koin.get(),
            settingsRepository = koin.get(),
        )
    },
) {
    val uiState by viewModel.uiState.collectAsState()
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(viewModel.eventHandler, uriHandler) {
        viewModel.eventHandler.collect(
            object : FaceDetectionModelScreenViewModel.Event {
                override fun onBack() {
                    backStack.removeLastOrNull()
                }

                override fun onNavigateToPreview() {
                    backStack.add(NavKeys.ImagePositionInspection)
                }

                override fun onOpenUrl(url: String) {
                    try {
                        uriHandler.openUri(url)
                    } catch (exception: IllegalArgumentException) {
                        Log.w("FaceDetectionModel", "リンクを開けるアプリがありません", exception)
                    }
                }
            },
        )
    }

    FaceDetectionModelScreen(
        uiState = uiState,
        modifier = modifier,
    )
}
