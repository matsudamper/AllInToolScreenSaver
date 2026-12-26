package net.matsudamper.allintoolscreensaver.feature.imageposition

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import androidx.compose.ui.Alignment
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.time.Duration
import kotlin.time.measureTimedValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import ai.onnxruntime.OrtException
import net.matsudamper.allintoolscreensaver.feature.FaceDetectionManager

class ImagePositionInspector(
    private val context: Context,
    private val faceDetectionManager: FaceDetectionManager,
) {
    private val saliencyAnalyzer = SaliencyAnalyzer()

    /** 読み込めない画像は null を流す */
    fun inspect(uris: List<Uri>, animeModelFile: File?): Flow<Inspection?> {
        return flow {
            val detector = animeModelFile?.let { createDetector(it) }
            try {
                uris.forEach { uri ->
                    emit(
                        inspect(
                            uri = uri,
                            detector = detector,
                            animeModelAvailable = animeModelFile != null,
                        ),
                    )
                }
            } finally {
                detector?.close()
            }
        }.flowOn(Dispatchers.Default)
    }

    fun calculateCurrentAlignment(result: FaceDetectionManager.DetectionResult?): Alignment {
        return faceDetectionManager.calculateAlignment(result?.faces.orEmpty())
    }

    private suspend fun inspect(
        uri: Uri,
        detector: AnimeFaceDetector?,
        animeModelAvailable: Boolean,
    ): Inspection? {
        val bitmap = loadBitmap(uri) ?: return null
        val (saliency, saliencyElapsed) = measureTimedValue { saliencyAnalyzer.analyze(bitmap) }
        val animeFaces = when {
            !animeModelAvailable -> AnimeFaceResult.ModelMissing
            detector == null -> AnimeFaceResult.Failed
            else -> detectAnimeFaces(detector = detector, bitmap = bitmap)
        }
        val aspectRatio = bitmap.width.toFloat() / bitmap.height
        bitmap.recycle()

        return Inspection(
            uri = uri,
            aspectRatio = aspectRatio,
            mlKit = faceDetectionManager.detectFaces(uri),
            animeFaces = animeFaces,
            saliency = saliency,
            saliencyElapsed = saliencyElapsed,
        )
    }

    private fun createDetector(modelFile: File): AnimeFaceDetector? {
        return try {
            AnimeFaceDetector(modelFile)
        } catch (exception: OrtException) {
            Log.w(TAG, "モデルを読み込めませんでした", exception)
            null
        }
    }

    private fun detectAnimeFaces(detector: AnimeFaceDetector, bitmap: Bitmap): AnimeFaceResult {
        return try {
            val (faces, elapsed) = measureTimedValue { detector.detect(bitmap) }
            AnimeFaceResult.Detected(faces = faces, elapsed = elapsed)
        } catch (exception: OrtException) {
            Log.w(TAG, "アニメ顔の検出に失敗しました", exception)
            AnimeFaceResult.Failed
        }
    }

    private fun loadBitmap(uri: Uri): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val ratio = AnimeFaceDetector.INPUT_MAX_SIZE.toFloat() / max(info.size.width, info.size.height)
                if (ratio < 1f) {
                    decoder.setTargetSize(
                        (info.size.width * ratio).toInt().coerceAtLeast(1),
                        (info.size.height * ratio).toInt().coerceAtLeast(1),
                    )
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } catch (exception: IOException) {
            Log.w(TAG, "画像を読み込めませんでした", exception)
            null
        }
    }

    data class Inspection(
        val uri: Uri,
        val aspectRatio: Float,
        val mlKit: FaceDetectionManager.DetectionResult?,
        val animeFaces: AnimeFaceResult,
        val saliency: SaliencyProfile,
        val saliencyElapsed: Duration,
    )

    sealed interface AnimeFaceResult {
        data object ModelMissing : AnimeFaceResult
        data object Failed : AnimeFaceResult
        data class Detected(
            val faces: List<AnimeFaceDetector.Face>,
            val elapsed: Duration,
        ) : AnimeFaceResult
    }

    companion object {
        private const val TAG = "ImagePosition"
    }
}
