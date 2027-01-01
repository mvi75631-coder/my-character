package com.mycharacter.app.storage

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.StatFs
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.UUID

object AndroidPlatformHost {
    @Volatile
    lateinit var appContext: Context
        private set

    private var imagePickerLauncher: (((String?) -> Unit) -> Unit)? = null
    private var ggufPickerLauncher: (((String?) -> Unit) -> Unit)? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun registerPickers(
        onPickImage: ((String?) -> Unit) -> Unit,
        onPickGguf: ((String?) -> Unit) -> Unit,
    ) {
        imagePickerLauncher = onPickImage
        ggufPickerLauncher = onPickGguf
    }

    internal fun launchImagePicker(callback: (String?) -> Unit) {
        val launcher = imagePickerLauncher
        if (launcher != null) {
            launcher(callback)
        } else {
            callback(null)
        }
    }

    internal fun launchGgufPicker(callback: (String?) -> Unit) {
        val launcher = ggufPickerLauncher
        if (launcher != null) {
            launcher(callback)
        } else {
            callback(null)
        }
    }
}

actual object PlatformBridge {

    actual fun appDataDir(): String {
        val dir = File(AndroidPlatformHost.appContext.filesDir, "my_character")
        if (!dir.exists()) dir.mkdirs()
        return dir.absolutePath
    }

    actual fun availableStorageBytes(path: String): Long =
        runCatching {
            val target = File(path).let { if (it.exists()) it else it.parentFile ?: AndroidPlatformHost.appContext.filesDir }
            val stat = StatFs(target.absolutePath)
            stat.availableBytes
        }.getOrDefault(0L)

    actual fun recommendedCpuThreads(): Int {
        // Prefer fast big/performance cores on Android to avoid slow LITTLE-core sync stalls and keep UI/IME responsive
        val freqs = (0 until 16).mapNotNull { idx ->
            runCatching {
                val f = File("/sys/devices/system/cpu/cpu$idx/cpufreq/cpuinfo_max_freq")
                if (f.isFile) f.readText().trim().toLongOrNull() else null
            }.getOrNull()
        }
        if (freqs.distinct().size > 1) {
            val minFreq = freqs.min()
            val fastCores = freqs.count { it > minFreq }
            if (fastCores >= 2) {
                return fastCores.coerceIn(2, 4)
            }
        }
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        return (cores / 2).coerceIn(2, 4)
    }

    actual fun isDesktopPlatform(): Boolean = false

    actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? =
        runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()

    actual fun readFileBytes(path: String): ByteArray? =
        runCatching {
            if (path.startsWith("content://") || path.startsWith("file://")) {
                AndroidPlatformHost.appContext.contentResolver
                    .openInputStream(Uri.parse(path))
                    ?.use { it.readBytes() }
            } else {
                val file = File(path)
                if (file.isFile) file.readBytes() else null
            }
        }.getOrNull()

    actual fun importAvatarImage(sourceUriOrPath: String, destFilePath: String): Boolean =
        runCatching {
            val ctx = AndroidPlatformHost.appContext
            val openStream = {
                if (sourceUriOrPath.startsWith("content://") || sourceUriOrPath.startsWith("file://")) {
                    ctx.contentResolver.openInputStream(Uri.parse(sourceUriOrPath))
                } else {
                    File(sourceUriOrPath).takeIf { it.isFile }?.inputStream()
                }
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream()?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return false

            var sampleSize = 1
            while (srcW / sampleSize > 1024 || srcH / sampleSize > 1024) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = openStream()?.use { BitmapFactory.decodeStream(it, null, decodeOpts) } ?: return false

            val maxDim = 512
            val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat())
            val nw = (decoded.width * scale).toInt().coerceAtLeast(1)
            val nh = (decoded.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (nw != decoded.width || nh != decoded.height) {
                Bitmap.createScaledBitmap(decoded, nw, nh, true).also {
                    if (it != decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val dest = File(destFilePath)
            dest.parentFile?.mkdirs()
            val tmp = File(dest.parentFile, "${dest.name}.tmp")
            tmp.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            scaled.recycle()
            if (dest.exists()) dest.delete()
            tmp.renameTo(dest)
        }.getOrDefault(false)

    actual fun importLocalModel(
        sourceUriOrPath: String,
        destModelPath: String,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit,
    ): Boolean = runCatching {
        val ctx = AndroidPlatformHost.appContext
        val uri = if (sourceUriOrPath.startsWith("content://") || sourceUriOrPath.startsWith("file://")) {
            Uri.parse(sourceUriOrPath)
        } else {
            Uri.fromFile(File(sourceUriOrPath))
        }
        val total = ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        val input = ctx.contentResolver.openInputStream(uri) ?: return false

        val dest = File(destModelPath)
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, "${dest.name}.import.tmp")
        var copied = 0L
        input.use { stream ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    copied += read
                    onProgress(copied, if (total > 0) total else copied)
                }
            }
        }
        if (copied < 50_000_000L) {
            tmp.delete()
            return false
        }
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest)
    }.getOrDefault(false)

    actual fun pickImageFile(onResult: (String?) -> Unit) {
        AndroidPlatformHost.launchImagePicker(onResult)
    }

    actual fun pickGgufFile(onResult: (String?) -> Unit) {
        AndroidPlatformHost.launchGgufPicker(onResult)
    }

    actual fun copyToClipboard(text: String) {
        runCatching {
            val clipboard = AndroidPlatformHost.appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("My Character", text))
        }
    }

    actual fun extraModelDirs(): List<String> = buildList {
        val ctx = AndroidPlatformHost.appContext
        ctx.getExternalFilesDir("models")?.absolutePath?.let { add(it) }
        ctx.getExternalFilesDir(null)?.absolutePath?.let { add(it) }
    }.distinct()

    actual fun currentTimeMillis(): Long = System.currentTimeMillis()

    actual fun randomUuid(): String = UUID.randomUUID().toString()
}
