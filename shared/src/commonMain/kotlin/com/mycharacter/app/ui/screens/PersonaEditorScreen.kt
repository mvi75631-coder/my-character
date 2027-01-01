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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mycharacter.app.storage.PlatformBridge
import com.mycharacter.app.ui.AppController
import com.mycharacter.app.ui.components.AppIcons
import com.mycharacter.app.ui.components.AvatarView
import com.mycharacter.app.ui.strings.Strings
import com.mycharacter.app.ui.theme.AppColors

@Composable
fun PersonaEditorScreen(controller: AppController) {
    val personas by controller.personas.collectAsState()
    val editingId by controller.editingPersonaId.collectAsState()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val existing = remember(editingId, personas) {
        editingId?.let { id -> personas.firstOrNull { it.id == id } }
    }

    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember(existing?.id) { mutableStateOf(existing?.description.orEmpty()) }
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
                        text = if (existing == null) Strings.newPersona else Strings.editPersona,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }

                if (existing != null && personas.size > 1) {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(AppIcons.Delete, contentDescription = Strings.deletePersona, tint = AppColors.Danger)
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AppColors.AccentSoft)
                        .border(1.dp, AppColors.Accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(AppIcons.Person, contentDescription = null, tint = AppColors.AccentBright, modifier = Modifier.size(20.dp))
                    Text(
                        text = Strings.personaSubtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(color = AppColors.TextPrimary),
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AvatarView(
                        name = name.ifBlank { "You" },
                        avatarPath = displayAvatarPath,
                        size = 84.dp,
                        accentHex = existing?.accentColorHex ?: 0xFF4F46E5L,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(Strings.avatarLabel, style = MaterialTheme.typography.titleMedium)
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
                    label = Strings.personaNameLabel,
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    placeholder = "Alex / Erin",
                    singleLine = true,
                    minHeightDp = 48,
                )

                BidiLabeledTextField(
                    label = Strings.personaDescriptionLabel,
                    value = description,
                    onValueChange = { description = it },
                    placeholder = Strings.personaDescriptionHint,
                    singleLine = false,
                    minHeightDp = 150,
                )

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium.copy(color = AppColors.Danger),
                    )
                }

                Button(
                    onClick = {
                        if (name.trim().isEmpty()) {
                            validationError = Strings.emptyNameError
                        } else {
                            controller.savePersona(
                                existingId = existing?.id,
                                name = name,
                                description = description,
                                pickedPhotoSource = pickedPhotoSource,
                                removeExistingPhoto = removeExistingPhoto,
                                activateAfterSave = true,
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
            title = { Text(Strings.deletePersona, color = AppColors.TextPrimary) },
            text = { Text(Strings.confirmDelete, color = AppColors.TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        controller.deletePersona(existing.id)
                        controller.navigateBack()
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
