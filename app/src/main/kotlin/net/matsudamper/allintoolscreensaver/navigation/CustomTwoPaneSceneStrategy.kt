package net.matsudamper.allintoolscreensaver.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.Scene
import androidx.navigation3.scene.SceneStrategy
import androidx.navigation3.scene.SceneStrategyScope
import androidx.window.core.layout.WindowSizeClass

class CustomTwoPaneSceneStrategy<T : Any>(
    private val windowSizeClass: WindowSizeClass,
) : SceneStrategy<T> {
    override fun SceneStrategyScope<T>.calculateScene(entries: List<NavEntry<T>>): Scene<T>? {
        if (entries.isEmpty()) {
            return null
        }

        return if (isExtended(windowSizeClass)) {
            val extendPane = entries.lastOrNull { it.metadata.containsKey(KEY_EXTEND_PANE) }
            val mainPane = entries.last { !it.metadata.containsKey(KEY_EXTEND_PANE) }

            TwoPaneScene(
                key = listOf(mainPane.contentKey, extendPane?.contentKey),
                previousEntries = entries.dropLast(1),
                firstEntry = mainPane,
                secondEntry = extendPane,
            )
        } else {
            null
        }
    }

    companion object {
        const val KEY_EXTEND_PANE = "extend_pane"

        fun extendPane() = mapOf(KEY_EXTEND_PANE to true)

        fun getExtendPaneWidthRatio(windowSizeClass: WindowSizeClass): Float {
            return if (isExtended(windowSizeClass)) 0.5f else 1f
        }

        private fun isExtended(windowSizeClass: WindowSizeClass): Boolean {
            return windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
        }
    }
}

private data class TwoPaneScene<T : Any>(
    override val key: Any,
    override val previousEntries: List<NavEntry<T>>,
    private val firstEntry: NavEntry<T>,
    private val secondEntry: NavEntry<T>?,
) : Scene<T> {
    override val entries: List<NavEntry<T>>
        get() = listOfNotNull(firstEntry, secondEntry)

    override val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                firstEntry.Content()
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                secondEntry?.Content()
            }
        }
    }
}
