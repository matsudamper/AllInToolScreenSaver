package net.matsudamper.allintoolscreensaver.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.matsudamper.allintoolscreensaver.feature.setting.SettingsRepository
import net.matsudamper.allintoolscreensaver.ui.screensaver.ScreenSaverScreenUiState

class ScreenSaverScreenViewModel(
    private val settingsRepository: SettingsRepository,
) : ViewModel() {
    private val listener = object : ScreenSaverScreenUiState.Listener {
        override fun onCalendarWidthRatioChanged(ratio: Float) {
            viewModelScope.launch {
                settingsRepository.saveCalendarWidthRatio(ratio)
            }
        }
    }

    val uiState: StateFlow<ScreenSaverScreenUiState> = MutableStateFlow(
        ScreenSaverScreenUiState(
            calendarWidthRatio = null,
            listener = listener,
        ),
    ).also { uiStateFlow ->
        viewModelScope.launch {
            settingsRepository.getCalendarWidthRatioFlow().collect { ratio ->
                uiStateFlow.update { it.copy(calendarWidthRatio = ratio) }
            }
        }
    }.asStateFlow()
}
