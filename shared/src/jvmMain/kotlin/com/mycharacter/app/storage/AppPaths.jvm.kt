package com.mycharacter.app.storage

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image as SkiaImage
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.image.BufferedImage
import java.io.File
import java.io.FilenameFilter
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

actual object PlatformBridge {

    actual fun appDataDir(): String {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val base = if (os.contains("win")) {
            System.getenv("LOCALAPPDATA")
                ?: File(System.getProperty("user.home"), "AppData/Local").absolutePath
        } else {
            System.getProperty("user.home") ?: "."
        }
        val dir = File(base, "MyCharacter")
        if (!dir.exists()) dir.mkdirs()
        return dir.absolutePath
    }

    actual fun availableStorageBytes(path: String): Long {
        val target = File(path).let { if (it.exists()) it else it.parentFile ?: File(".") }
        return runCatching { Files.getFileStore(target.toPath()).usableSpace }
            .getOrElse { target.usableSpace }
    }

    actual fun recommendedCpuThreads(): Int {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        return (cores - 2).coerceIn(2, 8)
    }

    actual fun isDesktopPlatform(): Boolean = true

    actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? =
        runCatching {
            SkiaImage.makeFromEncoded(bytes).toComposeImageBitmap()
        }.getOrNull()

    actual fun readFileBytes(path: String): ByteArray? =
        runCatching {
            val file = File(path)
            if (file.isFile) file.readBytes() else null
        }.getOrNull()

    actual fun importAvatarImage(sourceUriOrPath: String, destFilePath: String): Boolean =
        runCatching {
            val src = File(sourceUriOrPath)
            if (!src.isFile) return false
            val original = ImageIO.read(src) ?: return false
            val maxDim = 512
            val w = original.width
            val h = original.height
            val scale = minOf(1.0, maxDim.toDouble() / maxOf(w, h).toDouble())
            val nw = (w * scale).toInt().coerceAtLeast(1)
            val nh = (h * scale).toInt().coerceAtLeast(1)

            val resized = BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB)
            val g: Graphics2D = resized.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.drawImage(original, 0, 0, nw, nh, null)
            g.dispose()

            val dest = File(destFilePath)
            dest.parentFile?.mkdirs()
            val tmp = File(dest.parentFile, "${dest.name}.tmp")
            ImageIO.write(resized, "png", tmp)
            Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
            true
        }.getOrDefault(false)

    actual fun importLocalModel(
        sourceUriOrPath: String,
        destModelPath: String,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit,
    ): Boolean = runCatching {
        val src = File(sourceUriOrPath)
        if (!src.isFile || src.length() < 50_000_000L) return false
        val total = src.length()
        val dest = File(destModelPath)
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, "${dest.name}.import.tmp")
        src.inputStream().use { input ->
            tmp.outputStream().use { output ->
                val buf = ByteArray(256 * 1024)
                var copied = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    output.write(buf, 0, read)
                    copied += read
                    onProgress(copied, total)
                }
            }
        }
        Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING)
        true
    }.getOrDefault(false)

    actual fun pickImageFile(onResult: (String?) -> Unit) {
        SwingUtilities.invokeLater {
            val dialog = FileDialog(null as Frame?, "Select Photo", FileDialog.LOAD)
            dialog.filenameFilter = FilenameFilter { _, name ->
                val lower = name.lowercase()
                lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp")
            }
            dialog.isVisible = true
            val path = if (dialog.directory != null && dialog.file != null) {
                File(dialog.directory, dialog.file).absolutePath
            } else {
                null
            }
            onResult(path)
        }
    }

    actual fun pickGgufFile(onResult: (String?) -> Unit) {
        SwingUtilities.invokeLater {
            val dialog = FileDialog(null as Frame?, "Select Qwen3.5 .gguf Model", FileDialog.LOAD)
            dialog.filenameFilter = FilenameFilter { _, name ->
                name.lowercase().endsWith(".gguf")
            }
            dialog.isVisible = true
            val path = if (dialog.directory != null && dialog.file != null) {
                File(dialog.directory, dialog.file).absolutePath
            } else {
                null
            }
            onResult(path)
        }
    }

    actual fun copyToClipboard(text: String) {
        runCatching {
            val selection = StringSelection(text)
            Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
        }
    }

    actual fun extraModelDirs(): List<String> = emptyList()

    actual fun currentTimeMillis(): Long = System.currentTimeMillis()

    actual fun randomUuid(): String = UUID.randomUUID().toString()
}
