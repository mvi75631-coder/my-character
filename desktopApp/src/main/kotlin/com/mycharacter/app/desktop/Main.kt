package com.mycharacter.app.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.mycharacter.app.ui.AppController
import com.mycharacter.app.ui.MyCharacterApp
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Image as SkiaImage

fun main() = application {
    val controller = remember { AppController() }
    val windowState = rememberWindowState(size = DpSize(1080.dp, 760.dp))
    val iconPainter = remember {
        runCatching {
            val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("app_icon.png")
            stream?.use { BitmapPainter(SkiaImage.makeFromEncoded(it.readBytes()).toComposeImageBitmap()) }
        }.getOrNull()
    }

    Window(
        onCloseRequest = {
            controller.stopGeneration()
            runBlocking { controller.engine.unload() }
            exitApplication()
        },
        state = windowState,
        title = "My Character",
        icon = iconPainter,
    ) {
        MyCharacterApp(controller = controller)
    }
}
