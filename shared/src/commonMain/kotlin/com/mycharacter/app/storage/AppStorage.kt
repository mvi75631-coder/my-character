package com.mycharacter.app.storage

import com.mycharacter.app.model.AppSessionSnapshot
import com.mycharacter.app.model.AppSettings
import com.mycharacter.app.model.CharacterProfile
import com.mycharacter.app.model.ChatSession
import com.mycharacter.app.model.ModelVariant
import com.mycharacter.app.model.UserPersona

interface LocalStore {
    val rootDir: String
    val avatarsDir: String
    val modelsDir: String

    fun loadSettings(): AppSettings
    fun saveSettings(settings: AppSettings)

    fun loadSessionSnapshot(): AppSessionSnapshot
    fun saveSessionSnapshot(snapshot: AppSessionSnapshot)

    fun listPersonas(): List<UserPersona>
    fun savePersona(persona: UserPersona)
    fun deletePersona(personaId: String)

    fun listCharacters(): List<CharacterProfile>
    fun saveCharacter(character: CharacterProfile)
    fun deleteCharacter(characterId: String)

    fun listChats(characterId: String): List<ChatSession>
    fun listAllChats(): List<ChatSession>
    fun saveChat(session: ChatSession)
    fun deleteChat(chatId: String)

    fun getModelTargetPath(variant: ModelVariant): String
    fun getModelPathIfInstalledForVariant(variant: ModelVariant): String?
    fun getPartialModelPath(variant: ModelVariant): String
    fun getPartialDownloadedBytes(variant: ModelVariant): Long
    fun deletePartialModel(variant: ModelVariant)
    fun getInstalledModelPath(settings: AppSettings): String?
    fun isValidGgufFile(path: String, minSizeBytes: Long = 50_000_000L): Boolean

    fun allocateAvatarPath(prefix: String): String
    fun deleteFileQuietly(path: String?)

    fun seedStarterCharactersIfFirstRun(): List<CharacterProfile>
}

expect fun createLocalStore(rootDir: String = PlatformBridge.appDataDir()): LocalStore
