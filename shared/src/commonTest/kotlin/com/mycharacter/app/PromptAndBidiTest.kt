package com.mycharacter.app

import androidx.compose.ui.text.style.TextDirection
import com.mycharacter.app.llm.PromptComposer
import com.mycharacter.app.llm.ThinkTagStreamFilter
import com.mycharacter.app.model.CharacterProfile
import com.mycharacter.app.model.ChatMessage
import com.mycharacter.app.model.MessageRole
import com.mycharacter.app.model.UserPersona
import com.mycharacter.app.ui.strings.detectTextDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PromptAndBidiTest {

    private val sampleCharacter = CharacterProfile(
        id = "char-1",
        name = "Aria",
        description = "Warm, clever orbital astronomer who speaks poetically.",
        firstMessage = "The stars look bright tonight.",
    )

    private val samplePersona = UserPersona(
        name = "Dara",
        description = "Astrophysics student visiting the station.",
    )

    @Test
    fun systemPromptContainsCharacterAndPersona() {
        val prompt = PromptComposer.buildSystemPrompt(sampleCharacter, samplePersona)
        assertTrue(prompt.contains("Aria"))
        assertTrue(prompt.contains("orbital astronomer"))
        assertTrue(prompt.contains("Dara"))
        assertTrue(prompt.contains("Astrophysics student"))
    }

    @Test
    fun contextFittingAlwaysIncludesSystemPromptAndAtLeastOneUserTurn() {
        val assistantOnlyHistory = listOf(
            ChatMessage(id = "1", role = MessageRole.ASSISTANT, content = sampleCharacter.firstMessage),
        )
        val fitted = PromptComposer.fitMessagesToContext(
            character = sampleCharacter,
            persona = samplePersona,
            history = assistantOnlyHistory,
            contextTokens = 16384,
            maxReplyTokens = 768,
        )
        assertEquals("system", fitted.first().role)
        assertTrue(fitted.any { it.role == "user" }, "Must provide a user turn for Qwen3.5 template")
        assertEquals("assistant", fitted.last().role)
    }

    @Test
    fun contextFittingDropsOldestMessagesWhenExceedingBudget() {
        val longBlock = "word ".repeat(300)
        val history = (1..40).flatMap { idx ->
            listOf(
                ChatMessage("u$idx", MessageRole.USER, "User turn $idx $longBlock"),
                ChatMessage("a$idx", MessageRole.ASSISTANT, "Assistant turn $idx $longBlock"),
            )
        }
        val fitted = PromptComposer.fitMessagesToContext(
            character = sampleCharacter,
            persona = samplePersona,
            history = history,
            contextTokens = 4096,
            maxReplyTokens = 768,
        )
        assertEquals("system", fitted.first().role)
        assertTrue(fitted.size < history.size + 1)
        assertTrue(fitted.last().content.contains("Assistant turn 40"))
    }

    @Test
    fun chatMlRendererSuppressesThinkingByDefault() {
        val rendered = PromptComposer.renderQwen35ChatMl(
            listOf(
                com.mycharacter.app.llm.PromptMessage("system", "Sys"),
                com.mycharacter.app.llm.PromptMessage("user", "Hi"),
            ),
        )
        assertTrue(rendered.contains("<|im_start|>system\nSys<|im_end|>"))
        assertTrue(rendered.contains("<|im_start|>user\nHi<|im_end|>"))
        assertTrue(rendered.endsWith("<|im_start|>assistant\n<think>\n\n</think>\n\n"))
    }

    @Test
    fun thinkTagFilterStripsSplitReasoningChunks() {
        val filter = ThinkTagStreamFilter()
        val chunks = listOf("<thi", "nk>internal ", "thought</th", "ink>\n\nHello ", "there!")
        val output = buildString {
            for (c in chunks) append(filter.feed(c))
            append(filter.flush())
        }
        assertEquals("Hello there!", output)
        assertFalse(output.contains("internal"))
    }

    @Test
    fun bidiDetectionHandlesPersianAndEnglish() {
        assertEquals(TextDirection.Rtl, detectTextDirection("سلام حالت چطوره؟"))
        assertEquals(TextDirection.Ltr, detectTextDirection("Hello, how are you?"))
        assertEquals(TextDirection.Rtl, detectTextDirection("من با Qwen3.5 چت می‌کنم"))
        assertEquals(TextDirection.Ltr, detectTextDirection("Testing Qwen3.5 with فارسی word"))
    }

    @Test
    fun systemPromptEnforcesThirdPersonNarrationAndSilentContinuation() {
        val prompt = PromptComposer.buildSystemPrompt(sampleCharacter, samplePersona)
        assertTrue(prompt.contains("third-person"))
        assertTrue(prompt.contains("asterisks"))
        assertTrue(prompt.contains("unconscious"))
    }

    @Test
    fun silentContinuationAppendsSceneNoteOnlyWhenRequested() {
        val history = listOf(
            ChatMessage(id = "u1", role = MessageRole.USER, content = "Hi"),
            ChatMessage(id = "a1", role = MessageRole.ASSISTANT, content = "*Aria waves.*"),
        )
        val normal = PromptComposer.fitMessagesToContext(
            character = sampleCharacter,
            persona = samplePersona,
            history = history,
            contextTokens = 16384,
            maxReplyTokens = 200,
            continueWithoutUserSpeech = false,
        )
        assertEquals("assistant", normal.last().role)

        val continued = PromptComposer.fitMessagesToContext(
            character = sampleCharacter,
            persona = samplePersona,
            history = history,
            contextTokens = 16384,
            maxReplyTokens = 200,
            continueWithoutUserSpeech = true,
        )
        assertEquals("user", continued.last().role)
        assertTrue(continued.last().content.contains("silent") || continued.last().content.contains("unconscious"))
    }

    @Test
    fun cacheFriendlyChatMlPreservesAssistantThinkingPrefix() {
        val rendered = PromptComposer.renderQwen35ChatMlForCache(
            listOf(
                com.mycharacter.app.llm.PromptMessage("system", "Sys"),
                com.mycharacter.app.llm.PromptMessage("user", "Hi"),
                com.mycharacter.app.llm.PromptMessage("assistant", "*Aria smiles.*"),
                com.mycharacter.app.llm.PromptMessage("user", "Continue"),
            ),
        )
        assertTrue(rendered.contains("<|im_start|>assistant\n<think>\n\n</think>\n\n*Aria smiles.*<|im_end|>"))
        assertTrue(rendered.endsWith("<|im_start|>assistant\n<think>\n\n</think>\n\n"))
    }
}
