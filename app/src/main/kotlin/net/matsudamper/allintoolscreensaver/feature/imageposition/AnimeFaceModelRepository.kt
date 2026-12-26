package net.matsudamper.allintoolscreensaver.feature.imageposition

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class AnimeFaceModelRepository(context: Context) {
    private val directory = File(context.noBackupFilesDir, "models")
    private val modelFile = File(directory, "$MODEL_NAME.onnx")
    private val mutex = Mutex()

    private val mutableStateFlow = MutableStateFlow(
        if (modelFile.exists()) State.Downloaded(modelFile) else State.NotDownloaded,
    )
    val stateFlow: StateFlow<State> = mutableStateFlow.asStateFlow()

    suspend fun download() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (modelFile.exists()) return@withLock
                val temporaryFile = File(directory, "${modelFile.name}.download")
                var result: State = State.NotDownloaded
                try {
                    mutableStateFlow.value = State.Downloading(progress = 0f)
                    directory.mkdirs()
                    downloadTo(temporaryFile)
                    if (!temporaryFile.renameTo(modelFile)) throw IOException("モデルを保存できませんでした")
                    result = State.Downloaded(modelFile)
                } catch (exception: IOException) {
                    Log.w(TAG, "モデルのダウンロードに失敗しました", exception)
                    result = State.Failed
                } finally {
                    temporaryFile.delete()
                    mutableStateFlow.value = result
                }
            }
        }
    }

    suspend fun delete() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                modelFile.delete()
                mutableStateFlow.value = State.NotDownloaded
            }
        }
    }

    private suspend fun downloadTo(file: File) {
        val connection = URL(MODEL_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT.inWholeMilliseconds.toInt()
        connection.readTimeout = TIMEOUT.inWholeMilliseconds.toInt()
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var downloadedBytes = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val readBytes = input.read(buffer)
                        if (readBytes < 0) break
                        output.write(buffer, 0, readBytes)
                        digest.update(buffer, 0, readBytes)
                        downloadedBytes += readBytes
                        mutableStateFlow.value = State.Downloading(
                            progress = (downloadedBytes.toFloat() / MODEL_BYTES).coerceAtMost(1f),
                        )
                    }
                }
            }
            if (digest.digest().toHexString() != MODEL_SHA256) {
                throw IOException("モデルのハッシュが一致しません")
            }
        } finally {
            connection.disconnect()
        }
    }

    sealed interface State {
        data object NotDownloaded : State
        data class Downloading(val progress: Float) : State
        data class Downloaded(val file: File) : State
        data object Failed : State
    }

    companion object {
        const val MODEL_NAME = "face_detect_v1.4_n"
        const val MODEL_OVERVIEW_URL = "https://huggingface.co/deepghs/anime_face_detection"
        const val MODEL_BYTES = 12_102_558L
        private const val MODEL_URL =
            "$MODEL_OVERVIEW_URL/resolve/784dc4c0bb692351ddcdbe6131a050b17d3025d5/$MODEL_NAME/model.onnx"
        private const val MODEL_SHA256 = "fd860b650a4377046842c3cd80d01b0b408bdfbdb4acee5759630f82c6ef04a9"
        private const val BUFFER_SIZE = 64 * 1024
        private const val TAG = "AnimeFaceModel"
        private val TIMEOUT = 30.seconds
    }
}
