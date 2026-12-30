package net.matsudamper.allintoolscreensaver.ui.slideshow

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage

@Composable
internal fun SlideshowImage(
    imageUri: Uri,
    alignmentProvider: PagerItem.AlignmentProvider,
    modifier: Modifier = Modifier,
) {
    val alignment = remember(alignmentProvider) { alignmentProvider.createAlignment() }
    AsyncImage(
        model = imageUri,
        contentDescription = null,
        modifier = modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
        alignment = alignment,
    )
}
