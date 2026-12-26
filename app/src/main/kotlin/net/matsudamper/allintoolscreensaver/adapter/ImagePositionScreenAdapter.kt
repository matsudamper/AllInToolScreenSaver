package net.matsudamper.allintoolscreensaver.adapter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavBackStack
import net.matsudamper.allintoolscreensaver.feature.FaceDetectionManager
import net.matsudamper.allintoolscreensaver.feature.ImageManager
import net.matsudamper.allintoolscreensaver.feature.imageposition.ImagePositionInspector
import net.matsudamper.allintoolscreensaver.ui.imageposition.ImagePositionScreen
import net.matsudamper.allintoolscreensaver.viewmodel.ImagePositionScreenViewModel
import org.koin.core.context.GlobalContext

@Composable
fun ImagePositionScreenAdapter(
    backStack: NavBackStack<*>,
    modifier: Modifier = Modifier,
    viewModel: ImagePositionScreenViewModel = viewModel {
        val koin = GlobalContext.get()
        ImagePositionScreenViewModel(
            application = koin.get(),
            settingsRepository = koin.get(),
            imageManager = ImageManager(koin.get()),
            modelRepository = koin.get(),
            inspector = ImagePositionInspector(
                context = koin.get(),
                faceDetectionManager = FaceDetectionManager(koin.get()),
            ),
        )
    },
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel.eventHandler) {
        viewModel.eventHandler.collect(
            object : ImagePositionScreenViewModel.Event {
                override fun onBack() {
                    backStack.removeLastOrNull()
                }
            },
        )
    }

    ImagePositionScreen(
        uiState = uiState,
        modifier = modifier,
    )
}
