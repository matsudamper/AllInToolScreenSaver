package net.matsudamper.allintoolscreensaver.ui.screensaver

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull

private const val CalendarMaxWidthRatio = 0.5f
private val CalendarMinWidth = 160.dp

@Composable
fun ScreenSaverScreen(
    uiState: ScreenSaverScreenUiState,
    slideshowContent: @Composable (displayWidthRatio: Float) -> Unit,
    eventAlertContent: @Composable () -> Unit,
    calendarContent: @Composable (resizeHandle: @Composable () -> Unit) -> Unit,
    clockContent: @Composable () -> Unit,
    notificationOverlayContent: @Composable () -> Unit,
    updateIsDarkClockBackground: (Boolean) -> Unit,
    slideShowPagerState: PagerState?,
    modifier: Modifier = Modifier,
) {
    val graphicsLayer = rememberGraphicsLayer()
    var clockRect by remember { mutableStateOf<Rect?>(null) }
    var isCalendarResizing by remember { mutableStateOf(false) }
    val currentUpdateIsDarkClockBackground by rememberUpdatedState(updateIsDarkClockBackground)

    LaunchedEffect(clockRect, slideShowPagerState) {
        snapshotFlow { clockRect.takeUnless { isCalendarResizing } }
            .filterNotNull()
            .combine(snapshotFlow { slideShowPagerState?.currentPage }.filterNotNull()) { rect, _ -> rect }
            .collectLatest { rect ->
                val imageBitmap = graphicsLayer.toImageBitmap()
                if (rect.right > imageBitmap.width || rect.bottom > imageBitmap.height) return@collectLatest
                currentUpdateIsDarkClockBackground(
                    isWhite(
                        rect = rect,
                        imageBitmap = imageBitmap,
                    ),
                )
            }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (uiState.calendarWidthRatio != null) {
            ResizableCalendarLayout(
                initialCalendarWidthRatio = uiState.calendarWidthRatio,
                onResizingChanged = { isCalendarResizing = it },
                onCalendarWidthRatioChanged = { uiState.listener.onCalendarWidthRatioChanged(it) },
                calendarContent = calendarContent,
                modifier = Modifier.fillMaxSize(),
            ) { mainContentWidthRatio ->
                Box(
                    modifier = Modifier.drawWithCache {
                        onDrawWithContent {
                            graphicsLayer.record {
                                this@onDrawWithContent.drawContent()
                            }
                            drawLayer(graphicsLayer)
                        }
                    },
                ) {
                    slideshowContent(mainContentWidthRatio)
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 12.dp,
                            bottom = 12.dp,
                        )
                        .onGloballyPositioned {
                            clockRect = it.boundsInRoot()
                        },
                ) {
                    clockContent()
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                ) {
                    notificationOverlayContent()
                }
            }
        }

        eventAlertContent()
    }
}

@Composable
private fun ResizableCalendarLayout(
    initialCalendarWidthRatio: Float,
    onResizingChanged: (Boolean) -> Unit,
    onCalendarWidthRatioChanged: (Float) -> Unit,
    calendarContent: @Composable (resizeHandle: @Composable () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    mainContent: @Composable BoxScope.(widthRatio: Float) -> Unit,
) {
    var requestedWidthRatio by remember { mutableFloatStateOf(initialCalendarWidthRatio) }

    BoxWithConstraints(modifier = modifier) {
        val screenWidth = maxWidth
        val screenWidthPx = constraints.maxWidth
        val minWidthRatio = (CalendarMinWidth / screenWidth).coerceAtMost(CalendarMaxWidthRatio)
        val widthRatioRange = minWidthRatio..CalendarMaxWidthRatio
        val calendarWidthRatio = requestedWidthRatio.coerceIn(widthRatioRange)

        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(1f),
            ) {
                mainContent(1f - calendarWidthRatio)
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(screenWidth * calendarWidthRatio),
            ) {
                calendarContent {
                    CalendarResizeHandle(
                        onDragStart = {
                            requestedWidthRatio = requestedWidthRatio.coerceIn(widthRatioRange)
                            onResizingChanged(true)
                        },
                        onDrag = { deltaPx -> requestedWidthRatio -= deltaPx / screenWidthPx },
                        onDragEnd = {
                            requestedWidthRatio = requestedWidthRatio.coerceIn(widthRatioRange)
                            onResizingChanged(false)
                            onCalendarWidthRatioChanged(requestedWidthRatio)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarResizeHandle(
    onDragStart: () -> Unit,
    onDrag: (deltaPx: Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .semantics { contentDescription = "カレンダーの幅を変更" }
            .draggable(
                state = rememberDraggableState(onDelta = onDrag),
                orientation = Orientation.Horizontal,
                onDragStarted = { onDragStart() },
                onDragStopped = { onDragEnd() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 32.dp)
                .background(
                    color = MaterialTheme.colorScheme.outline,
                    shape = CircleShape,
                ),
        )
    }
}

private fun isWhite(
    rect: Rect,
    imageBitmap: ImageBitmap,
): Boolean {
    val bitmap = run {
        val bitmap = imageBitmap.asAndroidBitmap()
        if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, true)
        } else {
            bitmap
        }
    }

    val step = 4
    val colorArray = IntArray((rect.width).toInt() * (rect.height).toInt()).also { array ->
        bitmap.getPixels(
            array,
            0,
            rect.width.toInt(),
            rect.left.toInt(),
            rect.top.toInt(),
            rect.width.toInt(),
            rect.height.toInt(),
        )
    }.toList().windowed(size = step, step = step).map { it.first() }

    val vList = run {
        val hsvArray = FloatArray(3)
        colorArray.map { color ->
            android.graphics.Color.colorToHSV(color, hsvArray)
            hsvArray[2]
        }
    }
    val isWhiteCount = vList.count { it > 0.9f }

    val whitePar = isWhiteCount / vList.size.toFloat()
    return whitePar > 0.2f
}
