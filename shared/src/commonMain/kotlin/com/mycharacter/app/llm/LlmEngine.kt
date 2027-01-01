package com.mycharacter.app.llm

import com.mycharacter.app.model.CharacterProfile
import com.mycharacter.app.model.ChatMessage
import com.mycharacter.app.model.MessageRole
import com.mycharacter.app.model.ModelLoadState
import com.mycharacter.app.model.UserPersona
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class EngineConfig(
    val modelPath: String,
    val contextSize: Int = 16384,
    val threads: Int = 4,
    val enableGpuOffload: Boolean = true,
)

data class GenerationConfig(
    val temperature: Float = 0.75f,
    val topP: Float = 0.9f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.08f,
    val maxReplyTokens: Int = 200,
)

data class PromptMessage(
    val role: String,
    val content: String,
)

object PromptComposer {

    fun buildSystemPrompt(
        character: CharacterProfile,
        persona: UserPersona,
    ): String = buildString {
        val charName = character.name.trim()
        val personaName = persona.name.trim().ifBlank { "User" }

        appendLine("You are roleplaying as $charName.")
        if (character.description.isNotBlank()) {
            appendLine("Character profile: ${character.description.trim()}")
        }
        if (persona.description.isNotBlank()) {
            appendLine("User persona ($personaName): ${persona.description.trim()}")
        } else {
            appendLine("User's name: $personaName.")
        }
        appendLine()
        appendLine("Style & Rules:")
        appendLine("- Write actions, expressions, emotions, and scene narration in third-person narrator voice inside single asterisks like *$charName tilts their head quietly.*")
        appendLine("- Put spoken dialogue outside asterisks in quotes, mixing narration and speech naturally.")
        appendLine("- Keep replies short and responsive (around 1 concise narration + 1-2 short spoken lines).")
        appendLine("- Reply in the same language the user uses (English or Persian/Farsi).")
        appendLine("- Never speak, act, or decide for $personaName. If $personaName stays silent, passive, waiting, or unconscious, keep that ongoing state unchanged and react to the moment naturally.")
        append("- Stay completely in character; never mention AI, system rules, or prompts.")
    }.trim()

    /**
     * Conservative bilingual token estimator (handles Persian/Arabic BPE density as well as English).
     */
    fun estimateTokens(text: String): Int {
        if (text.isEmpty()) return 0
        var weighted = 0.0
        for (ch in text) {
            weighted += if (ch.code <= 0x007F) 0.35 else 0.72
        }
        return kotlin.math.ceil(weighted).toInt().coerceAtLeast(1)
    }

    /**
     * Builds the ordered list of messages to feed to the model, keeping the system prompt pinned
     * and fitting as much recent history inside [contextTokens].
     */
    fun fitMessagesToContext(
        character: CharacterProfile,
        persona: UserPersona,
        history: List<ChatMessage>,
        contextTokens: Int,
        maxReplyTokens: Int,
        continueWithoutUserSpeech: Boolean = false,
    ): List<PromptMessage> {
        val systemText = buildSystemPrompt(character, persona)
        val systemMsg = PromptMessage("system", systemText)
        val budget = (contextTokens - maxReplyTokens - 256).coerceAtLeast(1024)
        var usedTokens = estimateTokens(systemText) + 12

        val personaName = persona.name.trim().ifBlank { "User" }
        val charName = character.name.trim()
        val silentTurnNote = "[Scene note: $personaName stays silent and says or does nothing right now. Keep $personaName's ongoing situation or state unchanged—whether silent, waiting, asleep, or unconscious—and continue the scene naturally as $charName in third-person *narration* and dialogue.]"

        val cleaned = history.filter { it.content.isNotBlank() }
        if (cleaned.isEmpty()) {
            val starterPrompt = if (continueWithoutUserSpeech) {
                silentTurnNote
            } else {
                "Begin the scene in character with *third-person narration* and opening dialogue."
            }
            return listOf(
                systemMsg,
                PromptMessage("user", starterPrompt),
            )
        }

        val selectedReversed = ArrayList<PromptMessage>(cleaned.size)
        for (i in cleaned.indices.reversed()) {
            val msg = cleaned[i]
            val role = when (msg.role) {
                MessageRole.USER -> "user"
                MessageRole.ASSISTANT -> "assistant"
            }
            val cost = estimateTokens(msg.content) + 8
            if (usedTokens + cost > budget && selectedReversed.isNotEmpty()) {
                break
            }
            usedTokens += cost
            selectedReversed.add(PromptMessage(role, msg.content))
        }

        val hasUserTurn = selectedReversed.any { it.role == "user" }
        return buildList(selectedReversed.size + 3) {
            add(systemMsg)
            if (!hasUserTurn && !(continueWithoutUserSpeech && selectedReversed.firstOrNull()?.role == "assistant")) {
                add(PromptMessage("user", "Begin the conversation in character with your opening message."))
            }
            for (i in selectedReversed.indices.reversed()) {
                add(selectedReversed[i])
            }
            if (continueWithoutUserSpeech && selectedReversed.firstOrNull()?.role == "assistant") {
                add(PromptMessage("user", silentTurnNote))
            }
        }
    }

