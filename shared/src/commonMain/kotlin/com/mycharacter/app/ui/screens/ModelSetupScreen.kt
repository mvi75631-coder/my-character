package com.mycharacter.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.mycharacter.app.model.DownloadState
import com.mycharacter.app.model.ModelVariant
import com.mycharacter.app.resources.Res
import com.mycharacter.app.resources.app_logo
import com.mycharacter.app.storage.PlatformBridge
import com.mycharacter.app.ui.AppController
import com.mycharacter.app.ui.components.AppIcons
import com.mycharacter.app.ui.components.KeepScreenOn
import com.mycharacter.app.ui.strings.Strings
import com.mycharacter.app.ui.strings.detectTextDirection
import com.mycharacter.app.ui.strings.formatBytes
import com.mycharacter.app.ui.theme.AppColors
import org.jetbrains.compose.resources.painterResource

@Composable
fun ModelSetupScreen(controller: AppController) {
    val settings by controller.settings.collectAsState()
    val downloadState by controller.downloadState.collectAsState()
    val selectedVariant = settings.selectedVariant()
    val canGoHome = remember(downloadState, settings) {
        downloadState is DownloadState.Installed || controller.store.getInstalledModelPath(settings) != null
    }

    KeepScreenOn(enabled = downloadState is DownloadState.Downloading || downloadState is DownloadState.Verifying)

    val freeSpaceBytes = remember(downloadState, selectedVariant) {
        PlatformBridge.availableStorageBytes(controller.store.modelsDir)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.BgRoot),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (canGoHome) {
                        IconButton(onClick = { controller.finishModelSetupAndEnterApp() }) {
                            Icon(AppIcons.ArrowBack, contentDescription = Strings.back, tint = AppColors.TextPrimary)
                        }
                    }
                    Image(
                        painter = painterResource(Res.drawable.app_logo),
                        contentDescription = Strings.appName,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Text(
                        text = Strings.appName,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(AppColors.BgCard)
                    .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(18.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = Strings.modelSetupTitle,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = Strings.modelSetupSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                )

                Spacer(Modifier.height(4.dp))
                Text(
                    text = Strings.modelVariantLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = AppColors.TextPrimary,
                    ),
                )

                val isLocked = downloadState is DownloadState.Downloading || downloadState is DownloadState.Verifying
                ModelVariant.entries.forEach { variant ->
                    val isSelected = variant == selectedVariant
                    val isInstalledOnDisk = remember(variant, downloadState) {
                        controller.store.getModelPathIfInstalledForVariant(variant) != null
                    }
                    val title = variant.displayName
                    val summary = variant.summary
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) AppColors.AccentSoft else AppColors.BgSurface)
                            .border(
                                1.dp,
                                if (isSelected) AppColors.Accent else AppColors.BorderSubtle,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable(enabled = !isLocked) { controller.selectModelVariant(variant) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { if (!isLocked) controller.selectModelVariant(variant) },
                            colors = RadioButtonDefaults.colors(selectedColor = AppColors.Accent),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        textDirection = detectTextDirection(title),
                                    ),
                                )
                                if (isInstalledOnDisk) {
                                    Text(
                                        text = "Installed",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = AppColors.Success,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(AppColors.Success.copy(alpha = 0.16f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDirection = detectTextDirection(summary),
                                ),
                            )
                        }
                    }
                }

                // Exact file size + available storage info
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppColors.BgSurface)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = Strings.modelSizeLabel,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            text = formatBytes(selectedVariant.exactSizeBytes),
                            style = MaterialTheme.typography.titleMedium.copy(color = AppColors.AccentBright),
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = Strings.freeSpaceLabel,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            text = if (freeSpaceBytes > 0L) formatBytes(freeSpaceBytes) else "—",
                            style = MaterialTheme.typography.titleMedium.copy(color = AppColors.TextPrimary),
                        )
                    }
                }

                // Download / Progress area
                when (val state = downloadState) {
                    is DownloadState.NotInstalled -> {
                        Button(
                            onClick = { controller.startModelDownload() },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent),
                        ) {
                            Icon(AppIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(Strings.downloadAndInstall, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    is DownloadState.Downloading -> {
                        val total = state.totalBytes.coerceAtLeast(1L)
                        val pct = (state.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        val etaSec = if (state.bytesPerSecond > 0L) {
                            ((total - state.downloadedBytes).coerceAtLeast(0L) / state.bytesPerSecond)
                        } else {
                            0L
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${(pct * 100).toInt()}% • ${formatBytes(state.downloadedBytes)} / ${formatBytes(total)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = AppColors.TextPrimary),
                                )
                                Text(
                                    text = buildString {
                                        if (state.bytesPerSecond > 0L) {
                                            append("${formatBytes(state.bytesPerSecond)}/s")
                                            if (etaSec > 0L) append(" • ${formatEta(etaSec)}")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                                color = AppColors.Accent,
                                trackColor = AppColors.BgSurface,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { controller.pauseModelDownload() },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(Strings.pauseDownload)
                                }
                                OutlinedButton(
                                    onClick = { controller.cancelModelDownload() },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(Strings.cancelDownload, color = AppColors.Danger)
                                }
                            }
                        }
                    }

                    is DownloadState.Paused -> {
                        val total = state.totalBytes.coerceAtLeast(1L)
                        val pct = (state.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "${(pct * 100).toInt()}% • ${formatBytes(state.downloadedBytes)} / ${formatBytes(total)}",
                                style = MaterialTheme.typography.bodyMedium.copy(color = AppColors.Warning),
                            )
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                                color = AppColors.Warning,
                                trackColor = AppColors.BgSurface,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { controller.startModelDownload() },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent),
                                ) {
                                    Text(Strings.resumeDownload)
                                }
                                OutlinedButton(
                                    onClick = { controller.cancelModelDownload() },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(Strings.cancelDownload, color = AppColors.Danger)
                                }
                            }
                        }
                    }

                    is DownloadState.Verifying -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(Strings.verifyingModel, style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                color = AppColors.Accent,
                                trackColor = AppColors.BgSurface,
                            )
                        }
                    }

                    is DownloadState.Installed -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(AppIcons.Check, contentDescription = null, tint = AppColors.Success, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "${Strings.modelReady} (${formatBytes(state.sizeBytes)})",
                                    style = MaterialTheme.typography.titleMedium.copy(color = AppColors.Success),
                                )
                            }
                            Button(
                                onClick = { controller.finishModelSetupAndEnterApp() },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent),
                            ) {
                                Text(Strings.startChat, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    is DownloadState.Error -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = AppColors.Danger,
                                    textDirection = TextDirection.Content,
                                ),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { controller.startModelDownload() },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent),
                                ) {
                                    Text(Strings.retry)
                                }
                                if (state.downloadedBytes > 0L) {
                                    OutlinedButton(
                                        onClick = { controller.cancelModelDownload() },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(Strings.cancelDownload)
                                    }
                                }
                            }
                        }
                    }
                }

                // Import existing GGUF file button (great if user already downloaded Qwen3.5 4B locally)
                if (downloadState !is DownloadState.Downloading && downloadState !is DownloadState.Verifying) {
                    OutlinedButton(
                        onClick = {
                            PlatformBridge.pickGgufFile { picked ->
                                if (!picked.isNullOrBlank()) {
                                    controller.importLocalModel(picked)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(AppIcons.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(Strings.importLocalGguf)
                    }
                }
            }

            // Privacy guarantee card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AppColors.BgSurface)
                    .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(AppIcons.Check, contentDescription = null, tint = AppColors.Success, modifier = Modifier.size(18.dp))
                Text(
                    text = Strings.privacyNotice,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun formatEta(seconds: Long): String {
    val mins = seconds / 60L
    val secs = seconds % 60L
    return if (mins > 0L) "${mins}m ${secs}s" else "${secs}s"
}
