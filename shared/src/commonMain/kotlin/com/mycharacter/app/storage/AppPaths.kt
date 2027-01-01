package com.mycharacter.app.storage

import androidx.compose.ui.graphics.ImageBitmap

expect object PlatformBridge {
    fun appDataDir(): String
    fun availableStorageBytes(path: String): Long
    fun recommendedCpuThreads(): Int
    fun isDesktopPlatform(): Boolean
    fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?
    fun readFileBytes(path: String): ByteArray?
    fun importAvatarImage(sourceUriOrPath: String, destFilePath: String): Boolean
    fun importLocalModel(
        sourceUriOrPath: String,
        destModelPath: String,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit,
    ): Boolean
    fun pickImageFile(onResult: (String?) -> Unit)
    fun pickGgufFile(onResult: (String?) -> Unit)
    fun copyToClipboard(text: String)
    fun extraModelDirs(): List<String>
    fun currentTimeMillis(): Long
    fun randomUuid(): String
}
