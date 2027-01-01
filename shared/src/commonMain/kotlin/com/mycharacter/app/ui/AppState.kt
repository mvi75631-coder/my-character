package com.mycharacter.app.ui

import com.mycharacter.app.llm.EngineConfig
import com.mycharacter.app.llm.GenerationConfig
import com.mycharacter.app.llm.LlmEngine
import com.mycharacter.app.llm.ModelInstaller
import com.mycharacter.app.llm.PromptComposer
import com.mycharacter.app.llm.createLlmEngine
import com.mycharacter.app.llm.createModelInstaller
import com.mycharacter.app.model.AppScreen
import com.mycharacter.app.model.AppSessionSnapshot
import com.mycharacter.app.model.AppSettings
import com.mycharacter.app.model.CharacterProfile
import com.mycharacter.app.model.ChatMessage
import com.mycharacter.app.model.ChatSession
import com.mycharacter.app.model.DownloadState
import com.mycharacter.app.model.MessageRole
import com.mycharacter.app.model.ModelLoadState
import com.mycharacter.app.model.ModelVariant
import com.mycharacter.app.model.UserPersona
import com.mycharacter.app.storage.LocalStore
import com.mycharacter.app.storage.PlatformBridge
import com.mycharacter.app.storage.createLocalStore
import com.mycharacter.app.ui.components.invalidateAvatarCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CharacterEditorDraft(
    val editingId: String? = null,
    val name: String = "",
    val description: String = "",
    val firstMessage: String = "",
)

