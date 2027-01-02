package net.matsudamper.allintoolscreensaver.feature

import android.net.Uri

class InMemoryCache {
    var imageInfo: ImageInfo? = null

    data class ImageInfo(
        val shuffledImageUris: List<Uri>,
    )
}
