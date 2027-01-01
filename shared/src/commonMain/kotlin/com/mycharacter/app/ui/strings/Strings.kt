package com.mycharacter.app.ui.strings

import androidx.compose.ui.text.style.TextDirection

object Strings {
    const val appName = "My Character"
    const val offlineBadge = "100% Offline"
    const val searchPlaceholder = "Search characters..."
    const val newCharacter = "New Character"
    const val editCharacter = "Edit Character"
    const val personasTitle = "My Personas"
    const val myPersonas = "My Personas"
    const val newPersona = "New Persona"
    const val editPersona = "Edit Persona"
    const val switchPersona = "Switch Persona"
    const val activePersonaBadge = "Active"
    const val deletePersona = "Delete Persona"
    const val settings = "Settings"
    const val noCharactersTitle = "Create your first AI character"
    const val noCharactersSubtitle = "Everything runs locally on your device using Qwen3.5 4B — private and completely offline."
    const val startChat = "Chat"
    fun chatsCountLabel(n: Int): String = if (n == 1) "1 chat" else "$n chats"
    const val messagePlaceholder = "Message..."
    const val continueTurn = "Continue"
    const val regenerate = "Regenerate"
    const val copy = "Copy"
    const val copied = "Copied"
    const val edit = "Edit"
    const val editMessage = "Edit Message"
    const val deleteMessage = "Delete Message"
    const val stopGenerating = "Stop"
    const val newChat = "New Chat"
    const val chatHistory = "Chats"
    const val deleteChat = "Delete chat"
    const val deleteCharacter = "Delete character"
    const val confirmDelete = "Are you sure you want to delete this?"
    const val cancel = "Cancel"
    const val save = "Save"
    const val delete = "Delete"
    const val back = "Back"
    const val nameLabel = "Name"
    const val avatarLabel = "Avatar Photo"
    const val pickPhoto = "Choose Photo"
    const val removePhoto = "Remove"
    const val characterDescriptionLabel = "Character Definition (Personality, Tone, Backstory)"
    const val characterDescriptionHint = "Describe how this character thinks, speaks, behaves, and their background..."
    const val firstMessageLabel = "First Message (Greeting)"
    const val firstMessageHint = "The opening message this character sends when a new chat begins..."
    const val personaNameLabel = "Persona Name"
    const val personaDescriptionLabel = "Persona Description"
    const val personaDescriptionHint = "Describe this identity, role, or traits so characters remember who you are..."
    const val personaSubtitle = "Your active Persona is included in the system prompt and its photo appears beside your messages."
    const val modelSetupTitle = "Local AI Model"
    const val modelSetupSubtitle = "My Character runs Qwen3.5 offline via llama.cpp. Choose Ultra-Fast 0.8B for near-instant speed, 2B for fast balance, or 4B for deepest storytelling."
    const val modelVariantLabel = "Model Package"
    const val modelSizeLabel = "Download Size"
    const val freeSpaceLabel = "Available Storage"
    const val downloadAndInstall = "Download & Install"
    const val pauseDownload = "Pause"
    const val resumeDownload = "Resume"
    const val cancelDownload = "Cancel"
    const val importLocalGguf = "Use Existing .gguf File"
    const val verifyingModel = "Verifying model file..."
    const val modelReady = "Model Ready"
    const val retry = "Retry"
    const val contextWindowTitle = "Context Window"
    const val context16kLabel = "16K tokens (Balanced)"
    const val context32kLabel = "32K tokens (Extended)"
    const val contextHint = "16K remembers long chats while keeping phones cool and responsive. 32K uses extra RAM."
    const val replyLengthTitle = "Reply Length"
    const val replyLengthShort = "Short"
    const val replyLengthBalanced = "Medium"
    const val replyLengthLong = "Long"
    const val temperatureTitle = "Creativity (Temperature)"
    const val threadsTitle = "CPU Threads"
    const val threadsAuto = "Auto (Thermal-safe)"
    const val gpuOffloadTitle = "GPU Acceleration (Vulkan)"
    const val gpuOffloadHint = "Offload model layers to GPU on Windows when supported."
    const val modelStatusTitle = "Installed Model"
    const val storagePathTitle = "Local Data Folder"
    const val privacyNotice = "Offline guarantee: After model installation, zero data is sent to any server. All characters, personas, and chats stay on this device."
    const val thinkingHint = "Typing..."
    const val emptyNameError = "Please enter a name."
    const val untitledChat = "New Chat"
}

/**
 * Detects whether [text] uses RTL characters (Persian/Arabic) so both English and Persian
 * messages inside chats render cleanly with proper text direction.
 */
fun detectTextDirection(text: String): TextDirection {
    var rtlCount = 0
    var ltrCount = 0
    var firstStrongRtl: Boolean? = null

    for (ch in text) {
        val dir = ch.directionality
        val isRtl = dir == CharDirectionality.RIGHT_TO_LEFT ||
            dir == CharDirectionality.RIGHT_TO_LEFT_ARABIC
        val isLtr = dir == CharDirectionality.LEFT_TO_RIGHT
        if (isRtl) {
            if (firstStrongRtl == null) firstStrongRtl = true
            rtlCount++
        } else if (isLtr) {
            if (firstStrongRtl == null) firstStrongRtl = false
            ltrCount++
        }
    }

    if (firstStrongRtl == null) return TextDirection.Content
    if (rtlCount > 0 && ltrCount == 0) return TextDirection.Rtl
    if (ltrCount > 0 && rtlCount == 0) return TextDirection.Ltr
    return if (rtlCount * 2 >= ltrCount && firstStrongRtl) {
        TextDirection.Rtl
    } else if (rtlCount > ltrCount * 2) {
        TextDirection.Rtl
    } else if (firstStrongRtl) {
        TextDirection.Rtl
    } else {
        TextDirection.Ltr
    }
}

private fun formatDecimal(value: Double, decimals: Int): String {
    val factor = if (decimals == 2) 100.0 else 10.0
    val rounded = kotlin.math.round(value * factor).toLong()
    val intPart = rounded / factor.toLong()
    val fracPart = (rounded % factor.toLong()).toString().padStart(decimals, '0')
    return "$intPart.$fracPart"
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${formatDecimal(kb, 1)} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return "${formatDecimal(mb, 1)} MB"
    val gb = mb / 1024.0
    return "${formatDecimal(gb, 2)} GB"
}
