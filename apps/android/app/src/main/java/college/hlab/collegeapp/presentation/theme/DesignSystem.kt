package college.hlab.collegeapp.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * SNS 型（Instagram / Threads 風）のデザインの色（/DESIGN.md）。iOS の `DS` と同じ値。
 * カレンダー以外の画面は `SocialTheme { }` の中で描く。その中では `Theme.surface` / `Theme.card` /
 * `Theme.textPrimary` などもこの色になるので、既存の部品もそのまま新しい配色になる。
 * カレンダー画面は対象外（`CollegeTheme` の配色のまま）
 */
object DS {
    /** アクセント（主ボタン・いまの丸・未読バッジ・選んだハートだけに使う） */
    val accent: Color
        @Composable @ReadOnlyComposable get() = if (isSystemInDarkTheme()) Color(0xFFE0324F) else Color(0xFFCB1B3B)

    val background: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
    /** 一段上の面（入力欄・チップ・二次ボタン） */
    val raised: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant
    /** 細線 */
    val hairline: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outlineVariant
    val text: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val textSecondary: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    /** 時刻・件数・メタ */
    val textMuted: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outline
}

private val SocialLight = androidx.compose.material3.lightColorScheme(
    primary = Color(0xFFCB1B3B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEFEFEF),
    onPrimaryContainer = Color(0xFF0A0A0A),
    background = Color.White,
    onBackground = Color(0xFF0A0A0A),
    surface = Color.White,
    onSurface = Color(0xFF0A0A0A),
    surfaceVariant = Color(0xFFEFEFEF),
    onSurfaceVariant = Color(0xFF737373),
    surfaceContainer = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFEFEFEF),
    outline = Color(0xFFA3A3A3),
    outlineVariant = Color(0x1A0A0A0A),
)

private val SocialDark = androidx.compose.material3.darkColorScheme(
    primary = Color(0xFFE0324F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF262626),
    onPrimaryContainer = Color(0xFFF5F5F5),
    background = Color.Black,
    onBackground = Color(0xFFF5F5F5),
    surface = Color.Black,
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF262626),
    onSurfaceVariant = Color(0xFFA8A8A8),
    surfaceContainer = Color(0xFF121212),
    surfaceContainerLow = Color(0xFF121212),
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Color(0xFF262626),
    outline = Color(0xFF737373),
    outlineVariant = Color(0x1FF5F5F5),
)

/** カレンダー以外の画面の配色（/DESIGN.md の「色」） */
@Composable
fun SocialTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) SocialDark else SocialLight, content = content)
}
