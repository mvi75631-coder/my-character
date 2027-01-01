package com.mycharacter.app.storage

import com.mycharacter.app.model.AppSessionSnapshot
import com.mycharacter.app.model.AppSettings
import com.mycharacter.app.model.CharacterProfile
import com.mycharacter.app.model.ChatSession
import com.mycharacter.app.model.ModelVariant
import com.mycharacter.app.model.UserPersona
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class FileBasedLocalStore(override val rootDir: String) : LocalStore {

    private val root = File(rootDir).apply { mkdirs() }
    private val charactersDir = File(root, "characters").apply { mkdirs() }
    private val chatsDir = File(root, "chats").apply { mkdirs() }
    private val personasDir = File(root, "personas").apply { mkdirs() }
    private val avatarsFolder = File(root, "avatars").apply { mkdirs() }
    private val modelsFolder = File(root, "models").apply { mkdirs() }

    private val settingsFile = File(root, "settings.json")
    private val sessionSnapshotFile = File(root, "session_state.json")
    private val legacyPersonaFile = File(root, "persona.json")
    private val seededFlagFile = File(root, ".starter_seeded_v1")

    private val ioLock = Any()

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override val avatarsDir: String
        get() = avatarsFolder.absolutePath

    override val modelsDir: String
        get() = modelsFolder.absolutePath

    override fun loadSettings(): AppSettings = synchronized(ioLock) {
        if (!settingsFile.isFile) {
            return AppSettings(configVersion = AppSettings.CURRENT_CONFIG_VERSION)
        }
        return runCatching {
            json.decodeFromString<AppSettings>(settingsFile.readText(Charsets.UTF_8))
        }.getOrElse { AppSettings(configVersion = AppSettings.CURRENT_CONFIG_VERSION) }
    }

    override fun saveSettings(settings: AppSettings) = synchronized(ioLock) {
        writeTextAtomic(settingsFile, json.encodeToString(settings))
    }

    override fun loadSessionSnapshot(): AppSessionSnapshot = synchronized(ioLock) {
        if (!sessionSnapshotFile.isFile) return AppSessionSnapshot()
        return runCatching {
            json.decodeFromString<AppSessionSnapshot>(sessionSnapshotFile.readText(Charsets.UTF_8))
        }.getOrElse { AppSessionSnapshot() }
    }

    override fun saveSessionSnapshot(snapshot: AppSessionSnapshot) = synchronized(ioLock) {
        writeTextAtomic(sessionSnapshotFile, json.encodeToString(snapshot))
    }

    override fun listPersonas(): List<UserPersona> = synchronized(ioLock) {
        // One-time migration from legacy single persona.json
        val existingFiles = personasDir.listFiles { f -> f.isFile && f.extension == "json" }.orEmpty()
        if (existingFiles.isEmpty() && legacyPersonaFile.isFile) {
            runCatching {
                val legacy = json.decodeFromString<UserPersona>(legacyPersonaFile.readText(Charsets.UTF_8))
                val migrated = legacy.copy(id = UserPersona.DEFAULT_ID)
                savePersona(migrated)
            }
        }

        val files = personasDir.listFiles { f -> f.isFile && f.extension == "json" }.orEmpty()
        if (files.isEmpty()) {
            val defaultPersona = UserPersona(
                id = UserPersona.DEFAULT_ID,
                name = "You",
                description = "",
                updatedAtEpochMs = PlatformBridge.currentTimeMillis(),
            )
            savePersona(defaultPersona)
            return listOf(defaultPersona)
        }

        return files.mapNotNull { file ->
            runCatching {
                json.decodeFromString<UserPersona>(file.readText(Charsets.UTF_8))
            }.getOrNull()
        }.sortedByDescending { it.updatedAtEpochMs }
    }

    override fun savePersona(persona: UserPersona) = synchronized(ioLock) {
        val safeId = sanitizeId(persona.id)
        val file = File(personasDir, "$safeId.json")
        writeTextAtomic(file, json.encodeToString(persona))
    }

    override fun deletePersona(personaId: String) = synchronized(ioLock) {
        val safeId = sanitizeId(personaId)
        val file = File(personasDir, "$safeId.json")
        val existing = runCatching {
            if (file.isFile) json.decodeFromString<UserPersona>(file.readText(Charsets.UTF_8)) else null
        }.getOrNull()
        file.delete()
        if (existing?.avatarPath != null) {
            deleteFileQuietly(existing.avatarPath)
        }
    }

    override fun listCharacters(): List<CharacterProfile> = synchronized(ioLock) {
        val files = charactersDir.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                json.decodeFromString<CharacterProfile>(file.readText(Charsets.UTF_8))
            }.getOrNull()
        }.sortedByDescending { it.updatedAtEpochMs }
    }

    override fun saveCharacter(character: CharacterProfile) = synchronized(ioLock) {
        val safeId = sanitizeId(character.id)
        val file = File(charactersDir, "$safeId.json")
        writeTextAtomic(file, json.encodeToString(character))
    }

    override fun deleteCharacter(characterId: String) = synchronized(ioLock) {
        val safeId = sanitizeId(characterId)
        val charFile = File(charactersDir, "$safeId.json")
        val existing = runCatching {
            if (charFile.isFile) json.decodeFromString<CharacterProfile>(charFile.readText(Charsets.UTF_8)) else null
        }.getOrNull()
        charFile.delete()
        if (existing?.avatarPath != null) {
            deleteFileQuietly(existing.avatarPath)
        }
        listChats(characterId).forEach { chat ->
            File(chatsDir, "${sanitizeId(chat.id)}.json").delete()
        }
    }

    override fun listChats(characterId: String): List<ChatSession> = synchronized(ioLock) {
        listAllChats().filter { it.characterId == characterId }
    }

    override fun listAllChats(): List<ChatSession> = synchronized(ioLock) {
        val files = chatsDir.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                json.decodeFromString<ChatSession>(file.readText(Charsets.UTF_8))
            }.getOrNull()
        }.sortedByDescending { it.updatedAtEpochMs }
    }

    override fun saveChat(session: ChatSession) = synchronized(ioLock) {
        val file = File(chatsDir, "${sanitizeId(session.id)}.json")
        writeTextAtomic(file, json.encodeToString(session))
    }

    override fun deleteChat(chatId: String) = synchronized(ioLock) {
        File(chatsDir, "${sanitizeId(chatId)}.json").delete()
        Unit
    }

    override fun getModelTargetPath(variant: ModelVariant): String =
        File(modelsFolder, variant.fileName).absolutePath

    override fun getModelPathIfInstalledForVariant(variant: ModelVariant): String? {
        val targetPath = getModelTargetPath(variant)
        val minSize = (variant.exactSizeBytes * 90L) / 100L
        if (isValidGgufFile(targetPath, minSizeBytes = minSize)) {
            return targetPath
        }
        val extraDirs = PlatformBridge.extraModelDirs().map { File(it) }
        for (dir in extraDirs) {
            val candidate = File(dir, variant.fileName)
            if (isValidGgufFile(candidate.absolutePath, minSizeBytes = minSize)) {
                return candidate.absolutePath
            }
        }
        return null
    }

    override fun getPartialModelPath(variant: ModelVariant): String =
        File(modelsFolder, "${variant.fileName}.part").absolutePath

    override fun getPartialDownloadedBytes(variant: ModelVariant): Long {
        val part = File(getPartialModelPath(variant))
        return if (part.isFile) part.length() else 0L
    }

    override fun deletePartialModel(variant: ModelVariant) {
        File(getPartialModelPath(variant)).delete()
    }

    override fun getInstalledModelPath(settings: AppSettings): String? {
        val custom = settings.customModelPath?.takeIf { it.isNotBlank() }
        if (custom != null && isValidGgufFile(custom)) {
            return custom
        }
        val selected = settings.selectedVariant()
        val selectedPath = getModelTargetPath(selected)
        val selectedMinSize = (selected.exactSizeBytes * 90L) / 100L
        if (isValidGgufFile(selectedPath, minSizeBytes = selectedMinSize)) {
            return selectedPath
        }
        for (variant in ModelVariant.entries) {
            val path = getModelTargetPath(variant)
            val minSize = (variant.exactSizeBytes * 90L) / 100L
            if (isValidGgufFile(path, minSizeBytes = minSize)) {
                return path
            }
        }
        val searchDirs = listOf(modelsFolder) + PlatformBridge.extraModelDirs().map { File(it) }
        for (dir in searchDirs.distinctBy { it.absolutePath }) {
            if (!dir.isDirectory) continue
            val ggufs = dir.listFiles { f -> f.isFile && f.extension.equals("gguf", ignoreCase = true) }.orEmpty()
            val match = ggufs.firstOrNull { isValidGgufFile(it.absolutePath, minSizeBytes = 500_000_000L) }
            if (match != null) {
                return match.absolutePath
            }
        }
        return null
    }

    override fun isValidGgufFile(path: String, minSizeBytes: Long): Boolean {
        val file = File(path)
        if (!file.isFile || file.length() < minSizeBytes) return false
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val magic = ByteArray(4)
                if (raf.read(magic) != 4) return false
                magic[0] == 0x47.toByte() &&
                    magic[1] == 0x47.toByte() &&
                    magic[2] == 0x55.toByte() &&
                    magic[3] == 0x46.toByte()
            }
        }.getOrDefault(false)
    }

    override fun allocateAvatarPath(prefix: String): String {
        val safePrefix = sanitizeId(prefix)
        val id = PlatformBridge.randomUuid().take(12)
        return File(avatarsFolder, "${safePrefix}_$id.png").absolutePath
    }

    override fun deleteFileQuietly(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val f = File(path)
            if (f.isFile && f.canonicalPath.startsWith(avatarsFolder.canonicalPath)) {
                f.delete()
            }
        }
    }

    override fun seedStarterCharactersIfFirstRun(): List<CharacterProfile> = synchronized(ioLock) {
        val current = listCharacters()
        if (seededFlagFile.exists() || current.isNotEmpty()) {
            return current
        }
        val now = PlatformBridge.currentTimeMillis()
        val starter = CharacterProfile(
            id = "starter-aria",
            name = "Aria",
            description = "Curious, warm, and imaginative sci-fi archivist aboard an orbital observatory. Narrates actions in third-person inside *asterisks*, speaks thoughtfully, and loves creative storytelling.",
            firstMessage = "*The observatory lights dim as a violet nebula drifts past the viewport. Aria looks up from her glowing holo-map and adjusts the cuff of her coat.* \"You're right on schedule. Have a look at what just crossed sensor range.\"",
            accentColorHex = 0xFF6C7BFF,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        saveCharacter(starter)
        seededFlagFile.writeText("1", Charsets.UTF_8)
        return listCharacters()
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "item" }

    private fun writeTextAtomic(target: File, content: String) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        runCatching {
            Files.move(
                tmp.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        }.onFailure {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

actual fun createLocalStore(rootDir: String): LocalStore = FileBasedLocalStore(rootDir)
