package net.matsudamper.allintoolscreensaver.adapter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
        FaceDetectionModelScreenViewModel(
            modelRepository = GlobalContext.get().get(),
        )
    },
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel.eventHandler) {
        viewModel.eventHandler.collect(
            object : FaceDetectionModelScreenViewModel.Event {
                override fun onBack() {
                    backStack.removeLastOrNull()
                }

                override fun onNavigateToPreview() {
                    backStack.add(NavKeys.ImagePositionInspection)
                }
            },
        )
    }

    FaceDetectionModelScreen(
        uiState = uiState,
        modifier = modifier,
    )
}
