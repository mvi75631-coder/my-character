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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mycharacter.app.ui.AppController
import com.mycharacter.app.ui.components.AppIcons
import com.mycharacter.app.ui.components.AvatarView
import com.mycharacter.app.ui.strings.Strings
import com.mycharacter.app.ui.strings.detectTextDirection
import com.mycharacter.app.ui.theme.AppColors

@Composable
fun PersonasScreen(controller: AppController) {
    val settings by controller.settings.collectAsState()
    val personas by controller.personas.collectAsState()

    Scaffold(
        containerColor = AppColors.BgRoot,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { controller.openNewPersonaEditor() },
                containerColor = AppColors.Accent,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(AppIcons.Add, contentDescription = Strings.newPersona, modifier = Modifier.size(20.dp))
                    Text(Strings.newPersona, style = MaterialTheme.typography.labelLarge.copy(color = Color.White))
                }
            }
        },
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
                Text(Strings.personasTitle, style = MaterialTheme.typography.titleLarge)
            }

            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize(),
            ) {
                item {
                    Text(
                        text = Strings.personaSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }

                items(personas, key = { it.id }) { persona ->
                    val isActive = persona.id == settings.activePersonaId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isActive) AppColors.AccentSoft else AppColors.BgCard)
                            .border(
                                1.dp,
                                if (isActive) AppColors.Accent else AppColors.BorderSubtle,
                                RoundedCornerShape(16.dp),
                            )
                            .clickable { controller.setActivePersona(persona.id) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarView(
                            name = persona.name,
                            avatarPath = persona.avatarPath,
                            size = 52.dp,
                            accentHex = persona.accentColorHex,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = persona.name,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        textDirection = detectTextDirection(persona.name),
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isActive) {
                                    Text(
                                        text = Strings.activePersonaBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = AppColors.AccentBright,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(AppColors.Accent.copy(alpha = 0.2f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            if (persona.description.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = persona.description,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDirection = detectTextDirection(persona.description),
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(onClick = { controller.openEditPersonaEditor(persona.id) }) {
                            Icon(
                                imageVector = AppIcons.Edit,
                                contentDescription = Strings.editPersona,
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
