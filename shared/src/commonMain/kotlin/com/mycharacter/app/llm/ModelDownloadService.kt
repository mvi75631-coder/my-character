package com.mycharacter.app.llm

import com.mycharacter.app.model.DownloadState
import com.mycharacter.app.model.ModelVariant
import kotlinx.coroutines.flow.StateFlow

interface ModelInstaller {
    val downloadState: StateFlow<DownloadState>
    fun refreshStatus(variant: ModelVariant, customModelPath: String? = null)
    fun startDownload(variant: ModelVariant)
    fun pauseDownload()
    fun cancelDownload(variant: ModelVariant)
    fun importLocalModel(sourceUriOrPath: String, onImported: (String) -> Unit, onError: (String) -> Unit)
}

expect fun createModelInstaller(store: com.mycharacter.app.storage.LocalStore): ModelInstaller
