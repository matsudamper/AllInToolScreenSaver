package net.matsudamper.allintoolscreensaver.feature

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import kotlin.time.Duration
import kotlin.time.measureTimedValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import net.matsudamper.allintoolscreensaver.feature.imageposition.NormalizedRect

class FaceDetectionManager(private val context: Context) {
    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .build(),
    )

    suspend fun detectFaceAlignment(uri: Uri): Alignment {
        val result = detectFaces(uri) ?: return Alignment.Center
        return calculateAlignment(result.faces)
    }

    suspend fun detectFaces(uri: Uri): DetectionResult? {
        return withContext(Dispatchers.IO) {
            val bitmap = loadBitmap(uri) ?: return@withContext null
            val bitmapWidth = bitmap.width
            val bitmapHeight = bitmap.height
            val (faces, elapsed) = measureTimedValue { detectFaces(bitmap) }
            bitmap.recycle()

            if (faces == null) return@withContext null
            DetectionResult(
                faces = faces.map { face ->
                    NormalizedRect(
                        left = face.left.toFloat() / bitmapWidth,
                        top = face.top.toFloat() / bitmapHeight,
                        right = face.right.toFloat() / bitmapWidth,
                        bottom = face.bottom.toFloat() / bitmapHeight,
                    )
                },
                elapsed = elapsed,
            )
        }
    }

    private fun calculateAlignment(faces: List<NormalizedRect>): Alignment {
        if (faces.isEmpty()) return Alignment.Center

        val faceCenterX = faces.sumOf { it.centerX.toDouble() } / faces.size
        val faceCenterY = faces.sumOf { it.centerY.toDouble() } / faces.size
        return BiasAlignment(
            horizontalBias = (faceCenterX * 2 - 1).toFloat().coerceIn(-1f, 1f),
            verticalBias = (faceCenterY * 2 - 1).toFloat().coerceIn(-1f, 1f),
        )
    }

    private fun loadBitmap(uri: Uri): Bitmap? {
        return runCatching {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.setTargetSampleSize(4)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()
    }

    private suspend fun detectFaces(bitmap: Bitmap): List<Rect>? {
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        return suspendCancellableCoroutine { continuation ->
            detector.process(inputImage)
                .addOnSuccessListener { faces ->
                    continuation.resumeWith(Result.success(faces.map { it.boundingBox }))
                }
                .addOnFailureListener {
                    continuation.resumeWith(Result.success(null))
                }
        }
    }

    data class DetectionResult(
        val faces: List<NormalizedRect>,
        val elapsed: Duration,
    )
}
