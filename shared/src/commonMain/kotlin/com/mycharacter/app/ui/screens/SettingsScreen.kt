package com.mycharacter.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mycharacter.app.storage.PlatformBridge
import com.mycharacter.app.ui.AppController
import com.mycharacter.app.ui.components.AppIcons
import com.mycharacter.app.ui.strings.Strings
import com.mycharacter.app.ui.strings.detectTextDirection
import com.mycharacter.app.ui.theme.AppColors
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(controller: AppController) {
    val settings by controller.settings.collectAsState()
    val installedPath = controller.store.getInstalledModelPath(settings)

    Scaffold(
        containerColor = AppColors.BgRoot,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.BgSurface)
                    .border(1.dp, AppColors.BorderSubtle)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { controller.navigateBack() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.ArrowBack, contentDescription = Strings.back, tint = AppColors.TextPrimary)
                }
                Text(Strings.settings, style = MaterialTheme.typography.titleLarge)
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Reply length (default Medium = 200 tokens)
                SettingsCard(title = Strings.replyLengthTitle) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OptionChip(
                            label = "${Strings.replyLengthShort} (120)",
                            selected = settings.maxReplyTokens <= 150,
                            onClick = {
                                controller.updateSettings({ it.copy(maxReplyTokens = 120) }, reloadEngine = false)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        OptionChip(
                            label = "${Strings.replyLengthBalanced} (200)",
                            selected = settings.maxReplyTokens in 151..300,
                            onClick = {
                                controller.updateSettings({ it.copy(maxReplyTokens = 200) }, reloadEngine = false)
                            },
                            modifier = Modifier.weight(1f),
                        )
                        OptionChip(
                            label = "${Strings.replyLengthLong} (400)",
                            selected = settings.maxReplyTokens > 300,
                            onClick = {
                                controller.updateSettings({ it.copy(maxReplyTokens = 400) }, reloadEngine = false)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Context window (16K / 32K)
                SettingsCard(title = Strings.contextWindowTitle) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OptionChip(
                            label = Strings.context16kLabel,
                            selected = settings.normalizedContextSize() == 16384,
                            onClick = {
                                controller.updateSettings(
                                    { it.copy(contextSizeTokens = 16384) },
                                    reloadEngine = true,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                        OptionChip(
                            label = Strings.context32kLabel,
                            selected = settings.normalizedContextSize() == 32768,
                            onClick = {
                                controller.updateSettings(
                                    { it.copy(contextSizeTokens = 32768) },
                                    reloadEngine = true,
                                )
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = Strings.contextHint,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                // Temperature
                SettingsCard(
                    title = "${Strings.temperatureTitle}: ${(settings.temperature * 100).roundToInt() / 100.0}",
                ) {
                    Slider(
                        value = settings.temperature,
                        onValueChange = { v ->
                            controller.updateSettings({ it.copy(temperature = v) }, reloadEngine = false)
                        },
                        valueRange = 0.2f..1.2f,
                        colors = SliderDefaults.colors(
                            thumbColor = AppColors.AccentBright,
                            activeTrackColor = AppColors.Accent,
                        ),
                    )
                }

                // CPU Threads
                SettingsCard(
                    title = "${Strings.threadsTitle}: " +
                        if (settings.cpuThreads == 0) Strings.threadsAuto else settings.cpuThreads.toString(),
                ) {
                    val threadChoices = listOf(0, 2, 4, 6, 8)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        threadChoices.forEach { count ->
                            OptionChip(
                                label = if (count == 0) "Auto" else "$count",
                                selected = settings.cpuThreads == count,
                                onClick = {
                                    controller.updateSettings(
                                        { it.copy(cpuThreads = count) },
                                        reloadEngine = true,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // GPU Offload on Windows
                if (PlatformBridge.isDesktopPlatform()) {
                    SettingsCard(title = Strings.gpuOffloadTitle) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = Strings.gpuOffloadHint,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                            )
                            Switch(
                                checked = settings.enableGpuOffload,
                                onCheckedChange = { enabled ->
                                    controller.updateSettings(
                                        { it.copy(enableGpuOffload = enabled) },
                                        reloadEngine = true,
                                    )
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = AppColors.Accent),
                            )
                        }
                    }
                }

                // Model management & path info
                SettingsCard(title = Strings.modelStatusTitle) {
                    Text(
                        text = installedPath ?: "Not installed",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { controller.openModelSetup() },
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(Strings.modelSetupTitle)
                    }
                }

                SettingsCard(title = Strings.storagePathTitle) {
                    Text(
                        text = controller.store.rootDir,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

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
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.BgCard)
            .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                textDirection = detectTextDirection(title),
            ),
        )
        content()
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AppColors.AccentSoft else AppColors.BgSurface)
            .border(
                1.dp,
                if (selected) AppColors.Accent else AppColors.BorderSubtle,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                color = if (selected) AppColors.AccentBright else AppColors.TextSecondary,
                textDirection = detectTextDirection(label),
            ),
        )
    }
}
