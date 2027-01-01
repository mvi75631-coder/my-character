package com.mycharacter.app.llm

import com.mycharacter.app.model.AppSettings
import com.mycharacter.app.model.DownloadState
import com.mycharacter.app.model.ModelVariant
import com.mycharacter.app.storage.LocalStore
import com.mycharacter.app.storage.PlatformBridge
import com.mycharacter.app.ui.strings.formatBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.atomic.AtomicBoolean

class HttpModelInstaller(private val store: LocalStore) : ModelInstaller {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.NotInstalled)
    override val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    private var downloadJob: Job? = null
    private val pauseRequested = AtomicBoolean(false)
    private val cancelRequested = AtomicBoolean(false)

    override fun refreshStatus(variant: ModelVariant, customModelPath: String?) {
        if (downloadJob?.isActive == true) return
        val custom = customModelPath?.takeIf { it.isNotBlank() }
        if (custom != null && store.isValidGgufFile(custom)) {
            _downloadState.value = DownloadState.Installed(custom, File(custom).length())
            return
        }
        val variantPath = store.getModelPathIfInstalledForVariant(variant)
        if (variantPath != null) {
            _downloadState.value = DownloadState.Installed(variantPath, File(variantPath).length())
            return
        }
        val partialBytes = store.getPartialDownloadedBytes(variant)
        _downloadState.value = if (partialBytes > 0L) {
            DownloadState.Paused(partialBytes, variant.exactSizeBytes)
        } else {
            DownloadState.NotInstalled
        }
    }

    override fun startDownload(variant: ModelVariant) {
        if (downloadJob?.isActive == true) return
        pauseRequested.set(false)
        cancelRequested.set(false)

        val targetPath = store.getModelTargetPath(variant)
        if (store.isValidGgufFile(targetPath, minSizeBytes = variant.exactSizeBytes)) {
            _downloadState.value = DownloadState.Installed(targetPath, File(targetPath).length())
            return
        }

        downloadJob = scope.launch {
            val partFile = File(store.getPartialModelPath(variant))
            partFile.parentFile?.mkdirs()

            var existingBytes = if (partFile.isFile) partFile.length() else 0L
            if (existingBytes > variant.exactSizeBytes) {
                partFile.delete()
                existingBytes = 0L
            }

            val remainingNeeded = (variant.exactSizeBytes - existingBytes).coerceAtLeast(0L)
            val freeBytes = PlatformBridge.availableStorageBytes(store.modelsDir)
            if (freeBytes in 1L until (remainingNeeded + 128L * 1024L * 1024L)) {
                _downloadState.value = DownloadState.Error(
                    message = "Insufficient storage space (${formatBytes(freeBytes)} free, need ${formatBytes(remainingNeeded)}).",
                    downloadedBytes = existingBytes,
                    totalBytes = variant.exactSizeBytes,
                )
                return@launch
            }

            _downloadState.value = DownloadState.Downloading(
                downloadedBytes = existingBytes,
                totalBytes = variant.exactSizeBytes,
                bytesPerSecond = 0L,
            )

            var conn: HttpURLConnection? = null
            try {
                conn = openRedirectAwareConnection(variant.downloadUrl, existingBytes)
                val code = conn.responseCode
                val appendMode = (code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L)
                if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                    throw IllegalStateException("HTTP $code from Hugging Face")
                }
                if (!appendMode && existingBytes > 0L) {
                    partFile.delete()
                    existingBytes = 0L
                }

                val contentLength = conn.contentLengthLong
                val totalBytes = when {
                    appendMode && contentLength > 0L -> existingBytes + contentLength
                    !appendMode && contentLength > 0L -> contentLength
                    else -> variant.exactSizeBytes
                }

                var downloaded = existingBytes
                var lastTickMs = System.currentTimeMillis()
                var lastTickBytes = downloaded
                var smoothedSpeed = 0L

                conn.inputStream.use { input ->
                    FileOutputStream(partFile, appendMode).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (isActive && !pauseRequested.get() && !cancelRequested.get()) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastTickMs
                            if (elapsedMs >= 200L) {
                                val deltaBytes = downloaded - lastTickBytes
                                val instantSpeed = (deltaBytes * 1000L) / elapsedMs.coerceAtLeast(1L)
                                smoothedSpeed = if (smoothedSpeed == 0L) {
                                    instantSpeed
                                } else {
                                    (smoothedSpeed * 3 + instantSpeed) / 4
                                }
                                lastTickMs = now
                                lastTickBytes = downloaded
                                _downloadState.value = DownloadState.Downloading(
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes,
                                    bytesPerSecond = smoothedSpeed,
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (cancelRequested.get()) {
                    partFile.delete()
                    _downloadState.value = DownloadState.NotInstalled
                    return@launch
                }

                if (pauseRequested.get()) {
                    _downloadState.value = DownloadState.Paused(downloaded, totalBytes)
                    return@launch
                }

                _downloadState.value = DownloadState.Verifying(partFile.absolutePath)
                if (!store.isValidGgufFile(partFile.absolutePath, minSizeBytes = variant.exactSizeBytes)) {
                    throw IllegalStateException("Downloaded file failed GGUF verification (size ${partFile.length()} bytes).")
                }

                val targetFile = File(targetPath)
                runCatching {
                    Files.move(
                        partFile.toPath(),
                        targetFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                }.onFailure {
                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        Files.move(partFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                }
                _downloadState.value = DownloadState.Installed(targetFile.absolutePath, targetFile.length())
            } catch (t: Throwable) {
                if (cancelRequested.get()) {
                    partFile.delete()
                    _downloadState.value = DownloadState.NotInstalled
                } else if (pauseRequested.get()) {
                    val saved = if (partFile.isFile) partFile.length() else existingBytes
                    _downloadState.value = DownloadState.Paused(saved, variant.exactSizeBytes)
                } else {
                    val saved = if (partFile.isFile) partFile.length() else existingBytes
                    _downloadState.value = DownloadState.Error(
                        message = t.message ?: "Download failed",
                        downloadedBytes = saved,
                        totalBytes = variant.exactSizeBytes,
                    )
                }
            } finally {
                conn?.disconnect()
            }
        }
    }

    override fun pauseDownload() {
        pauseRequested.set(true)
        downloadJob?.cancel()
    }

    override fun cancelDownload(variant: ModelVariant) {
        cancelRequested.set(true)
        downloadJob?.cancel()
        store.deletePartialModel(variant)
        _downloadState.value = DownloadState.NotInstalled
    }

    override fun importLocalModel(
        sourceUriOrPath: String,
        onImported: (String) -> Unit,
        onError: (String) -> Unit,
    ) {
        scope.launch {
            // If it's already a regular readable local file with valid GGUF header (desktop or direct path), use directly!
            val directFile = File(sourceUriOrPath)
            if (directFile.isFile && store.isValidGgufFile(directFile.absolutePath)) {
                _downloadState.value = DownloadState.Installed(directFile.absolutePath, directFile.length())
                onImported(directFile.absolutePath)
                return@launch
            }
            // Otherwise (Android content:// URI), copy into app models dir cleanly
            val destPath = File(store.modelsDir, "imported_qwen35.gguf").absolutePath
            _downloadState.value = DownloadState.Downloading(0L, 1L, 0L)
            val ok = PlatformBridge.importLocalModel(sourceUriOrPath, destPath) { copied, total ->
                _downloadState.value = DownloadState.Downloading(copied, total.coerceAtLeast(copied), 0L)
            }
            if (ok && store.isValidGgufFile(destPath)) {
                val len = File(destPath).length()
                _downloadState.value = DownloadState.Installed(destPath, len)
                onImported(destPath)
            } else {
                File(destPath).delete()
                _downloadState.value = DownloadState.Error("Selected file is not a valid GGUF model.", 0L, 0L)
                onError("Selected file is not a valid GGUF model.")
            }
        }
    }

    private fun openRedirectAwareConnection(initialUrl: String, rangeStartBytes: Long): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0 until 10) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "MyCharacter/1.0")
                if (rangeStartBytes > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStartBytes-")
                }
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == 303 ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect ($code) without Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many HTTP redirects")
    }
}

actual fun createModelInstaller(store: LocalStore): ModelInstaller = HttpModelInstaller(store)
