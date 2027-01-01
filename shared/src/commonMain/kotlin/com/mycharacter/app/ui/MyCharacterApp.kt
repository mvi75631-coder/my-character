package com.mycharacter.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.mycharacter.app.model.AppScreen
import com.mycharacter.app.ui.screens.CharacterEditorScreen
import com.mycharacter.app.ui.screens.ChatScreen
import com.mycharacter.app.ui.screens.HomeScreen
import com.mycharacter.app.ui.screens.ModelSetupScreen
import com.mycharacter.app.ui.screens.PersonaEditorScreen
import com.mycharacter.app.ui.screens.PersonasScreen
import com.mycharacter.app.ui.screens.SettingsScreen
import com.mycharacter.app.ui.theme.AppColors
import com.mycharacter.app.ui.theme.MyCharacterTheme

@Composable
fun MyCharacterApp(
    controller: AppController = remember { AppController() },
) {
    val screen by controller.screen.collectAsState()

    MyCharacterTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = AppColors.BgRoot,
        ) {
            when (screen) {
                AppScreen.MODEL_SETUP -> ModelSetupScreen(controller)
                AppScreen.HOME -> HomeScreen(controller)
                AppScreen.CHAT -> ChatScreen(controller)
                AppScreen.CHARACTER_EDITOR -> CharacterEditorScreen(controller)
                AppScreen.PERSONAS -> PersonasScreen(controller)
                AppScreen.PERSONA_EDITOR -> PersonaEditorScreen(controller)
                AppScreen.SETTINGS -> SettingsScreen(controller)
            }
        }
    }
}
