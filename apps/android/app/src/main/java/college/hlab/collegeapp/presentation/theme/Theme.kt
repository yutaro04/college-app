package college.hlab.collegeapp.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Web 版 globals.css のカラートークン（iOS の `Theme` と同じ） */
object Theme {
    /** --color-primary: #CB1B3B */
    val primary = Color(0xFFCB1B3B)
    /** --color-primary-light: #f0d0d7 */
    val primaryLight = Color(0xFFF0D0D7)

    /** 画面の背景（iOS の systemGroupedBackground） */
    val surface: Color @Composable get() = MaterialTheme.colorScheme.background
    /** カード背景（Web 版の bg-white 相当） */
    val card: Color @Composable get() = MaterialTheme.colorScheme.surface

    val textPrimary: Color @Composable get() = MaterialTheme.colorScheme.onSurface
    val textSecondary: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val textTertiary: Color @Composable get() = MaterialTheme.colorScheme.outline
    /** 区切り線 */
    val separator: Color @Composable get() = MaterialTheme.colorScheme.outlineVariant

    val cardCornerRadius: Dp = 16.dp
    val cardShape = RoundedCornerShape(16.dp)
}

private val LightColors = lightColorScheme(
    primary = Theme.primary,
    onPrimary = Color.White,
    primaryContainer = Theme.primaryLight,
    onPrimaryContainer = Color(0xFF5A0A1A),
    background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF000000),
    surface = Color.White,
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFEFEFF4),
    onSurfaceVariant = Color(0x993C3C43),
    surfaceContainer = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color.White,
    outline = Color(0x4D3C3C43),
    outlineVariant = Color(0x1F3C3C43),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE5486A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5A0A1A),
    onPrimaryContainer = Theme.primaryLight,
    background = Color(0xFF000000),
    onBackground = Color.White,
    surface = Color(0xFF1C1C1E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0x99EBEBF5),
    surfaceContainer = Color(0xFF1C1C1E),
    surfaceContainerLow = Color(0xFF1C1C1E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    outline = Color(0x4DEBEBF5),
    outlineVariant = Color(0x33EBEBF5),
)

@Composable
fun CollegeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}

/** Web 版の `bg-white rounded-2xl shadow-[0_1px_3px_rgba(0,0,0,0.06)]` 相当（iOS の `.cardStyle()`） */
fun Modifier.cardStyle(padding: Dp = 16.dp): Modifier = composed {
    this
        .fillMaxWidth()
        .shadow(1.dp, Theme.cardShape, clip = false, ambientColor = Color.Black.copy(alpha = 0.06f), spotColor = Color.Black.copy(alpha = 0.06f))
        .background(Theme.card, Theme.cardShape)
        .padding(padding)
}

/** `#RRGGBB` 形式の文字列から Color を作る（イベントの color カラム用） */
fun colorFromHex(hex: String): Color? {
    val s = hex.trim().removePrefix("#")
    if (s.length != 6) return null
    val value = s.toLongOrNull(16) ?: return null
    return Color(0xFF000000 or value)
}
