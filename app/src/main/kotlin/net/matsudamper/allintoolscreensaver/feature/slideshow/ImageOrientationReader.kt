package net.matsudamper.allintoolscreensaver.feature.slideshow

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ImageOrientationReader(private val context: Context) {
    private val portraitCache = ConcurrentHashMap<Uri, Boolean>()

    suspend fun isPortrait(uri: Uri): Boolean {
        val cached = portraitCache[uri]
        if (cached != null) return cached
        return withContext(Dispatchers.IO) { readIsPortrait(uri) }
            .also { portraitCache[uri] = it }
    }

    private fun readIsPortrait(uri: Uri): Boolean {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val rotationDegrees = context.contentResolver.openInputStream(uri)
                ?.use { ExifInterface(it).rotationDegrees }
                ?: 0
            if (rotationDegrees % 180 == 0) {
                bounds.outHeight > bounds.outWidth
            } else {
                bounds.outWidth > bounds.outHeight
            }
        }.onFailure { exception ->
            Log.w(TAG, "画像の向きを読み込めませんでした", exception)
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "ImageOrientationReader"
    }
}
