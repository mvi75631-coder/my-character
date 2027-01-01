package com.mycharacter.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mycharacter.app.storage.PlatformBridge
import com.mycharacter.app.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object AvatarBitmapCache {
    private const val MAX_ENTRIES = 48
    private val map = LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true)

    @Synchronized
    fun getCached(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        return map[path]
    }

    fun loadOffThread(path: String?): ImageBitmap? {
        if (path.isNullOrBlank()) return null
        getCached(path)?.let { return it }
        val bytes = PlatformBridge.readFileBytes(path) ?: return null
        val bmp = PlatformBridge.decodeImageBitmap(bytes) ?: return null
        synchronized(this) {
            if (map.size >= MAX_ENTRIES) {
                val eldest = map.keys.firstOrNull()
                if (eldest != null) map.remove(eldest)
            }
            map[path] = bmp
        }
        return bmp
    }

    @Synchronized
    fun invalidate(path: String?) {
        if (path != null) map.remove(path)
    }
}

fun invalidateAvatarCache(path: String?) {
    AvatarBitmapCache.invalidate(path)
}

@Composable
fun AvatarView(
    name: String,
    avatarPath: String?,
    size: Dp,
    accentHex: Long = 0xFF6C7BFF,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(avatarPath) { mutableStateOf(AvatarBitmapCache.getCached(avatarPath)) }
    LaunchedEffect(avatarPath) {
        if (!avatarPath.isNullOrBlank() && bitmap == null) {
            bitmap = withContext(Dispatchers.IO) { AvatarBitmapCache.loadOffThread(avatarPath) }
        }
    }
    val initial = remember(name) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) "?" else trimmed.first().uppercaseChar().toString()
    }
    val baseColor = Color(accentHex)
    val fontSizeSp = (size.value * 0.42f).coerceIn(11f, 36f).sp

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        baseColor.copy(alpha = 0.85f),
                        Color(0xFF28304A),
                    ),
                ),
            )
            .border(1.dp, AppColors.BorderSubtle.copy(alpha = 0.8f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val loadedBitmap = bitmap
        if (loadedBitmap != null) {
            Image(
                bitmap = loadedBitmap,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = fontSizeSp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                ),
            )
        }
    }
}
