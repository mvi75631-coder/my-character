package com.mycharacter.app.llm

import com.mycharacter.app.model.ModelLoadState
import com.mycharacter.app.storage.PlatformBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.ladenthin.llama.LlamaModel
import net.ladenthin.llama.args.CacheType
import net.ladenthin.llama.args.FlashAttn
import net.ladenthin.llama.args.LogFormat
import net.ladenthin.llama.callback.LoadProgressCallback
import net.ladenthin.llama.kotlin.generateFlow
import net.ladenthin.llama.parameters.InferenceParameters
import net.ladenthin.llama.parameters.ModelParameters

class LlamaCppEngine : LlmEngine {

    private val modelMutex = Mutex()
    private val _loadState = MutableStateFlow<ModelLoadState>(ModelLoadState.Unloaded)
    override val loadState: StateFlow<ModelLoadState> = _loadState.asStateFlow()

    @Volatile
    private var activeModel: LlamaModel? = null

    @Volatile
    private var activeConfig: EngineConfig? = null

    @Volatile
    private var skipGpuOffload: Boolean = false

    override suspend fun ensureLoaded(config: EngineConfig): Result<Unit> =
        modelMutex.withLock {
            val current = activeModel
            if (current != null && activeConfig == config) {
                _loadState.value = ModelLoadState.Ready(config.modelPath, config.contextSize)
                return@withLock Result.success(Unit)
            }

            withContext(Dispatchers.IO) {
                runCatching {
                    activeModel?.close()
                    activeModel = null
                    activeConfig = null

                    _loadState.value = ModelLoadState.Loading(0f, "Initializing llama.cpp...")
                    LlamaModel.setLogger(LogFormat.TEXT) { _, _ -> }

                    val loaded = loadWithSafeFallback(config)
                    activeModel = loaded
                    activeConfig = config
                    _loadState.value = ModelLoadState.Ready(config.modelPath, config.contextSize)
                }.onFailure { err ->
                    activeModel = null
                    activeConfig = null
                    _loadState.value = ModelLoadState.Failed(err.message ?: "Failed to load Qwen3.5 model")
                }
            }
        }

    private fun loadWithSafeFallback(config: EngineConfig): LlamaModel {
        val threads = if (config.threads > 0) config.threads else PlatformBridge.recommendedCpuThreads()
        val batchThreads = if (PlatformBridge.isDesktopPlatform()) {
            maxOf(threads, minOf(6, Runtime.getRuntime().availableProcessors()))
        } else {
            threads
        }

        val progressCallback = LoadProgressCallback { progress ->
            val clamped = progress.coerceIn(0f, 1f)
            _loadState.value = ModelLoadState.Loading(clamped, "Loading model (${(clamped * 100).toInt()}%)")
            true
        }

        val useGpu = PlatformBridge.isDesktopPlatform() && config.enableGpuOffload && !skipGpuOffload
        if (useGpu) {
            val gpuAttempt = runCatching {
                val gpuParams = buildModelParams(
                    config = config,
                    threads = threads,
                    batchThreads = batchThreads,
                    autoFitGpu = true,
                    flashAttn = FlashAttn.ON,
                    quantizedKv = true,
                )
                LlamaModel(gpuParams, progressCallback)
            }
            if (gpuAttempt.isSuccess) {
                return gpuAttempt.getOrThrow()
            }
            // GPU VRAM/Vulkan buffer allocation failed; fall back cleanly to fast CPU
            skipGpuOffload = true
        }

        // Tier 2: Fast CPU mode — FlashAttn ON + Q8_0 KV cuts KV memory & bandwidth nearly in half on ARM & x64
        return runCatching {
            val cpuFastParams = buildModelParams(
                config = config,
                threads = threads,
                batchThreads = batchThreads,
                autoFitGpu = false,
                flashAttn = FlashAttn.ON,
                quantizedKv = true,
            )
            LlamaModel(cpuFastParams, progressCallback)
        }.getOrElse {
            // Tier 3: Safe baseline fallback
            val fallbackParams = buildModelParams(
                config = config,
                threads = threads,
                batchThreads = batchThreads,
                autoFitGpu = false,
                flashAttn = FlashAttn.AUTO,
                quantizedKv = false,
            )
            LlamaModel(fallbackParams, progressCallback)
        }
    }

