package net.matsudamper.allintoolscreensaver.feature.imageposition

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.time.Duration
import kotlin.time.measureTimedValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import ai.onnxruntime.OrtException
import net.matsudamper.allintoolscreensaver.feature.FaceDetectionManager

class ImagePositionInspector(
    private val context: Context,
    private val faceDetectionManager: FaceDetectionManager,
) {
    /** モデルの読み込みを1回で済ませるため、複数の画像をまとめて受け取る */
    fun inspect(uris: List<Uri>, animeModelFile: File?): Flow<InspectionResult> {
        return flow {
            val animeDetector = animeModelFile?.let { createAnimeDetector(it) }
            try {
                uris.forEach { uri ->
                    emit(InspectionResult(uri = uri, inspection = inspect(uri = uri, animeDetector = animeDetector)))
                }
            } finally {
                animeDetector?.close()
            }
        }.flowOn(Dispatchers.Default)
    }

    suspend fun detectFaces(uri: Uri, model: FaceDetectionModel, animeModelFile: File?): List<NormalizedRect> {
        return when (model) {
            FaceDetectionModel.None -> listOf()
            FaceDetectionModel.MlKit -> faceDetectionManager.detectFaces(uri)?.faces.orEmpty()
            FaceDetectionModel.AnimeFace -> detectAnimeFaces(uri = uri, modelFile = animeModelFile)
        }
    }

    private suspend fun detectAnimeFaces(uri: Uri, modelFile: File?): List<NormalizedRect> {
        return withContext(Dispatchers.Default) {
            val detector = modelFile?.let { createAnimeDetector(it) } ?: return@withContext listOf()
            detector.use {
                val bitmap = loadBitmap(uri) ?: return@withContext listOf()
                val detection = detectAnimeFaces(detector = detector, bitmap = bitmap)
                bitmap.recycle()
                detection?.faces.orEmpty()
            }
        }
    }

    private suspend fun inspect(uri: Uri, animeDetector: AnimeFaceDetector?): Inspection? {
        val bitmap = loadBitmap(uri) ?: return null
        val aspectRatio = bitmap.width.toFloat() / bitmap.height
        val animeModel = animeDetector?.let { detectAnimeFaces(detector = it, bitmap = bitmap) }
        bitmap.recycle()
        return Inspection(
            aspectRatio = aspectRatio,
            mlKit = faceDetectionManager.detectFaces(uri)?.let { result ->
                Detection(faces = result.faces, elapsed = result.elapsed)
            },
            animeModel = animeModel,
        )
    }

    private fun createAnimeDetector(modelFile: File): AnimeFaceDetector? {
        return try {
            AnimeFaceDetector(modelFile)
        } catch (exception: OrtException) {
            Log.w(TAG, "モデルを読み込めませんでした", exception)
            null
        }
    }

    private fun detectAnimeFaces(detector: AnimeFaceDetector, bitmap: Bitmap): Detection? {
        return try {
            val (faces, elapsed) = measureTimedValue { detector.detect(bitmap) }
            Detection(faces = faces.map { it.rect }, elapsed = elapsed)
        } catch (exception: OrtException) {
            Log.w(TAG, "アニメ顔の検出に失敗しました", exception)
            null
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

    data class InspectionResult(
        val uri: Uri,
        val inspection: Inspection?,
    )

    data class Inspection(
        val aspectRatio: Float,
        val mlKit: Detection?,
        val animeModel: Detection?,
    )

    data class Detection(
        val faces: List<NormalizedRect>,
        val elapsed: Duration,
    )

    companion object {
        private const val TAG = "ImagePosition"
    }
}
