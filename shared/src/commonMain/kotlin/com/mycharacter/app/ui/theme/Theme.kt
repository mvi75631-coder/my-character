package com.mycharacter.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mycharacter.app.resources.Res
import com.mycharacter.app.resources.Vazirmatn_Bold
import com.mycharacter.app.resources.Vazirmatn_Medium
import com.mycharacter.app.resources.Vazirmatn_Regular
import com.mycharacter.app.resources.Vazirmatn_SemiBold
import org.jetbrains.compose.resources.Font

object AppColors {
    val BgRoot = Color(0xFF0B0D12)
    val BgSurface = Color(0xFF131720)
    val BgCard = Color(0xFF191F2C)
    val BgCardHover = Color(0xFF202838)
    val BgInput = Color(0xFF1C2230)
    val BgCharacterBubble = Color(0xFF1D2332)
    val BgUserBubble = Color(0xFF33417A)
    val BorderSubtle = Color(0xFF283145)
    val Accent = Color(0xFF6C7BFF)
    val AccentBright = Color(0xFF8C98FF)
    val AccentSoft = Color(0x266C7BFF)
    val TextPrimary = Color(0xFFF3F5FA)
    val TextSecondary = Color(0xFF9AA4B8)
    val TextMuted = Color(0xFF68738A)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFF87171)
}

private val DarkColors = darkColorScheme(
    primary = AppColors.Accent,
    onPrimary = Color.White,
    secondary = AppColors.AccentBright,
    onSecondary = Color.White,
    background = AppColors.BgRoot,
    onBackground = AppColors.TextPrimary,
    surface = AppColors.BgSurface,
    onSurface = AppColors.TextPrimary,
    surfaceVariant = AppColors.BgCard,
    onSurfaceVariant = AppColors.TextSecondary,
    outline = AppColors.BorderSubtle,
    error = AppColors.Danger,
    onError = Color.White,
)

@Composable
fun vazirmatnFontFamily(): FontFamily = FontFamily(
    Font(Res.font.Vazirmatn_Regular, FontWeight.Normal),
    Font(Res.font.Vazirmatn_Medium, FontWeight.Medium),
    Font(Res.font.Vazirmatn_SemiBold, FontWeight.SemiBold),
    Font(Res.font.Vazirmatn_Bold, FontWeight.Bold),
)

@Composable
fun MyCharacterTheme(content: @Composable () -> Unit) {
    val font = vazirmatnFontFamily()
    val typography = remember(font) {
        Typography(
            headlineMedium = TextStyle(
                fontFamily = font,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                lineHeight = 32.sp,
                color = AppColors.TextPrimary,
            ),
            titleLarge = TextStyle(
                fontFamily = font,
                fontWeight = FontWeight.SemiBold,
                fontSize = 19.sp,
                lineHeight = 26.sp,
                color = AppColors.TextPrimary,
            ),
            titleMedium = TextStyle(
                fontFamily = font,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                color = AppColors.TextPrimary,
            ),
            bodyLarge = TextStyle(
                fontFamily = font,
                fontWeight = FontWeight.Normal,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                color = AppColors.TextPrimary,
            ),
            bodyMedium = TextStyle(
                fontFamily = font,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = AppColors.TextSecondary,
            ),
            labelLarge = TextStyle(
                fontFamily = font,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
            labelMedium = TextStyle(
                fontFamily = font,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            ),
            labelSmall = TextStyle(
                fontFamily = font,
                fontWeight = FontWeight.Normal,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = AppColors.TextMuted,
            ),
        )
    }

    MaterialTheme(
        colorScheme = DarkColors,
        typography = typography,
        content = content,
    )
}
