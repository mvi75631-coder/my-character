package com.mycharacter.app

import com.mycharacter.app.llm.EngineConfig
import com.mycharacter.app.llm.GenerationConfig
import com.mycharacter.app.llm.LlmEngine
import com.mycharacter.app.llm.ModelInstaller
import com.mycharacter.app.llm.PromptMessage
import com.mycharacter.app.model.AppScreen
import com.mycharacter.app.model.AppSettings
import com.mycharacter.app.model.CharacterProfile
import com.mycharacter.app.model.DownloadState
import com.mycharacter.app.model.MessageRole
import com.mycharacter.app.model.ModelLoadState
import com.mycharacter.app.model.ModelVariant
import com.mycharacter.app.model.UserPersona
import com.mycharacter.app.storage.FileBasedLocalStore
import com.mycharacter.app.ui.AppController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import net.ladenthin.llama.loader.LlamaLoader
import java.io.File
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalStoreAndControllerTest {

    private lateinit var tempDir: File

    @OptIn(ExperimentalCoroutinesApi::class)
    @BeforeTest
    fun setup() {
        tempDir = createTempDirectory("mychar_test_").toFile()
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
    }

    @Test
    fun localStorePersistsCharactersPersonaSettingsAndMultipleChats() {
        val store1 = FileBasedLocalStore(tempDir.absolutePath)
        store1.saveSettings(AppSettings(contextSizeTokens = 32768, temperature = 0.6f))
        store1.savePersona(
            UserPersona(
                id = UserPersona.DEFAULT_ID,
                name = "سارا",
                description = "طراح محصول",
            ),
        )
        store1.savePersona(
            UserPersona(
                id = "persona_work",
                name = "Aria User",
                description = "Software Engineer",
            ),
        )

        val charA = CharacterProfile(
            id = "char_a",
            name = "Nora",
            description = "Historian",
            firstMessage = "Welcome!",
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 100L,
        )
        store1.saveCharacter(charA)

        val chat1 = com.mycharacter.app.model.ChatSession(
            id = "chat_1",
            characterId = "char_a",
            title = "Topic One",
            messages = listOf(com.mycharacter.app.model.ChatMessage("m1", MessageRole.USER, "Hi", 10L)),
            createdAtEpochMs = 10L,
            updatedAtEpochMs = 10L,
        )
        val chat2 = com.mycharacter.app.model.ChatSession(
            id = "chat_2",
            characterId = "char_a",
            title = "Topic Two",
            messages = listOf(com.mycharacter.app.model.ChatMessage("m2", MessageRole.USER, "Hello", 20L)),
            createdAtEpochMs = 20L,
            updatedAtEpochMs = 20L,
        )
        store1.saveChat(chat1)
        store1.saveChat(chat2)

        // Simulate app restart with fresh FileBasedLocalStore
        val store2 = FileBasedLocalStore(tempDir.absolutePath)
        val loadedSettings = store2.loadSettings()
        assertEquals(32768, loadedSettings.normalizedContextSize())
        assertEquals(200, loadedSettings.maxReplyTokens)
        val personas = store2.listPersonas()
        assertEquals(2, personas.size)
        assertTrue(personas.any { it.name == "سارا" })
        assertTrue(personas.any { it.id == "persona_work" && it.name == "Aria User" })
        store2.deletePersona("persona_work")
        assertEquals(1, store2.listPersonas().size)
        assertEquals("Nora", store2.listCharacters().single().name)
        val chats = store2.listChats("char_a")
        assertEquals(2, chats.size)
        assertEquals("chat_2", chats.first().id)

        // Deleting character deletes its chats
        store2.deleteCharacter("char_a")
        assertTrue(store2.listCharacters().isEmpty())
        assertTrue(store2.listChats("char_a").isEmpty())
    }

    @Test
    fun legacyPersonaJsonMigratesIntoPersonasDirectory() {
        File(tempDir, "persona.json").writeText(
            """{"name":"Legacy Sara","description":"Bio","updatedAtEpochMs":50}""",
        )
        val store = FileBasedLocalStore(tempDir.absolutePath)
        val personas = store.listPersonas()
        assertEquals(1, personas.size)
        assertEquals(UserPersona.DEFAULT_ID, personas.first().id)
        assertEquals("Legacy Sara", personas.first().name)
        assertEquals("Bio", personas.first().description)
    }

    @Test
    fun ggufValidatorChecksMagicAndSize() {
        val store = FileBasedLocalStore(tempDir.absolutePath)
        val badFile = File(tempDir, "bad.gguf").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        assertFalse(store.isValidGgufFile(badFile.absolutePath, minSizeBytes = 4L))

        val goodHeader = File(tempDir, "good.gguf")
        RandomAccessFile(goodHeader, "rw").use { raf ->
            raf.write(byteArrayOf(0x47, 0x47, 0x55, 0x46)) // "GGUF"
            raf.setLength(1024L)
        }
        assertTrue(store.isValidGgufFile(goodHeader.absolutePath, minSizeBytes = 1024L))
        assertFalse(store.isValidGgufFile(goodHeader.absolutePath, minSizeBytes = 2048L))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun controllerHandlesFirstRunSetupAndChatRegeneration() = runTest {
        val store = FileBasedLocalStore(tempDir.absolutePath)
        val fakeInstaller = FakeModelInstaller()
        val fakeEngine = FakeLlmEngine()

        val controller1 = AppController(store, fakeInstaller, fakeEngine)
        advanceUntilIdle()
        assertEquals(AppScreen.MODEL_SETUP, controller1.screen.value)

        // Now place a valid dummy custom model file to simulate completed install
        val modelFile = File(store.modelsDir, "test_model.gguf")
        RandomAccessFile(modelFile, "rw").use { raf ->
            raf.write(byteArrayOf(0x47, 0x47, 0x55, 0x46))
            raf.setLength(60_000_000L)
        }
        store.saveSettings(AppSettings(customModelPath = modelFile.absolutePath))

        val controller2 = AppController(store, fakeInstaller, fakeEngine)
        advanceUntilIdle()
        assertEquals(AppScreen.HOME, controller2.screen.value)
        assertTrue(controller2.characters.value.isNotEmpty())

        val firstChar = controller2.characters.value.first()
        controller2.openCharacterChat(firstChar.id)
        advanceUntilIdle()
        assertEquals(AppScreen.CHAT, controller2.screen.value)

        val chatId1 = controller2.activeChatId.value
        assertNotNull(chatId1)
        val initialCount = controller2.allChats.value.first { it.id == chatId1 }.messages.size
        assertEquals(1, initialCount) // character.firstMessage

        // Send message and verify streamed response persists
        fakeEngine.nextReplies.addLast(listOf("Hello ", "Dara!"))
        controller2.sendMessage("Hi Aria")
        advanceUntilIdle()

        val afterSend = controller2.allChats.value.first { it.id == chatId1 }
        assertEquals(3, afterSend.messages.size)
        assertEquals("Hi Aria", afterSend.messages[1].content)
        assertEquals("Hello Dara!", afterSend.messages[2].content)
        assertTrue(fakeEngine.lastPromptMessages.any { it.role == "system" })

        // Regenerate last assistant message
        fakeEngine.nextReplies.addLast(listOf("Greetings ", "again!"))
        controller2.regenerateLastAssistantMessage()
        advanceUntilIdle()

        val afterRegen = controller2.allChats.value.first { it.id == chatId1 }
        assertEquals(3, afterRegen.messages.size)
        assertEquals("Greetings again!", afterRegen.messages[2].content)

        // Edit and delete messages in the active chat
        val targetMsgId = afterRegen.messages[1].id
        controller2.editMessage(chatId1, targetMsgId, "Edited Aria greeting")
        val afterEdit = controller2.allChats.value.first { it.id == chatId1 }
        assertEquals("Edited Aria greeting", afterEdit.messages[1].content)
        controller2.deleteMessage(chatId1, targetMsgId)
        val afterDelete = controller2.allChats.value.first { it.id == chatId1 }
        assertEquals(2, afterDelete.messages.size)
        assertTrue(afterDelete.messages.none { it.id == targetMsgId })

        // Multiple personas can be created, switched, and persisted on chat
        controller2.savePersona(
            existingId = null,
            name = "Alt Persona",
            description = "Adventurer",
            pickedPhotoSource = null,
            removeExistingPhoto = false,
            activateAfterSave = true,
        )
        assertEquals(2, controller2.personas.value.size)
        assertEquals("Alt Persona", controller2.activePersonaForChat().name)

        // Continue with empty input when last message is ASSISTANT -> keeps user silent (ongoing state)
        fakeEngine.nextReplies.addLast(listOf("*Aria waits quietly.*", ""))
        controller2.submitOrContinueMessage("")
        advanceUntilIdle()
        val afterSilentContinue = controller2.allChats.value.first { it.id == chatId1 }
        assertEquals(3, afterSilentContinue.messages.size)
        assertEquals(MessageRole.ASSISTANT, afterSilentContinue.messages.last().role)
        assertTrue(fakeEngine.lastPromptMessages.last().content.contains("silent") || fakeEngine.lastPromptMessages.last().content.contains("unconscious"))

        // Delete assistant message so last message becomes USER, then hit Send with empty input to generate reply to user's last message
        controller2.sendMessage("Stay awake!")
        advanceUntilIdle()
        val afterSecondUser = controller2.allChats.value.first { it.id == chatId1 }
        controller2.deleteMessage(chatId1, afterSecondUser.messages.last().id)
        assertEquals(MessageRole.USER, controller2.allChats.value.first { it.id == chatId1 }.messages.last().role)
        fakeEngine.nextReplies.addLast(listOf("*Aria nods briskly.*"))
        controller2.submitOrContinueMessage("")
        advanceUntilIdle()
        val afterResumeReply = controller2.allChats.value.first { it.id == chatId1 }
        assertEquals(MessageRole.ASSISTANT, afterResumeReply.messages.last().role)
        assertEquals("Stay awake!", fakeEngine.lastPromptMessages.last().content)

        // Draft text and open chat screen persist cleanly across controller restart / window exit
        controller2.openCharacterChat(firstChar.id)
        advanceUntilIdle()
        controller2.updateChatDraft(chatId1, "Half typed message...")
        controller2.saveSessionSnapshotNow()
        val controllerRestored = AppController(store, fakeInstaller, fakeEngine)
        advanceUntilIdle()
        assertEquals(AppScreen.CHAT, controllerRestored.screen.value)
        assertEquals(chatId1, controllerRestored.activeChatId.value)
        assertEquals("Half typed message...", controllerRestored.draftForChat(chatId1))

        // Start a second separate chat with the same character
        controller2.startNewChatWithActiveCharacter()
        advanceUntilIdle()
        val chatId2 = controller2.activeChatId.value
        assertNotNull(chatId2)
        assertNotEquals(chatId1, chatId2)
        assertEquals(2, store.listChats(firstChar.id).size)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun legacySettingsMigrateToFastReplyBudgetWhileKeepingModel() = runTest {
        val store = FileBasedLocalStore(tempDir.absolutePath)
        val modelFile = File(store.modelsDir, "imported_qwen35.gguf")
        RandomAccessFile(modelFile, "rw").use { raf ->
            raf.write(byteArrayOf(0x47, 0x47, 0x55, 0x46))
            raf.setLength(600_000_000L)
        }
        // Write a v1.0.0 settings.json without configVersion and with maxReplyTokens=768
        File(tempDir, "settings.json").writeText(
            """{"selectedModelVariantId":"qwen3.5-4b-q4_k_m","contextSizeTokens":16384,"maxReplyTokens":768}""",
        )

        val controller = AppController(store, FakeModelInstaller(), FakeLlmEngine())
        advanceUntilIdle()
        assertEquals(200, controller.settings.value.maxReplyTokens)
        assertEquals(AppSettings.CURRENT_CONFIG_VERSION, controller.settings.value.configVersion)
        assertEquals(modelFile.absolutePath, store.getInstalledModelPath(controller.settings.value))
    }

    @Test
    fun lighterModelVariantsHaveExactDistinctMetadataAndDetection() {
        val store = FileBasedLocalStore(tempDir.absolutePath)
        assertTrue(ModelVariant.entries.any { it.id == "qwen3.5-0.8b-q4_k_m" && it.exactSizeBytes == 532_517_120L })
        assertTrue(ModelVariant.entries.any { it.id == "qwen3.5-2b-q4_k_m" && it.exactSizeBytes == 1_280_835_840L })
        assertTrue(ModelVariant.entries.any { it.id == "qwen3.5-4b-iq4_xs" && it.exactSizeBytes == 2_477_053_088L })
        assertTrue(ModelVariant.entries.any { it.id == "qwen3.5-4b-q4_k_m" && it.exactSizeBytes == 2_740_937_888L })

        val smallFile = File(store.getModelTargetPath(ModelVariant.Q08_Q4_K_M))
        RandomAccessFile(smallFile, "rw").use { raf ->
            raf.write(byteArrayOf(0x47, 0x47, 0x55, 0x46))
            raf.setLength(ModelVariant.Q08_Q4_K_M.exactSizeBytes)
        }
        assertNotNull(store.getModelPathIfInstalledForVariant(ModelVariant.Q08_Q4_K_M))
        assertNull(store.getModelPathIfInstalledForVariant(ModelVariant.Q2_Q4_K_M))
        assertNull(store.getModelPathIfInstalledForVariant(ModelVariant.Q4_K_M))
    }

    @Test
    fun nativeLlamaCppLibraryInitializesOnJvm() {
        LlamaLoader.initialize()
        val info = LlamaLoader.getBuildInfo()
        assertNotNull(info)
    }

    private class FakeModelInstaller : ModelInstaller {
        private val _state = MutableStateFlow<DownloadState>(DownloadState.NotInstalled)
        override val downloadState: StateFlow<DownloadState> = _state.asStateFlow()
        override fun refreshStatus(variant: ModelVariant, customModelPath: String?) {}
        override fun startDownload(variant: ModelVariant) {}
        override fun pauseDownload() {}
        override fun cancelDownload(variant: ModelVariant) {}
        override fun importLocalModel(sourceUriOrPath: String, onImported: (String) -> Unit, onError: (String) -> Unit) {}
    }

    private class FakeLlmEngine : LlmEngine {
        private val _loadState = MutableStateFlow<ModelLoadState>(ModelLoadState.Unloaded)
        override val loadState: StateFlow<ModelLoadState> = _loadState.asStateFlow()
        val nextReplies = ArrayDeque<List<String>>()
        var lastPromptMessages: List<PromptMessage> = emptyList()

        override suspend fun ensureLoaded(config: EngineConfig): Result<Unit> {
            _loadState.value = ModelLoadState.Ready(config.modelPath, config.contextSize)
            return Result.success(Unit)
        }

        override fun streamReply(messages: List<PromptMessage>, generation: GenerationConfig): Flow<String> {
            lastPromptMessages = messages
            val tokens = if (nextReplies.isNotEmpty()) nextReplies.removeFirst() else listOf("Default reply")
            return flow {
                for (t in tokens) emit(t)
            }
        }

        override suspend fun unload() {
            _loadState.value = ModelLoadState.Unloaded
        }
    }
}
