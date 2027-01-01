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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.mycharacter.app.storage.PlatformBridge
import com.mycharacter.app.ui.AppController
import com.mycharacter.app.ui.components.AppIcons
import com.mycharacter.app.ui.components.AvatarView
import com.mycharacter.app.ui.strings.Strings
import com.mycharacter.app.ui.strings.detectTextDirection
import com.mycharacter.app.ui.theme.AppColors

@Composable
fun CharacterEditorScreen(controller: AppController) {
    val characters by controller.characters.collectAsState()
    val editingId by controller.editingCharacterId.collectAsState()
    val charDraft by controller.charEditorDraft.collectAsState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val existing = remember(editingId, characters) {
        editingId?.let { id -> characters.firstOrNull { it.id == id } }
    }

    var name by remember(editingId) {
        mutableStateOf(
            if (charDraft.editingId == editingId && charDraft.name.isNotEmpty()) charDraft.name
            else existing?.name.orEmpty(),
        )
    }
    var description by remember(editingId) {
        mutableStateOf(
            if (charDraft.editingId == editingId && charDraft.description.isNotEmpty()) charDraft.description
            else existing?.description.orEmpty(),
        )
    }
    var firstMessage by remember(editingId) {
        mutableStateOf(
            if (charDraft.editingId == editingId && charDraft.firstMessage.isNotEmpty()) charDraft.firstMessage
            else existing?.firstMessage.orEmpty(),
        )
    }
    var pickedPhotoSource by remember(existing?.id) { mutableStateOf<String?>(null) }
    var removeExistingPhoto by remember(existing?.id) { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val displayAvatarPath = when {
        !pickedPhotoSource.isNullOrBlank() -> pickedPhotoSource
        removeExistingPhoto -> null
        else -> existing?.avatarPath
    }

    Scaffold(
        containerColor = AppColors.BgRoot,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.BgSurface)
                    .border(1.dp, AppColors.BorderSubtle)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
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
                            ) {
                                focusManager.clearFocus(force = true)
                                keyboardController?.hide()
                                controller.navigateBack()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(AppIcons.ArrowBack, contentDescription = Strings.back, tint = AppColors.TextPrimary)
                    }
                    Text(
                        text = if (existing == null) Strings.newCharacter else Strings.editCharacter,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }

                if (existing != null) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(AppIcons.Delete, contentDescription = Strings.deleteCharacter, tint = AppColors.Danger)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Avatar row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AvatarView(
                        name = name.ifBlank { "?" },
                        avatarPath = displayAvatarPath,
                        size = 84.dp,
                        accentHex = existing?.accentColorHex ?: 0xFF6C7BFFL,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = Strings.avatarLabel,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    PlatformBridge.pickImageFile { picked ->
                                        if (!picked.isNullOrBlank()) {
                                            pickedPhotoSource = picked
                                            removeExistingPhoto = false
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(AppIcons.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(Strings.pickPhoto)
                            }
                            if (displayAvatarPath != null) {
                                TextButton(
                                    onClick = {
                                        pickedPhotoSource = null
                                        removeExistingPhoto = true
                                    },
                                ) {
                                    Text(Strings.removePhoto, color = AppColors.Danger)
                                }
                            }
                        }
                    }
                }

                BidiLabeledTextField(
                    label = Strings.nameLabel,
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                        controller.updateCharacterDraft(it, description, firstMessage)
                    },
                    placeholder = "e.g. Aria",
                    singleLine = true,
                    minHeightDp = 48,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                )

                BidiLabeledTextField(
                    label = Strings.characterDescriptionLabel,
                    value = description,
                    onValueChange = {
                        description = it
                        controller.updateCharacterDraft(name, it, firstMessage)
                    },
                    placeholder = Strings.characterDescriptionHint,
                    singleLine = false,
                    minHeightDp = 140,
                )

                BidiLabeledTextField(
                    label = Strings.firstMessageLabel,
                    value = firstMessage,
                    onValueChange = {
                        firstMessage = it
                        controller.updateCharacterDraft(name, description, it)
                    },
                    placeholder = Strings.firstMessageHint,
                    singleLine = false,
                    minHeightDp = 110,
                )

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium.copy(color = AppColors.Danger),
                    )
                }

                Spacer(Modifier.height(4.dp))

                Button(
                    onClick = {
                        if (name.trim().isEmpty()) {
                            validationError = Strings.emptyNameError
                        } else {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            controller.saveCharacter(
                                existingId = existing?.id,
                                name = name,
                                description = description,
                                firstMessage = firstMessage,
                                pickedPhotoSource = pickedPhotoSource,
                                removeExistingPhoto = removeExistingPhoto,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent),
                ) {
                    Text(Strings.save, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showDeleteConfirm && existing != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = AppColors.BgCard,
            title = { Text(Strings.deleteCharacter, color = AppColors.TextPrimary) },
            text = { Text(Strings.confirmDelete, color = AppColors.TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        controller.deleteCharacter(existing.id)
                    },
                ) {
                    Text(Strings.delete, color = AppColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(Strings.cancel, color = AppColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
fun BidiLabeledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    singleLine: Boolean,
    minHeightDp: Int,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val labelDir = remember(label) { detectTextDirection(label) }
    val placeholderDir = remember(placeholder) { detectTextDirection(placeholder) }
    val valueDir = remember(value) {
        if (value.isEmpty()) TextDirection.Content else detectTextDirection(value)
    }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = AppColors.TextPrimary,
                    textDirection = labelDir,
                ),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeightDp.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(AppColors.BgInput)
                .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(14.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = AppColors.TextMuted,
                        textDirection = placeholderDir,
                    ),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                cursorBrush = SolidColor(AppColors.AccentBright),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = AppColors.TextPrimary,
                    textDirection = valueDir,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = (minHeightDp - 24).coerceAtLeast(24).dp)
                    .focusRequester(focusRequester),
            )
        }
    }
}
