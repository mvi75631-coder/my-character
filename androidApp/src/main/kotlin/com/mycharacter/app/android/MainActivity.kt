package com.mycharacter.app.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.mycharacter.app.model.AppScreen
import com.mycharacter.app.storage.AndroidPlatformHost
import com.mycharacter.app.ui.MyCharacterApp
import com.mycharacter.app.ui.theme.AppColors

class MainActivity : ComponentActivity() {

    private var pendingImageCallback: ((String?) -> Unit)? = null
    private var pendingGgufCallback: ((String?) -> Unit)? = null

    private val pickMediaLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val cb = pendingImageCallback
        pendingImageCallback = null
        cb?.invoke(uri?.toString())
    }

    private val openGgufLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val cb = pendingGgufCallback
        pendingGgufCallback = null
        cb?.invoke(uri?.toString())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidPlatformHost.init(applicationContext)
        AndroidPlatformHost.registerPickers(
            onPickImage = { callback ->
                pendingImageCallback = callback
                pickMediaLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onPickGguf = { callback ->
                pendingGgufCallback = callback
                openGgufLauncher.launch(arrayOf("*/*"))
            },
        )

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#0B0D12")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0B0D12")),
        )

        setContent {
            val controller = (application as MyCharacterApplication).controller
            val currentScreen by controller.screen.collectAsState()

            BackHandler(enabled = currentScreen != AppScreen.HOME && currentScreen != AppScreen.MODEL_SETUP) {
                controller.navigateBack()
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppColors.BgRoot)
                    .systemBarsPadding(),
            ) {
                MyCharacterApp(controller = controller)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as MyCharacterApplication).controller.saveSessionSnapshotNow()
    }
}
