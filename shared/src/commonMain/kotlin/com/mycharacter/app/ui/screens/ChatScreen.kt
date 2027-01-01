package com.mycharacter.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mycharacter.app.model.ChatMessage
import com.mycharacter.app.model.ChatSession
import com.mycharacter.app.model.MessageRole
import com.mycharacter.app.model.ModelLoadState
import com.mycharacter.app.model.UserPersona
import com.mycharacter.app.storage.PlatformBridge
import com.mycharacter.app.ui.AppController
import com.mycharacter.app.ui.components.AppIcons
import com.mycharacter.app.ui.components.AvatarView
import com.mycharacter.app.ui.components.KeepScreenOn
import com.mycharacter.app.ui.components.MessageBubbleRow
import com.mycharacter.app.ui.strings.Strings
import com.mycharacter.app.ui.strings.detectTextDirection
import com.mycharacter.app.ui.theme.AppColors
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(controller: AppController) {
    val settings by controller.settings.collectAsState()
    val personas by controller.personas.collectAsState()
    val characters by controller.characters.collectAsState()
    val allChats by controller.allChats.collectAsState()
    val activeCharId by controller.activeCharacterId.collectAsState()
    val activeChatId by controller.activeChatId.collectAsState()
    val streamingId by controller.streamingMessageId.collectAsState()
    val loadState by controller.modelLoadState.collectAsState()
    val errorMsg by controller.errorMessage.collectAsState()

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val uiScope = rememberCoroutineScope()

    val character = characters.firstOrNull { it.id == activeCharId } ?: return
    val characterChats = remember(allChats, character.id) {
        allChats.filter { it.characterId == character.id }
    }
    val activeChat = characterChats.firstOrNull { it.id == activeChatId } ?: characterChats.firstOrNull()
    val persona = remember(personas, activeChat, settings.activePersonaId) {
        controller.activePersonaForChat(activeChat)
    }

    var inputText by remember(activeChat?.id) { mutableStateOf(controller.draftForChat(activeChat?.id)) }
    val inputFocusRequester = remember { FocusRequester() }
    var showChatHistoryDialog by remember { mutableStateOf(false) }
    var showPersonaSwitcher by remember { mutableStateOf(false) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var deletingMessage by remember { mutableStateOf<ChatMessage?>(null) }

    val listState = rememberLazyListState()
    val messages = activeChat?.messages.orEmpty()
    val lastMsg = messages.lastOrNull()
    val lastContentLen = lastMsg?.content?.length ?: 0

    // Non-hijacking auto-follow: follows live output unless the user scrolls up to read history.
    var autoFollow by remember(activeChat?.id) { mutableStateOf(true) }

    val scrollConnection = remember(activeChat?.id) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 2f) {
                    autoFollow = false
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(listState, activeChat?.id) {
        snapshotFlow {
            Triple(listState.isScrollInProgress, listState.canScrollForward, autoFollow)
        }.collect { (scrolling, canForward, following) ->
            if (!following && !scrolling && !canForward) {
                autoFollow = true
            }
        }
    }

    LaunchedEffect(activeChat?.id) {
        autoFollow = true
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(messages.size, lastContentLen) {
        if (autoFollow && messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    val isGenerating = streamingId != null
    KeepScreenOn(enabled = isGenerating || loadState is ModelLoadState.Loading)

    Scaffold(
        containerColor = AppColors.BgRoot,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            // Character.AI-style Top Bar: Back + Character Photo & Name + Chat Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.BgSurface)
                    .border(1.dp, AppColors.BorderSubtle)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            controller.navigateBack()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.ArrowBack, contentDescription = Strings.back, tint = AppColors.TextPrimary)
                }

                AvatarView(
                    name = character.name,
                    avatarPath = character.avatarPath,
                    size = 40.dp,
                    accentHex = character.accentColorHex,
                )

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = character.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = AppColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            textDirection = detectTextDirection(character.name),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val activeModelName = remember(settings.selectedModelVariantId, settings.customModelPath) {
                        val custom = settings.customModelPath
                        when {
                            custom.isNullOrBlank() -> settings.selectedVariant().shortLabel
                            custom.contains("0.8B", ignoreCase = true) -> "Qwen3.5 0.8B"
                            custom.contains("2B", ignoreCase = true) -> "Qwen3.5 2B"
                            custom.contains("4B", ignoreCase = true) -> "Qwen3.5 4B"
                            else -> "Local Model"
                        }
                    }
                    val subtitle = when {
                        isGenerating -> Strings.thinkingHint
                        loadState is ModelLoadState.Loading -> (loadState as ModelLoadState.Loading).statusMessage
                        else -> "$activeModelName • ${Strings.offlineBadge}"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (isGenerating) AppColors.AccentBright else AppColors.TextMuted,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(onClick = { controller.startNewChatWithActiveCharacter() }) {
                    Icon(AppIcons.Add, contentDescription = Strings.newChat, tint = AppColors.TextPrimary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { showChatHistoryDialog = true }) {
                    Icon(AppIcons.ChatHistory, contentDescription = Strings.chatHistory, tint = AppColors.TextPrimary, modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = { controller.openEditCharacterEditor(character.id) }) {
                    Icon(AppIcons.Edit, contentDescription = Strings.editCharacter, tint = AppColors.TextSecondary, modifier = Modifier.size(19.dp))
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { showPersonaSwitcher = true },
                    contentAlignment = Alignment.Center,
                ) {
                    AvatarView(
                        name = persona.name.ifBlank { "You" },
                        avatarPath = persona.avatarPath,
                        size = 28.dp,
                        accentHex = persona.accentColorHex,
                    )
                }
            }

            // Model loading progress banner
            if (loadState is ModelLoadState.Loading) {
                val loading = loadState as ModelLoadState.Loading
                LinearProgressIndicator(
                    progress = { loading.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = AppColors.Accent,
                    trackColor = AppColors.BgSurface,
                )
            }

            // Error banner if any
            if (!errorMsg.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AppColors.Danger.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = errorMsg.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = AppColors.Danger,
                            textDirection = TextDirection.Content,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { controller.clearError() }, modifier = Modifier.size(28.dp)) {
                        Icon(AppIcons.Close, contentDescription = null, tint = AppColors.Danger, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Center Message Bubbles Area + jump-to-bottom pill when user scrolls up
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .widthIn(max = 860.dp)
                        .fillMaxSize()
                        .nestedScroll(scrollConnection),
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val isLastAssistant = lastMsg?.id == msg.id && msg.role == MessageRole.ASSISTANT
                        MessageBubbleRow(
                            message = msg,
                            character = character,
                            persona = persona,
                            isStreamingThisMessage = msg.id == streamingId,
                            isLastAssistantMessage = isLastAssistant,
                            canRegenerate = !isGenerating && isLastAssistant,
                            onRegenerate = {
                                autoFollow = true
                                controller.regenerateLastAssistantMessage()
                            },
                            onEdit = { editingMessage = msg },
                            onDelete = { deletingMessage = msg },
                        )
                    }
                }

                if (!autoFollow && listState.canScrollForward && messages.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(AppColors.BgCard)
                            .border(1.dp, AppColors.Accent.copy(alpha = 0.6f), CircleShape)
                            .clickable {
                                autoFollow = true
                                uiScope.launch {
                                    listState.animateScrollToItem(messages.lastIndex)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AppIcons.ArrowDown,
                            contentDescription = "Scroll to bottom",
                            tint = AppColors.TextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Bottom "Message..." Input Box (Text-only chat!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.BgRoot)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(AppColors.BgInput)
                        .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(24.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            inputFocusRequester.requestFocus()
                            keyboardController?.show()
                        }
                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp),
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = Strings.messagePlaceholder,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = AppColors.TextMuted,
                                ),
                            )
                        }
                        val inputDir = remember(inputText) {
                            if (inputText.isEmpty()) TextDirection.Content else detectTextDirection(inputText)
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { updated ->
                                inputText = updated
                                activeChat?.id?.let { id -> controller.updateChatDraft(id, updated) }
                            },
                            maxLines = 5,
                            cursorBrush = SolidColor(AppColors.AccentBright),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = AppColors.TextPrimary,
                                textDirection = inputDir,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(inputFocusRequester)
                                .onPreviewKeyEvent { event ->
                                    if (PlatformBridge.isDesktopPlatform() &&
                                        event.type == KeyEventType.KeyDown &&
                                        event.key == Key.Enter &&
                                        !event.isShiftPressed
                                    ) {
                                        if (!isGenerating) {
                                            val payload = inputText
                                            inputText = ""
                                            autoFollow = true
                                            controller.submitOrContinueMessage(payload)
                                        }
                                        true
                                    } else {
                                        false
                                    }
                                },
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    if (isGenerating) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(AppColors.Danger.copy(alpha = 0.9f))
                                .clickable { controller.stopGeneration() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.Stop,
                                contentDescription = Strings.stopGenerating,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    } else {
                        val hasTypedText = inputText.isNotBlank()
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (hasTypedText) AppColors.Accent else AppColors.AccentSoft)
                                .then(
                                    if (!hasTypedText) {
                                        Modifier.border(1.dp, AppColors.Accent.copy(alpha = 0.65f), CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable {
                                    val payload = inputText
                                    inputText = ""
                                    autoFollow = true
                                    controller.submitOrContinueMessage(payload)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = AppIcons.Send,
                                contentDescription = if (hasTypedText) "Send" else Strings.continueTurn,
                                tint = if (hasTypedText) Color.White else AppColors.AccentBright,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showChatHistoryDialog) {
        ChatHistoryDialog(
            chats = characterChats,
            activeChatId = activeChat?.id,
            onDismiss = { showChatHistoryDialog = false },
            onSelectChat = { chatId ->
                showChatHistoryDialog = false
                controller.switchToChat(chatId)
            },
            onNewChat = {
                showChatHistoryDialog = false
                controller.startNewChatWithActiveCharacter()
            },
            onDeleteChat = { chatId ->
                controller.deleteChatSession(chatId)
            },
        )
    }

    if (showPersonaSwitcher) {
        PersonaSwitcherDialog(
            personas = personas,
            activePersonaId = persona.id,
            onDismiss = { showPersonaSwitcher = false },
            onSelect = { selectedId ->
                showPersonaSwitcher = false
                controller.setActivePersona(selectedId)
            },
            onManage = {
                showPersonaSwitcher = false
                controller.openPersonasList()
            },
            onCreateNew = {
                showPersonaSwitcher = false
                controller.openNewPersonaEditor()
            },
        )
    }

    val targetEdit = editingMessage
    if (targetEdit != null && activeChat != null) {
        EditMessageDialog(
            initialContent = targetEdit.content,
            onDismiss = { editingMessage = null },
            onSave = { updatedText ->
                editingMessage = null
                controller.editMessage(activeChat.id, targetEdit.id, updatedText)
            },
        )
    }

    val targetDelete = deletingMessage
    if (targetDelete != null && activeChat != null) {
        AlertDialog(
            onDismissRequest = { deletingMessage = null },
            containerColor = AppColors.BgCard,
            title = { Text(Strings.deleteMessage, color = AppColors.TextPrimary) },
            text = { Text(Strings.confirmDelete, color = AppColors.TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingMessage = null
                        controller.deleteMessage(activeChat.id, targetDelete.id)
                    },
                ) {
                    Text(Strings.delete, color = AppColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingMessage = null }) {
                    Text(Strings.cancel, color = AppColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun EditMessageDialog(
    initialContent: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draft by remember(initialContent) { mutableStateOf(initialContent) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.BgCard,
        title = { Text(Strings.editMessage, color = AppColors.TextPrimary) },
        text = {
            BidiLabeledTextField(
                label = "",
                value = draft,
                onValueChange = { draft = it },
                placeholder = Strings.messagePlaceholder,
                singleLine = false,
                minHeightDp = 120,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (draft.isNotBlank()) onSave(draft) },
                enabled = draft.isNotBlank(),
            ) {
                Text(Strings.save, color = AppColors.AccentBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.cancel, color = AppColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun PersonaSwitcherDialog(
    personas: List<UserPersona>,
    activePersonaId: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
    onManage: () -> Unit,
    onCreateNew: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.BgCard,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Strings.switchPersona, style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onCreateNew) {
                    Icon(AppIcons.Add, contentDescription = null, tint = AppColors.AccentBright, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(Strings.newPersona, color = AppColors.AccentBright)
                }
            }
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
            ) {
                items(personas, key = { it.id }) { p ->
                    val isSelected = p.id == activePersonaId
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
                            .clickable { onSelect(p.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AvatarView(
                            name = p.name,
                            avatarPath = p.avatarPath,
                            size = 34.dp,
                            accentHex = p.accentColorHex,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = p.name,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    textDirection = detectTextDirection(p.name),
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (p.description.isNotBlank()) {
                                Text(
                                    text = p.description,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDirection = detectTextDirection(p.description),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (isSelected) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = Strings.activePersonaBadge,
                                tint = AppColors.AccentBright,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onManage) {
                Text(Strings.personasTitle, color = AppColors.AccentBright)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.cancel, color = AppColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun ChatHistoryDialog(
    chats: List<ChatSession>,
    activeChatId: String?,
    onDismiss: () -> Unit,
    onSelectChat: (String) -> Unit,
    onNewChat: () -> Unit,
    onDeleteChat: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.BgCard,
        titleContentColor = AppColors.TextPrimary,
        textContentColor = AppColors.TextSecondary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Strings.chatHistory, style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onNewChat) {
                    Icon(AppIcons.Add, contentDescription = null, tint = AppColors.AccentBright, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(Strings.newChat, color = AppColors.AccentBright)
                }
            }
        },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
            ) {
                items(chats, key = { it.id }) { session ->
                    val isCurrent = session.id == activeChatId
                    val preview = session.messages.lastOrNull()?.content.orEmpty()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) AppColors.AccentSoft else AppColors.BgSurface)
                            .border(
                                1.dp,
                                if (isCurrent) AppColors.Accent else AppColors.BorderSubtle,
                                RoundedCornerShape(12.dp),
                            )
                            .clickable { onSelectChat(session.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    textDirection = detectTextDirection(session.title),
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (preview.isNotBlank()) {
                                Text(
                                    text = preview,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDirection = detectTextDirection(preview),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteChat(session.id) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = AppIcons.Delete,
                                contentDescription = Strings.deleteChat,
                                tint = AppColors.TextMuted,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(Strings.cancel, color = AppColors.TextSecondary)
            }
        },
    )
}
