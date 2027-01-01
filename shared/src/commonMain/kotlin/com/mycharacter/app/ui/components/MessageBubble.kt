package com.mycharacter.app.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mycharacter.app.model.CharacterProfile
import com.mycharacter.app.model.ChatMessage
import com.mycharacter.app.model.MessageRole
import com.mycharacter.app.model.UserPersona
import com.mycharacter.app.storage.PlatformBridge
import com.mycharacter.app.ui.strings.Strings
import com.mycharacter.app.ui.strings.detectTextDirection
import com.mycharacter.app.ui.theme.AppColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MessageBubbleRow(
    message: ChatMessage,
    character: CharacterProfile,
    persona: UserPersona,
    isStreamingThisMessage: Boolean,
    isLastAssistantMessage: Boolean,
    canRegenerate: Boolean,
    onRegenerate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val isUser = message.role == MessageRole.USER
    var justCopied by remember(message.id) { mutableStateOf(false) }

    // Always anchor User on the physical RIGHT and Character on the physical LEFT, matching Character.AI
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Top,
        ) {
            if (!isUser) {
                AvatarView(
                    name = character.name,
                    avatarPath = character.avatarPath,
                    size = 34.dp,
                    accentHex = character.accentColorHex,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.width(10.dp))
            }

            Column(
                modifier = Modifier.widthIn(max = 560.dp),
                horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
            ) {
                val senderName = if (isUser) {
                    persona.name.trim().ifBlank { "You" }
                } else {
                    character.name.trim()
                }
                Text(
                    text = senderName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = AppColors.TextMuted,
                        fontWeight = FontWeight.Medium,
                        textDirection = detectTextDirection(senderName),
                    ),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )

                val bubbleShape = if (isUser) {
                    RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                } else {
                    RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                }
                val bubbleBg = if (isUser) AppColors.BgUserBubble else AppColors.BgCharacterBubble
                val borderColor = if (isUser) {
                    AppColors.Accent.copy(alpha = 0.35f)
                } else {
                    AppColors.BorderSubtle
                }

                Box(
                    modifier = Modifier
                        .clip(bubbleShape)
                        .background(bubbleBg)
                        .border(1.dp, borderColor, bubbleShape)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    if (message.content.isEmpty() && isStreamingThisMessage) {
                        TypingDots(Strings.thinkingHint)
                    } else {
                        val direction = remember(message.content) { detectTextDirection(message.content) }
                        val styledText = remember(message.content) {
                            formatRoleplayText(message.content)
                        }
                        if (isStreamingThisMessage) {
                            Text(
                                text = styledText,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = AppColors.TextPrimary,
                                    textDirection = direction,
                                ),
                            )
                        } else {
                            SelectionContainer {
                                Text(
                                    text = styledText,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        color = AppColors.TextPrimary,
                                        textDirection = direction,
                                    ),
                                )
                            }
                        }
                    }
                }

                if (!isStreamingThisMessage && message.content.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 4.dp),
                    ) {
                        if (!isUser && isLastAssistantMessage && canRegenerate) {
                            ActionChip(
                                icon = AppIcons.Refresh,
                                label = Strings.regenerate,
                                accent = true,
                                onClick = onRegenerate,
                            )
                        }
                        ActionChip(
                            icon = AppIcons.Edit,
                            label = Strings.edit,
                            accent = false,
                            onClick = onEdit,
                        )
                        ActionChip(
                            icon = if (justCopied) AppIcons.Check else AppIcons.Copy,
                            label = if (justCopied) Strings.copied else Strings.copy,
                            accent = false,
                            onClick = {
                                PlatformBridge.copyToClipboard(message.content)
                                justCopied = true
                            },
                        )
                        ActionChip(
                            icon = AppIcons.Delete,
                            label = Strings.delete,
                            accent = false,
                            danger = true,
                            onClick = onDelete,
                        )
                    }
                }
            }

            if (isUser) {
                Spacer(Modifier.width(10.dp))
                AvatarView(
                    name = persona.name.ifBlank { "You" },
                    avatarPath = persona.avatarPath,
                    size = 34.dp,
                    accentHex = persona.accentColorHex,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Boolean,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = if (accent) AppColors.AccentSoft else AppColors.BgSurface
    val border = if (accent) AppColors.Accent.copy(alpha = 0.45f) else AppColors.BorderSubtle
    val fg = when {
        accent -> AppColors.AccentBright
        danger -> AppColors.TextMuted
        else -> AppColors.TextSecondary
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = fg,
                fontSize = 11.sp,
            ),
        )
    }
}

@Composable
private fun TypingDots(hint: String) {
    val transition = rememberInfiniteTransition()
    val alpha1 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550), RepeatMode.Reverse),
    )
    val alpha2 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550, delayMillis = 160), RepeatMode.Reverse),
    )
    val alpha3 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550, delayMillis = 320), RepeatMode.Reverse),
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(alpha1, alpha2, alpha3).forEach { a ->
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .alpha(a)
                    .clip(RoundedCornerShape(4.dp))
                    .background(AppColors.AccentBright),
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = AppColors.TextMuted,
            ),
        )
    }
}

/**
 * Formats `*italic action/narration*` and `**bold**` spans lightly in Character.AI style.
 */
private fun formatRoleplayText(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        if (i + 1 < text.length && text[i] == '*' && text[i + 1] == '*') {
            val end = text.indexOf("**", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = AppColors.TextPrimary))
                append(text.substring(i + 2, end))
                pop()
                i = end + 2
                continue
            }
        }
        if (text[i] == '*') {
            val end = text.indexOf('*', i + 1)
            if (end > i + 1 && !text.substring(i + 1, end).contains("\n\n")) {
                pushStyle(
                    SpanStyle(
                        fontStyle = FontStyle.Italic,
                        color = Color(0xFFB6C2DE),
                    ),
                )
                append(text.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }
        append(text[i])
        i++
    }
}