class AppController(
    val store: LocalStore = createLocalStore(),
    val installer: ModelInstaller = createModelInstaller(store),
    val engine: LlmEngine = createLlmEngine(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _screen = MutableStateFlow(AppScreen.HOME)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val backStack = mutableListOf<AppScreen>()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _personas = MutableStateFlow<List<UserPersona>>(emptyList())
    val personas: StateFlow<List<UserPersona>> = _personas.asStateFlow()

    private val _characters = MutableStateFlow<List<CharacterProfile>>(emptyList())
    val characters: StateFlow<List<CharacterProfile>> = _characters.asStateFlow()

    private val _allChats = MutableStateFlow<List<ChatSession>>(emptyList())
    val allChats: StateFlow<List<ChatSession>> = _allChats.asStateFlow()

    private val _activeCharacterId = MutableStateFlow<String?>(null)
    val activeCharacterId: StateFlow<String?> = _activeCharacterId.asStateFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _editingCharacterId = MutableStateFlow<String?>(null)
    val editingCharacterId: StateFlow<String?> = _editingCharacterId.asStateFlow()

    private val _editingPersonaId = MutableStateFlow<String?>(null)
    val editingPersonaId: StateFlow<String?> = _editingPersonaId.asStateFlow()

    private val _streamingMessageId = MutableStateFlow<String?>(null)
    val streamingMessageId: StateFlow<String?> = _streamingMessageId.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _chatDrafts = MutableStateFlow<Map<String, String>>(emptyMap())
    val chatDrafts: StateFlow<Map<String, String>> = _chatDrafts.asStateFlow()

    private val _charEditorDraft = MutableStateFlow(CharacterEditorDraft())
    val charEditorDraft: StateFlow<CharacterEditorDraft> = _charEditorDraft.asStateFlow()

    val downloadState: StateFlow<DownloadState> = installer.downloadState
    val modelLoadState: StateFlow<ModelLoadState> = engine.loadState

    private var generationJob: Job? = null
    private var preloadJob: Job? = null
    private var draftSaveJob: Job? = null

    init {
        loadInitialState()
    }

    private fun loadInitialState() {
        var loadedSettings = store.loadSettings()
        var settingsChanged = false
        if (loadedSettings.configVersion < AppSettings.CURRENT_CONFIG_VERSION) {
            val migratedReplyTokens = if (loadedSettings.maxReplyTokens == 768 || loadedSettings.maxReplyTokens == 360) {
                200
            } else {
                loadedSettings.maxReplyTokens
            }
            loadedSettings = loadedSettings.copy(
                maxReplyTokens = migratedReplyTokens,
                configVersion = AppSettings.CURRENT_CONFIG_VERSION,
            )
            settingsChanged = true
        }
        val loadedPersonas = store.listPersonas()
        if (loadedPersonas.none { it.id == loadedSettings.activePersonaId }) {
            loadedSettings = loadedSettings.copy(activePersonaId = loadedPersonas.first().id)
            settingsChanged = true
        }
        if (settingsChanged) {
            store.saveSettings(loadedSettings)
        }

        _settings.value = loadedSettings
        _personas.value = loadedPersonas
        _characters.value = store.seedStarterCharactersIfFirstRun()
        _allChats.value = store.listAllChats()

        val snapshot = store.loadSessionSnapshot()
        _chatDrafts.value = snapshot.chatDrafts
        _charEditorDraft.value = CharacterEditorDraft(
            editingId = snapshot.editingCharacterId,
            name = snapshot.draftCharacterName,
            description = snapshot.draftCharacterDescription,
            firstMessage = snapshot.draftCharacterFirstMessage,
        )

        val selectedVariant = loadedSettings.selectedVariant()
        installer.refreshStatus(selectedVariant, loadedSettings.customModelPath)

        val installedPath = store.getInstalledModelPath(loadedSettings)
        if (installedPath == null) {
            _screen.value = AppScreen.MODEL_SETUP
        } else {
            val restoredCharId = snapshot.activeCharacterId
                ?.takeIf { cid -> _characters.value.any { it.id == cid } }
            val hasCharDraft = snapshot.draftCharacterName.isNotBlank() ||
                snapshot.draftCharacterDescription.isNotBlank() ||
                snapshot.draftCharacterFirstMessage.isNotBlank()

            when {
                snapshot.lastScreen == AppScreen.CHAT && restoredCharId != null -> {
                    _activeCharacterId.value = restoredCharId
                    val charChats = _allChats.value.filter { it.characterId == restoredCharId }
                    val restoredChat = snapshot.activeChatId
                        ?.let { id -> charChats.firstOrNull { it.id == id } }
                        ?: charChats.maxByOrNull { it.updatedAtEpochMs }
                        ?: _characters.value.firstOrNull { it.id == restoredCharId }?.let { createFreshChat(it) }
                    _activeChatId.value = restoredChat?.id
                    backStack.clear()
                    backStack.add(AppScreen.HOME)
                    _screen.value = AppScreen.CHAT
                    preloadModelInBackground(installedPath, loadedSettings, initialDelayMs = 150L)
                }
                snapshot.lastScreen == AppScreen.CHARACTER_EDITOR && hasCharDraft -> {
                    _editingCharacterId.value = snapshot.editingCharacterId
                    backStack.clear()
                    backStack.add(AppScreen.HOME)
                    _screen.value = AppScreen.CHARACTER_EDITOR
                }
                else -> {
                    _screen.value = AppScreen.HOME
                    if (PlatformBridge.isDesktopPlatform()) {
                        preloadModelInBackground(installedPath, loadedSettings, initialDelayMs = 0L)
                    }
                }
            }
        }
    }

    private fun preloadModelInBackground(
        modelPath: String,
        appSettings: AppSettings,
        initialDelayMs: Long = 180L,
    ) {
        preloadJob?.cancel()
        preloadJob = scope.launch {
            if (initialDelayMs > 0L) delay(initialDelayMs)
            engine.ensureLoaded(
                EngineConfig(
                    modelPath = modelPath,
                    contextSize = appSettings.normalizedContextSize(),
                    threads = appSettings.cpuThreads,
                    enableGpuOffload = appSettings.enableGpuOffload,
                ),
            )
        }
    }

    fun activePersonaForChat(session: ChatSession? = null): UserPersona {
        val list = _personas.value
        val targetId = session?.personaId ?: _settings.value.activePersonaId
        return list.firstOrNull { it.id == targetId }
            ?: list.firstOrNull { it.id == _settings.value.activePersonaId }
            ?: list.firstOrNull()
            ?: UserPersona()
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun navigateTo(target: AppScreen, pushBack: Boolean = true) {
        if (_screen.value == target) return
        if (pushBack) {
            backStack.add(_screen.value)
        }
        _screen.value = target
        scheduleSessionSnapshotSave()
    }

    fun navigateBack() {
        val leaving = _screen.value
        if (leaving == AppScreen.CHAT) {
            stopGeneration()
        } else if (leaving == AppScreen.CHARACTER_EDITOR) {
            _charEditorDraft.value = CharacterEditorDraft()
        }
        val prev = backStack.removeLastOrNull()
        if (prev != null) {
            _screen.value = prev
        } else {
            val installed = store.getInstalledModelPath(_settings.value) != null
            _screen.value = if (installed) AppScreen.HOME else AppScreen.MODEL_SETUP
        }
        scheduleSessionSnapshotSave()
    }

    fun openHomeResetStack() {
        stopGeneration()
        backStack.clear()
        _screen.value = AppScreen.HOME
        scheduleSessionSnapshotSave()
    }

    fun openNewCharacterEditor() {
        _editingCharacterId.value = null
        if (_charEditorDraft.value.editingId != null) {
            _charEditorDraft.value = CharacterEditorDraft()
        }
        navigateTo(AppScreen.CHARACTER_EDITOR)
    }

    fun openEditCharacterEditor(characterId: String) {
        _editingCharacterId.value = characterId
        val target = _characters.value.firstOrNull { it.id == characterId }
        if (target != null && _charEditorDraft.value.editingId != characterId) {
            _charEditorDraft.value = CharacterEditorDraft(
                editingId = characterId,
                name = target.name,
                description = target.description,
                firstMessage = target.firstMessage,
            )
        }
        navigateTo(AppScreen.CHARACTER_EDITOR)
    }

    fun updateCharacterDraft(name: String, description: String, firstMessage: String) {
        _charEditorDraft.value = _charEditorDraft.value.copy(
            editingId = _editingCharacterId.value,
            name = name,
            description = description,
            firstMessage = firstMessage,
        )
        scheduleSessionSnapshotSave()
    }

    fun draftForChat(chatId: String?): String =
        if (chatId == null) "" else _chatDrafts.value[chatId].orEmpty()

    fun updateChatDraft(chatId: String, text: String) {
        val current = _chatDrafts.value
        _chatDrafts.value = if (text.isEmpty()) current - chatId else current + (chatId to text)
        scheduleSessionSnapshotSave()
    }

    fun saveSessionSnapshotNow() {
        draftSaveJob?.cancel()
        val charDraft = _charEditorDraft.value
        store.saveSessionSnapshot(
            AppSessionSnapshot(
                lastScreen = _screen.value,
                activeCharacterId = _activeCharacterId.value,
                activeChatId = _activeChatId.value,
                chatDrafts = _chatDrafts.value,
                editingCharacterId = _editingCharacterId.value,
                draftCharacterName = charDraft.name,
                draftCharacterDescription = charDraft.description,
                draftCharacterFirstMessage = charDraft.firstMessage,
            ),
        )
    }

    private fun scheduleSessionSnapshotSave() {
        draftSaveJob?.cancel()
        draftSaveJob = scope.launch {
            delay(500L)
            saveSessionSnapshotNow()
        }
    }

    fun openPersonasList() {
        navigateTo(AppScreen.PERSONAS)
    }

    fun openNewPersonaEditor() {
        _editingPersonaId.value = null
        navigateTo(AppScreen.PERSONA_EDITOR)
    }

    fun openEditPersonaEditor(personaId: String) {
        _editingPersonaId.value = personaId
        navigateTo(AppScreen.PERSONA_EDITOR)
    }

    fun openSettings() {
        navigateTo(AppScreen.SETTINGS)
    }

    fun openModelSetup() {
        installer.refreshStatus(_settings.value.selectedVariant(), _settings.value.customModelPath)
        navigateTo(AppScreen.MODEL_SETUP)
    }

    fun selectModelVariant(variant: ModelVariant) {
        val updated = _settings.value.copy(
            selectedModelVariantId = variant.id,
            customModelPath = null,
        )
        _settings.value = updated
        store.saveSettings(updated)
        installer.refreshStatus(variant, null)
        val installedPath = store.getModelPathIfInstalledForVariant(variant)
        if (installedPath != null && PlatformBridge.isDesktopPlatform()) {
            preloadModelInBackground(installedPath, updated, initialDelayMs = 0L)
        }
    }

    fun startModelDownload() {
        installer.startDownload(_settings.value.selectedVariant())
    }

    fun pauseModelDownload() {
        installer.pauseDownload()
    }

    fun cancelModelDownload() {
        installer.cancelDownload(_settings.value.selectedVariant())
    }

    fun importLocalModel(sourcePath: String) {
        installer.importLocalModel(
            sourceUriOrPath = sourcePath,
            onImported = { importedPath ->
                val updated = _settings.value.copy(customModelPath = importedPath)
                _settings.value = updated
                store.saveSettings(updated)
                if (PlatformBridge.isDesktopPlatform()) {
                    preloadModelInBackground(importedPath, updated, initialDelayMs = 0L)
                }
            },
            onError = { err ->
                _errorMessage.value = err
            },
        )
    }

    fun finishModelSetupAndEnterApp() {
        var currentSettings = _settings.value
        val selected = currentSettings.selectedVariant()
        if (currentSettings.customModelPath == null && store.getModelPathIfInstalledForVariant(selected) == null) {
            val matched = ModelVariant.entries.firstOrNull { store.getModelPathIfInstalledForVariant(it) != null }
            if (matched != null) {
                currentSettings = currentSettings.copy(selectedModelVariantId = matched.id)
                _settings.value = currentSettings
                store.saveSettings(currentSettings)
                installer.refreshStatus(matched, null)
            }
        }
        val installed = store.getInstalledModelPath(currentSettings)
        if (installed != null) {
            backStack.clear()
            _screen.value = AppScreen.HOME
            scheduleSessionSnapshotSave()
            val ready = engine.loadState.value as? ModelLoadState.Ready
            if (PlatformBridge.isDesktopPlatform() || (ready != null && ready.modelPath != installed)) {
                preloadModelInBackground(installed, currentSettings, initialDelayMs = 0L)
            }
        }
    }

    fun saveCharacter(
        existingId: String?,
        name: String,
        description: String,
        firstMessage: String,
        pickedPhotoSource: String?,
        removeExistingPhoto: Boolean,
    ) {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return

        val now = PlatformBridge.currentTimeMillis()
        val existing = existingId?.let { id -> _characters.value.firstOrNull { it.id == id } }
        val finalId = existing?.id ?: "char_${PlatformBridge.randomUuid().take(12)}"

        var finalAvatarPath = existing?.avatarPath
        if (removeExistingPhoto && finalAvatarPath != null) {
            invalidateAvatarCache(finalAvatarPath)
            store.deleteFileQuietly(finalAvatarPath)
            finalAvatarPath = null
        }
        if (!pickedPhotoSource.isNullOrBlank()) {
            val dest = store.allocateAvatarPath("char")
            if (PlatformBridge.importAvatarImage(pickedPhotoSource, dest)) {
                if (finalAvatarPath != null) {
                    invalidateAvatarCache(finalAvatarPath)
                    store.deleteFileQuietly(finalAvatarPath)
                }
                finalAvatarPath = dest
            }
        }

        val accentPalette = listOf(0xFF6C7BFFL, 0xFF10B981L, 0xFFF59E0BL, 0xFFEC4899L, 0xFF06B6D4L, 0xFF8B5CF6L)
        val accent = existing?.accentColorHex ?: accentPalette[kotlin.math.abs(trimmedName.hashCode()) % accentPalette.size]

        val saved = CharacterProfile(
            id = finalId,
            name = trimmedName,
            description = description.trim(),
            firstMessage = firstMessage.trim(),
            avatarPath = finalAvatarPath,
            accentColorHex = accent,
            createdAtEpochMs = existing?.createdAtEpochMs ?: now,
            updatedAtEpochMs = now,
        )
        store.saveCharacter(saved)
        _characters.value = store.listCharacters()
        _charEditorDraft.value = CharacterEditorDraft()
        navigateBack()
    }

    fun deleteCharacter(characterId: String) {
        if (_activeCharacterId.value == characterId) {
            stopGeneration()
            _activeCharacterId.value = null
            _activeChatId.value = null
        }
        store.deleteCharacter(characterId)
        _characters.value = store.listCharacters()
        _allChats.value = store.listAllChats()
        openHomeResetStack()
    }

    fun savePersona(
        existingId: String?,
        name: String,
        description: String,
        pickedPhotoSource: String?,
        removeExistingPhoto: Boolean,
        activateAfterSave: Boolean = true,
    ) {
        val trimmedName = name.trim().ifBlank { "You" }
        val now = PlatformBridge.currentTimeMillis()
        val existing = existingId?.let { id -> _personas.value.firstOrNull { it.id == id } }
        val finalId = existing?.id ?: "persona_${PlatformBridge.randomUuid().take(12)}"

        var finalAvatarPath = existing?.avatarPath
        if (removeExistingPhoto && finalAvatarPath != null) {
            invalidateAvatarCache(finalAvatarPath)
            store.deleteFileQuietly(finalAvatarPath)
            finalAvatarPath = null
        }
        if (!pickedPhotoSource.isNullOrBlank()) {
            val dest = store.allocateAvatarPath("persona")
            if (PlatformBridge.importAvatarImage(pickedPhotoSource, dest)) {
                if (finalAvatarPath != null) {
                    invalidateAvatarCache(finalAvatarPath)
                    store.deleteFileQuietly(finalAvatarPath)
                }
                finalAvatarPath = dest
            }
        }

        val accentPalette = listOf(0xFF4F46E5L, 0xFF0EA5E9L, 0xFF10B981L, 0xFFF59E0BL, 0xFFEC4899L)
        val accent = existing?.accentColorHex ?: accentPalette[kotlin.math.abs(trimmedName.hashCode()) % accentPalette.size]

        val saved = UserPersona(
            id = finalId,
            name = trimmedName,
            description = description.trim(),
            avatarPath = finalAvatarPath,
            accentColorHex = accent,
            updatedAtEpochMs = now,
        )
        store.savePersona(saved)
        _personas.value = store.listPersonas()
        if (activateAfterSave || existing == null) {
            setActivePersona(finalId)
        }
        navigateBack()
    }

    fun setActivePersona(personaId: String) {
        if (_personas.value.none { it.id == personaId }) return
        val updatedSettings = _settings.value.copy(activePersonaId = personaId)
        _settings.value = updatedSettings
        store.saveSettings(updatedSettings)

        // Also bind the currently open chat session if any
        val activeChatId = _activeChatId.value
        if (activeChatId != null) {
            val session = _allChats.value.firstOrNull { it.id == activeChatId }
            if (session != null && session.personaId != personaId) {
                val updatedChat = session.copy(personaId = personaId)
                store.saveChat(updatedChat)
                upsertChatInMemory(updatedChat)
            }
        }
    }

    fun deletePersona(personaId: String) {
        if (_personas.value.size <= 1) return
        store.deletePersona(personaId)
        val refreshed = store.listPersonas()
        _personas.value = refreshed
        if (_settings.value.activePersonaId == personaId && refreshed.isNotEmpty()) {
            val fallbackId = refreshed.first().id
            val updated = _settings.value.copy(activePersonaId = fallbackId)
            _settings.value = updated
            store.saveSettings(updated)
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings, reloadEngine: Boolean = false) {
        val updated = transform(_settings.value)
        _settings.value = updated
        store.saveSettings(updated)
        if (reloadEngine) {
            val path = store.getInstalledModelPath(updated)
            if (path != null && (PlatformBridge.isDesktopPlatform() || engine.loadState.value is ModelLoadState.Ready)) {
                preloadModelInBackground(path, updated, initialDelayMs = 0L)
            }
        }
    }

    fun openCharacterChat(characterId: String) {
        val character = _characters.value.firstOrNull { it.id == characterId } ?: return
        _activeCharacterId.value = characterId
        val existingChats = _allChats.value.filter { it.characterId == characterId }
        val targetChat = existingChats.maxByOrNull { it.updatedAtEpochMs } ?: createFreshChat(character)
        _activeChatId.value = targetChat.id
        navigateTo(AppScreen.CHAT)

        val currentSettings = _settings.value
        val modelPath = store.getInstalledModelPath(currentSettings)
        if (modelPath != null && engine.loadState.value !is ModelLoadState.Ready) {
            preloadModelInBackground(modelPath, currentSettings, initialDelayMs = 180L)
        }
    }

    fun startNewChatWithActiveCharacter() {
        val charId = _activeCharacterId.value ?: return
        val character = _characters.value.firstOrNull { it.id == charId } ?: return
        stopGeneration()
        val created = createFreshChat(character)
        _activeChatId.value = created.id
        scheduleSessionSnapshotSave()
    }

    fun switchToChat(chatId: String) {
        stopGeneration()
        _activeChatId.value = chatId
        scheduleSessionSnapshotSave()
    }

    fun deleteChatSession(chatId: String) {
        if (_activeChatId.value == chatId) {
            stopGeneration()
        }
        _chatDrafts.value = _chatDrafts.value - chatId
        store.deleteChat(chatId)
        val refreshed = store.listAllChats()
        _allChats.value = refreshed

        if (_activeChatId.value == chatId) {
            val charId = _activeCharacterId.value
            val character = charId?.let { id -> _characters.value.firstOrNull { it.id == id } }
            val next = refreshed.filter { it.characterId == charId }.maxByOrNull { it.updatedAtEpochMs }
                ?: character?.let { createFreshChat(it) }
            _activeChatId.value = next?.id
        }
        scheduleSessionSnapshotSave()
    }

    private fun createFreshChat(character: CharacterProfile): ChatSession {
        val now = PlatformBridge.currentTimeMillis()
        val initialMessages = if (character.firstMessage.isNotBlank()) {
            listOf(
                ChatMessage(
                    id = "msg_${PlatformBridge.randomUuid().take(12)}",
                    role = MessageRole.ASSISTANT,
                    content = character.firstMessage.trim(),
                    createdAtEpochMs = now,
                ),
            )
        } else {
            emptyList()
        }
        val session = ChatSession(
            id = "chat_${PlatformBridge.randomUuid().take(12)}",
            characterId = character.id,
            personaId = _settings.value.activePersonaId,
            title = "New Chat",
            messages = initialMessages,
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
        )
        store.saveChat(session)
        _allChats.value = store.listAllChats()
        return session
    }

    fun editMessage(chatId: String, messageId: String, newContent: String) {
        val trimmed = newContent.trim()
        if (trimmed.isEmpty()) return
        val updatedList = _allChats.value.map { session ->
            if (session.id != chatId) {
                session
            } else {
                val updatedSession = session.copy(
                    messages = session.messages.map { msg ->
                        if (msg.id == messageId) msg.copy(content = trimmed) else msg
                    },
                    updatedAtEpochMs = PlatformBridge.currentTimeMillis(),
                )
                store.saveChat(updatedSession)
                updatedSession
            }
        }
        _allChats.value = updatedList
    }

    fun deleteMessage(chatId: String, messageId: String) {
        if (_streamingMessageId.value == messageId) {
            stopGeneration()
        }
        val updatedList = _allChats.value.map { session ->
            if (session.id != chatId) {
                session
            } else {
                val updatedSession = session.copy(
                    messages = session.messages.filterNot { it.id == messageId },
                    updatedAtEpochMs = PlatformBridge.currentTimeMillis(),
                )
                store.saveChat(updatedSession)
                updatedSession
            }
        }
        _allChats.value = updatedList
    }

    fun sendMessage(rawText: String) {
        submitOrContinueMessage(rawText)
    }

    fun submitOrContinueMessage(rawText: String) {
        if (_streamingMessageId.value != null) return
        val text = rawText.trim()

        val chatId = _activeChatId.value ?: return
        val charId = _activeCharacterId.value ?: return
        val character = _characters.value.firstOrNull { it.id == charId } ?: return
        val currentSession = _allChats.value.firstOrNull { it.id == chatId } ?: return

        updateChatDraft(chatId, "")
        val now = PlatformBridge.currentTimeMillis()
        val assistantMsgId = "msg_${PlatformBridge.randomUuid().take(12)}"
        val assistantPlaceholder = ChatMessage(
            id = assistantMsgId,
            role = MessageRole.ASSISTANT,
            content = "",
            createdAtEpochMs = now + 1L,
        )

        if (text.isNotEmpty()) {
            val userMsg = ChatMessage(
                id = "msg_${PlatformBridge.randomUuid().take(12)}",
                role = MessageRole.USER,
                content = text,
                createdAtEpochMs = now,
            )
            val shouldAutoTitle = currentSession.messages.none { it.role == MessageRole.USER }
            val newTitle = if (shouldAutoTitle) {
                text.replace('\n', ' ').take(40).trim().ifEmpty { currentSession.title }
            } else {
                currentSession.title
            }
            val updatedWithUser = currentSession.copy(
                title = newTitle,
                messages = currentSession.messages + userMsg,
                updatedAtEpochMs = now,
            )
            store.saveChat(updatedWithUser)

            val historyForModel = updatedWithUser.messages
            val updatedWithPlaceholder = updatedWithUser.copy(
                messages = updatedWithUser.messages + assistantPlaceholder,
            )
            upsertChatInMemory(updatedWithPlaceholder)
            runInferenceIntoMessage(
                character = character,
                persona = activePersonaForChat(updatedWithUser),
                chatId = chatId,
                targetMessageId = assistantMsgId,
                history = historyForModel,
                continueWithoutUserSpeech = false,
            )
        } else {
            val lastMessage = currentSession.messages.lastOrNull()
            val silentContinue = lastMessage == null || lastMessage.role == MessageRole.ASSISTANT
            val updatedWithPlaceholder = currentSession.copy(
                messages = currentSession.messages + assistantPlaceholder,
                updatedAtEpochMs = now,
            )
            upsertChatInMemory(updatedWithPlaceholder)
            runInferenceIntoMessage(
                character = character,
                persona = activePersonaForChat(currentSession),
                chatId = chatId,
                targetMessageId = assistantMsgId,
                history = currentSession.messages,
                continueWithoutUserSpeech = silentContinue,
            )
        }
    }

    fun regenerateLastAssistantMessage() {
        if (_streamingMessageId.value != null) return
        val chatId = _activeChatId.value ?: return
        val charId = _activeCharacterId.value ?: return
        val character = _characters.value.firstOrNull { it.id == charId } ?: return
        val currentSession = _allChats.value.firstOrNull { it.id == chatId } ?: return
        val lastMsg = currentSession.messages.lastOrNull() ?: return
        if (lastMsg.role != MessageRole.ASSISTANT) return

        val historyBeforeLast = currentSession.messages.dropLast(1)
        val silentContinue = historyBeforeLast.lastOrNull()?.role != MessageRole.USER
        val freshId = "msg_${PlatformBridge.randomUuid().take(12)}"
        val placeholder = ChatMessage(
            id = freshId,
            role = MessageRole.ASSISTANT,
            content = "",
            createdAtEpochMs = PlatformBridge.currentTimeMillis(),
        )
        val updatedSession = currentSession.copy(
            messages = historyBeforeLast + placeholder,
            updatedAtEpochMs = PlatformBridge.currentTimeMillis(),
        )
        upsertChatInMemory(updatedSession)
        runInferenceIntoMessage(
            character = character,
            persona = activePersonaForChat(currentSession),
            chatId = chatId,
            targetMessageId = freshId,
            history = historyBeforeLast,
            continueWithoutUserSpeech = silentContinue,
        )
    }

    private fun runInferenceIntoMessage(
        character: CharacterProfile,
        persona: UserPersona,
        chatId: String,
        targetMessageId: String,
        history: List<ChatMessage>,
        continueWithoutUserSpeech: Boolean = false,
    ) {
        val currentSettings = _settings.value
        val modelPath = store.getInstalledModelPath(currentSettings)
        if (modelPath == null) {
            _errorMessage.value = "Model is not installed yet."
            openModelSetup()
            return
        }

        _errorMessage.value = null
        _streamingMessageId.value = targetMessageId

        preloadJob?.cancel()
        generationJob?.cancel()
        generationJob = scope.launch {
            val buffer = StringBuilder()
            var lastUiEmitMs = 0L
            try {
                val loadResult = engine.ensureLoaded(
                    EngineConfig(
                        modelPath = modelPath,
                        contextSize = currentSettings.normalizedContextSize(),
                        threads = currentSettings.cpuThreads,
                        enableGpuOffload = currentSettings.enableGpuOffload,
                    ),
                )
                if (loadResult.isFailure) {
                    throw loadResult.exceptionOrNull() ?: IllegalStateException("Failed to load model")
                }

                val promptMessages = PromptComposer.fitMessagesToContext(
                    character = character,
                    persona = persona,
                    history = history,
                    contextTokens = currentSettings.normalizedContextSize(),
                    maxReplyTokens = currentSettings.maxReplyTokens,
                    continueWithoutUserSpeech = continueWithoutUserSpeech,
                )

                val genConfig = GenerationConfig(
                    temperature = currentSettings.temperature,
                    topP = currentSettings.topP,
                    topK = currentSettings.topK,
                    repeatPenalty = currentSettings.repeatPenalty,
                    maxReplyTokens = currentSettings.maxReplyTokens,
                )

                engine.streamReply(promptMessages, genConfig).collect { delta ->
                    buffer.append(delta)
                    val now = PlatformBridge.currentTimeMillis()
                    if (lastUiEmitMs == 0L || now - lastUiEmitMs >= 45L) {
                        lastUiEmitMs = now
                        updateStreamingMessageText(chatId, targetMessageId, buffer.toString())
                    }
                }
            } catch (_: CancellationException) {
                // Stopped by user; partial response is saved in finally.
            } catch (t: Throwable) {
                _errorMessage.value = t.message ?: "Generation error"
            } finally {
                val finalText = buffer.toString().trim()
                finalizeStreamingMessage(chatId, targetMessageId, finalText)
                _streamingMessageId.value = null
                saveSessionSnapshotNow()
            }
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
    }

    private fun updateStreamingMessageText(chatId: String, messageId: String, newContent: String) {
        _allChats.value = _allChats.value.map { session ->
            if (session.id != chatId) {
                session
            } else {
                session.copy(
                    messages = session.messages.map { msg ->
                        if (msg.id == messageId) msg.copy(content = newContent) else msg
                    },
                )
            }
        }
    }

    private fun finalizeStreamingMessage(chatId: String, messageId: String, finalContent: String) {
        val updated = _allChats.value.map { session ->
            if (session.id != chatId) {
                session
            } else {
                val newMessages = if (finalContent.isBlank()) {
                    session.messages.filterNot { it.id == messageId }
                } else {
                    session.messages.map { msg ->
                        if (msg.id == messageId) msg.copy(content = finalContent) else msg
                    }
                }
                val savedSession = session.copy(
                    messages = newMessages,
                    updatedAtEpochMs = PlatformBridge.currentTimeMillis(),
                )
                store.saveChat(savedSession)
                savedSession
            }
        }.sortedByDescending { it.updatedAtEpochMs }
        _allChats.value = updated
    }

    private fun upsertChatInMemory(session: ChatSession) {
        val others = _allChats.value.filterNot { it.id == session.id }
        _allChats.value = listOf(session) + others
    }
}
