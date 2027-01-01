package com.mycharacter.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mycharacter.app.model.CharacterProfile
import com.mycharacter.app.model.ModelLoadState
import com.mycharacter.app.resources.Res
import com.mycharacter.app.resources.app_logo
import com.mycharacter.app.ui.AppController
import com.mycharacter.app.ui.components.AppIcons
import com.mycharacter.app.ui.components.AvatarView
import com.mycharacter.app.ui.strings.Strings
import com.mycharacter.app.ui.strings.detectTextDirection
import com.mycharacter.app.ui.theme.AppColors
import org.jetbrains.compose.resources.painterResource

@Composable
fun HomeScreen(controller: AppController) {
    val settings by controller.settings.collectAsState()
    val personas by controller.personas.collectAsState()
    val characters by controller.characters.collectAsState()
    val allChats by controller.allChats.collectAsState()
    val loadState by controller.modelLoadState.collectAsState()

    val activePersona = remember(personas, settings.activePersonaId) {
        controller.activePersonaForChat(null)
    }
    var searchQuery by remember { mutableStateOf("") }

    val filteredCharacters = remember(characters, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) characters
        else characters.filter {
            it.name.lowercase().contains(q) || it.description.lowercase().contains(q)
        }
    }

    Scaffold(
        containerColor = AppColors.BgRoot,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FloatingActionButton(
                    onClick = { controller.openPersonasList() },
                    containerColor = AppColors.BgCard,
                    contentColor = AppColors.TextPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(16.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AvatarView(
                            name = activePersona.name.ifBlank { "You" },
                            avatarPath = activePersona.avatarPath,
                            size = 24.dp,
                            accentHex = activePersona.accentColorHex,
                        )
                        Text(
                            text = Strings.myPersonas,
                            style = MaterialTheme.typography.labelLarge.copy(color = AppColors.TextPrimary),
                        )
                    }
                }

                FloatingActionButton(
                    onClick = { controller.openNewCharacterEditor() },
                    containerColor = AppColors.Accent,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(AppIcons.Add, contentDescription = Strings.newCharacter, modifier = Modifier.size(20.dp))
                        Text(Strings.newCharacter, style = MaterialTheme.typography.labelLarge.copy(color = Color.White))
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Image(
                            painter = painterResource(Res.drawable.app_logo),
                            contentDescription = Strings.appName,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp)),
                        )
                        Text(
                            text = Strings.appName,
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(AppColors.AccentSoft)
                                .border(1.dp, AppColors.Accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                .clickable { controller.openModelSetup() }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            val badgeText = when (val s = loadState) {
                                is ModelLoadState.Loading -> "${(s.progress * 100).toInt()}%"
                                is ModelLoadState.Ready -> Strings.offlineBadge
                                is ModelLoadState.Failed -> "Model Error"
                                is ModelLoadState.Unloaded -> Strings.offlineBadge
                            }
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (loadState is ModelLoadState.Failed) AppColors.Danger else AppColors.AccentBright,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Settings chip in top-right (replaces Persona chip slot; Personas moved above New Character)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(AppColors.BgCard)
                            .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(20.dp))
                            .clickable { controller.openSettings() }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = AppIcons.Settings,
                            contentDescription = Strings.settings,
                            tint = AppColors.TextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = Strings.settings,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = AppColors.TextPrimary,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AppColors.BgInput)
                    .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Search, contentDescription = null, tint = AppColors.TextMuted, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = Strings.searchPlaceholder,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = AppColors.TextMuted,
                            ),
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        cursorBrush = SolidColor(AppColors.AccentBright),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = AppColors.TextPrimary,
                            textDirection = detectTextDirection(searchQuery),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = null,
                        tint = AppColors.TextMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { searchQuery = "" },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            if (filteredCharacters.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(AppIcons.Sparkle, contentDescription = null, tint = AppColors.AccentBright, modifier = Modifier.size(38.dp))
                        Text(
                            text = Strings.noCharactersTitle,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = Strings.noCharactersSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 270.dp),
                    contentPadding = PaddingValues(bottom = 150.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(filteredCharacters, key = { it.id }) { character ->
                        val chatCount = allChats.count { it.characterId == character.id }
                        CharacterCard(
                            character = character,
                            chatCount = chatCount,
                            onClick = { controller.openCharacterChat(character.id) },
                            onEdit = { controller.openEditCharacterEditor(character.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterCard(
    character: CharacterProfile,
    chatCount: Int,
    onClick: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.BgCard)
            .border(1.dp, AppColors.BorderSubtle, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarView(
            name = character.name,
            avatarPath = character.avatarPath,
            size = 56.dp,
            accentHex = character.accentColorHex,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = character.name,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = AppColors.TextPrimary,
                    textDirection = detectTextDirection(character.name),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = character.description.ifBlank { character.firstMessage },
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp,
                    textDirection = detectTextDirection(character.description.ifBlank { character.firstMessage }),
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (chatCount > 0) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = Strings.chatsCountLabel(chatCount),
                    style = MaterialTheme.typography.labelSmall.copy(color = AppColors.AccentBright),
                )
            }
        }
        IconButton(onClick = onEdit) {
            Icon(
                imageVector = AppIcons.Edit,
                contentDescription = Strings.editCharacter,
                tint = AppColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
