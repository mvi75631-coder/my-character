package com.mycharacter.app.model

import kotlinx.serialization.Serializable

@Serializable
data class CharacterProfile(
    val id: String,
    val name: String,
    val description: String,
    val firstMessage: String,
    val avatarPath: String? = null,
    val accentColorHex: Long = 0xFF6366F1,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
data class UserPersona(
    val id: String = DEFAULT_ID,
    val name: String = "You",
    val description: String = "",
    val avatarPath: String? = null,
    val accentColorHex: Long = 0xFF4F46E5,
    val updatedAtEpochMs: Long = 0L,
) {
    companion object {
        const val DEFAULT_ID = "persona_default"
    }
}

@Serializable
enum class MessageRole {
    USER,
    ASSISTANT,
}

@Serializable
data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val content: String,
    val createdAtEpochMs: Long = 0L,
)

@Serializable
data class ChatSession(
    val id: String,
    val characterId: String,
    val personaId: String? = null,
    val title: String,
    val messages: List<ChatMessage> = emptyList(),
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
enum class ModelVariant(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val fileName: String,
    val downloadUrl: String,
    val exactSizeBytes: Long,
    val summary: String,
) {
    Q08_Q4_K_M(
        id = "qwen3.5-0.8b-q4_k_m",
        displayName = "Qwen3.5 0.8B (Ultra Fast)",
        shortLabel = "Qwen3.5 0.8B",
        fileName = "Qwen3.5-0.8B-Q4_K_M.gguf",
        downloadUrl = "https://huggingface.co/unsloth/Qwen3.5-0.8B-GGUF/resolve/main/Qwen3.5-0.8B-Q4_K_M.gguf",
        exactSizeBytes = 532_517_120L,
        summary = "508 MiB (0.53 GB) • Near-instant replies on phones & laptops",
    ),
    Q2_Q4_K_M(
        id = "qwen3.5-2b-q4_k_m",
        displayName = "Qwen3.5 2B (Fast & Balanced)",
        shortLabel = "Qwen3.5 2B",
        fileName = "Qwen3.5-2B-Q4_K_M.gguf",
        downloadUrl = "https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/main/Qwen3.5-2B-Q4_K_M.gguf",
        exactSizeBytes = 1_280_835_840L,
        summary = "1.19 GiB (1.28 GB) • ~2.5x faster than 4B, recommended balance",
    ),
    IQ4_XS(
        id = "qwen3.5-4b-iq4_xs",
        displayName = "Qwen3.5 4B (IQ4_XS)",
        shortLabel = "Qwen3.5 4B",
        fileName = "Qwen3.5-4B-IQ4_XS.gguf",
        downloadUrl = "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-IQ4_XS.gguf",
        exactSizeBytes = 2_477_053_088L,
        summary = "2.31 GiB (2.48 GB) • Richer 4B roleplay, lighter than Q4_K_M",
    ),
    Q4_K_M(
        id = "qwen3.5-4b-q4_k_m",
        displayName = "Qwen3.5 4B (Q4_K_M)",
        shortLabel = "Qwen3.5 4B",
        fileName = "Qwen3.5-4B-Q4_K_M.gguf",
        downloadUrl = "https://huggingface.co/unsloth/Qwen3.5-4B-GGUF/resolve/main/Qwen3.5-4B-Q4_K_M.gguf",
        exactSizeBytes = 2_740_937_888L,
        summary = "2.55 GiB (2.74 GB) • Maximum 4B quality (slowest on mobile CPUs)",
    );

    companion object {
        fun fromId(id: String?): ModelVariant =
            entries.firstOrNull { it.id == id } ?: Q2_Q4_K_M
    }
}

@Serializable
data class AppSettings(
    val selectedModelVariantId: String = ModelVariant.Q2_Q4_K_M.id,
    val customModelPath: String? = null,
    val activePersonaId: String = UserPersona.DEFAULT_ID,
    val contextSizeTokens: Int = 16384,
    val maxReplyTokens: Int = 200,
    val temperature: Float = 0.75f,
    val topP: Float = 0.9f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.08f,
    val cpuThreads: Int = 0,
    val enableGpuOffload: Boolean = true,
    val configVersion: Int = 1,
) {
    companion object {
        const val CURRENT_CONFIG_VERSION = 2
    }

    fun normalizedContextSize(): Int =
        if (contextSizeTokens >= 24576) 32768 else 16384

    fun selectedVariant(): ModelVariant =
        ModelVariant.fromId(selectedModelVariantId)
}

@Serializable
data class AppSessionSnapshot(
    val lastScreen: AppScreen = AppScreen.HOME,
    val activeCharacterId: String? = null,
    val activeChatId: String? = null,
    val chatDrafts: Map<String, String> = emptyMap(),
    val editingCharacterId: String? = null,
    val draftCharacterName: String = "",
    val draftCharacterDescription: String = "",
    val draftCharacterFirstMessage: String = "",
)

sealed interface DownloadState {
    data object NotInstalled : DownloadState
    data class Paused(val downloadedBytes: Long, val totalBytes: Long) : DownloadState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val bytesPerSecond: Long,
    ) : DownloadState
    data class Verifying(val filePath: String) : DownloadState
    data class Installed(val modelPath: String, val sizeBytes: Long) : DownloadState
    data class Error(
        val message: String,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : DownloadState
}

sealed interface ModelLoadState {
    data object Unloaded : ModelLoadState
    data class Loading(val progress: Float, val statusMessage: String) : ModelLoadState
    data class Ready(val modelPath: String, val contextSize: Int) : ModelLoadState
    data class Failed(val message: String) : ModelLoadState
}

enum class AppScreen {
    MODEL_SETUP,
    HOME,
    CHAT,
    CHARACTER_EDITOR,
    PERSONAS,
    PERSONA_EDITOR,
    SETTINGS,
}