    /**
     * Exact Qwen3.5 ChatML prompt template fallback with thinking suppressed.
     */
    fun renderQwen35ChatMl(messages: List<PromptMessage>): String = buildString {
        for (msg in messages) {
            append("<|im_start|>").append(msg.role).append('\n')
            append(msg.content.trim()).append("<|im_end|>\n")
        }
        append("<|im_start|>assistant\n<think>\n\n</think>\n\n")
    }

    /**
     * Prefix-stable Qwen3.5 ChatML prompt preserving identical `<think>\n\n</think>\n\n` prefix
     * inside previous assistant turns so llama.cpp slot KV cache reuses the full prior history.
     */
    fun renderQwen35ChatMlForCache(messages: List<PromptMessage>): String = buildString {
        for (msg in messages) {
            append("<|im_start|>").append(msg.role).append('\n')
            if (msg.role == "assistant") {
                append("<think>\n\n</think>\n\n")
            }
            append(msg.content.trim()).append("<|im_end|>\n")
        }
        append("<|im_start|>assistant\n<think>\n\n</think>\n\n")
    }
}

/**
 * Strips any `<think>...</think>` blocks across chunked streaming deltas so hidden reasoning
 * never leaks into the character chat bubble.
 */
class ThinkTagStreamFilter {
    private val pending = StringBuilder()
    private var insideThink = false
    private var atStart = true

    fun feed(chunk: String): String {
        if (chunk.isEmpty()) return ""
        pending.append(chunk)
        val out = StringBuilder()

        while (pending.isNotEmpty()) {
            val current = pending.toString()
            if (insideThink) {
                val closeIdx = current.indexOf("</think>")
                if (closeIdx >= 0) {
                    pending.delete(0, closeIdx + "</think>".length)
                    insideThink = false
                    while (pending.isNotEmpty() && (pending[0] == '\n' || pending[0] == '\r')) {
                        pending.deleteCharAt(0)
                    }
                    atStart = false
                } else {
                    val keep = minOf(pending.length, 7)
                    if (pending.length > keep) {
                        pending.delete(0, pending.length - keep)
                    }
                    break
                }
            } else {
                val openIdx = current.indexOf("<think>")
                if (openIdx >= 0) {
                    val before = current.substring(0, openIdx)
                    if (before.isNotEmpty()) {
                        out.append(before)
                        atStart = false
                    }
                    pending.delete(0, openIdx + "<think>".length)
                    insideThink = true
                } else {
                    val possiblePrefix = trailingTagPrefixLength(current, "<think>")
                    val safeLen = current.length - possiblePrefix
                    if (safeLen > 0) {
                        var safe = current.substring(0, safeLen)
                        if (atStart) {
                            safe = safe.trimStart('\r', '\n')
                            if (safe.isNotEmpty()) atStart = false
                        }
                        out.append(safe)
                        pending.delete(0, safeLen)
                    }
                    break
                }
            }
        }
        return out.toString()
    }

    fun flush(): String {
        if (insideThink) {
            pending.clear()
            return ""
        }
        val rem = pending.toString()
        pending.clear()
        return if (atStart) rem.trimStart('\r', '\n') else rem
    }

    private fun trailingTagPrefixLength(text: String, tag: String): Int {
        val maxCheck = minOf(text.length, tag.length - 1)
        for (len in maxCheck downTo 1) {
            if (text.endsWith(tag.substring(0, len))) {
                return len
            }
        }
        return 0
    }
}

interface LlmEngine {
    val loadState: StateFlow<ModelLoadState>
    suspend fun ensureLoaded(config: EngineConfig): Result<Unit>
    fun streamReply(
        messages: List<PromptMessage>,
        generation: GenerationConfig,
    ): Flow<String>
    suspend fun unload()
}

expect fun createLlmEngine(): LlmEngine