    private fun buildModelParams(
        config: EngineConfig,
        threads: Int,
        batchThreads: Int,
        autoFitGpu: Boolean,
        flashAttn: FlashAttn,
        quantizedKv: Boolean,
    ): ModelParameters {
        return ModelParameters()
            .setModel(config.modelPath)
            .setOffline(true)
            .setCtxSize(config.contextSize)
            .setParallel(1)
            .setBatchSize(512)
            .setUbatchSize(if (autoFitGpu) 256 else 512)
            .setThreads(threads)
            .setThreadsBatch(batchThreads)
            .setPoll(50)
            .apply {
                if (autoFitGpu) {
                    setFit(true)
                } else {
                    setGpuLayers(0)
                    if (PlatformBridge.isDesktopPlatform()) {
                        setDevices("none")
                    }
                }
            }
            .setFlashAttn(flashAttn)
            .setCacheReuse(64)
            .setSlotPromptSimilarity(0.05f)
            .apply {
                if (quantizedKv) {
                    setCacheTypeK(CacheType.Q8_0)
                    setCacheTypeV(CacheType.Q8_0)
                }
            }
            .setKeep(-1)
            .skipWarmup()
            .disableLog()
    }

    override fun streamReply(
        messages: List<PromptMessage>,
        generation: GenerationConfig,
    ): Flow<String> = channelFlow {
        val model = activeModel ?: error("Model is not loaded yet.")
        val filter = ThinkTagStreamFilter()

        // Use stable raw Qwen3.5 ChatML so slot 0 KV cache reuses the entire prior conversation prefix across turns
        val rawPrompt = PromptComposer.renderQwen35ChatMlForCache(messages)
        val rawParams = InferenceParameters.of(rawPrompt)
            .withCachePrompt(true)
            .withSlotId(0)
            .withStopStrings("<|im_end|>", "<|endoftext|>", "<|im_start|>")
            .withTemperature(generation.temperature)
            .withTopP(generation.topP)
            .withTopK(generation.topK)
            .withMinP(0.05f)
            .withRepeatPenalty(generation.repeatPenalty)
            .withPresencePenalty(0.15f)
            .withNPredict(generation.maxReplyTokens)
            .withNKeep(-1)

        var emittedAny = false
        try {
            model.generateFlow(rawParams).collect { output ->
                val clean = filter.feed(output.text)
                if (clean.isNotEmpty()) {
                    emittedAny = true
                    send(clean)
                }
            }
            val tail = filter.flush()
            if (tail.isNotEmpty()) {
                emittedAny = true
                send(tail)
            }
        } catch (t: Throwable) {
            val msg = t.message.orEmpty()
            val isGpuFailure = msg.contains("vk::", ignoreCase = true) ||
                msg.contains("Vulkan", ignoreCase = true) ||
                msg.contains("DeviceLost", ignoreCase = true) ||
                msg.contains("DeviceMemory", ignoreCase = true)
            val cfg = activeConfig
            if (isGpuFailure && t !is kotlinx.coroutines.CancellationException) {
                skipGpuOffload = true
                val reloaded = modelMutex.withLock {
                    runCatching { activeModel?.close() }
                    activeModel = null
                    if (cfg != null) {
                        _loadState.value = ModelLoadState.Loading(0.2f, "Switching to CPU...")
                        val cpuModel = loadWithSafeFallback(cfg)
                        activeModel = cpuModel
                        _loadState.value = ModelLoadState.Ready(cfg.modelPath, cfg.contextSize)
                        cpuModel
                    } else {
                        _loadState.value = ModelLoadState.Unloaded
                        null
                    }
                }
                if (!emittedAny && reloaded != null) {
                    val retryFilter = ThinkTagStreamFilter()
                    reloaded.generateFlow(rawParams).collect { output ->
                        val clean = retryFilter.feed(output.text)
                        if (clean.isNotEmpty()) send(clean)
                    }
                    val tail = retryFilter.flush()
                    if (tail.isNotEmpty()) send(tail)
                    return@channelFlow
                }
            }
            throw t
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun unload() {
        modelMutex.withLock {
            withContext(Dispatchers.IO) {
                runCatching { activeModel?.close() }
                activeModel = null
                activeConfig = null
                _loadState.value = ModelLoadState.Unloaded
            }
        }
    }
}

actual fun createLlmEngine(): LlmEngine = LlamaCppEngine()
