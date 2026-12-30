package net.matsudamper.allintoolscreensaver.ui.screensaver

import androidx.compose.runtime.Immutable

data class ScreenSaverScreenUiState(
    /** 保存済みの幅を読み込むまでは null。既定の幅で一度表示してから幅が変わるのを避ける */
    val calendarWidthRatio: Float?,
    val listener: Listener,
) {
    @Immutable
    interface Listener {
        fun onCalendarWidthRatioChanged(ratio: Float)
    }
}
