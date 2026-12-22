package college.hlab.collegeapp.presentation.diary

import college.hlab.collegeapp.presentation.theme.DS

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import college.hlab.collegeapp.domain.ResidentRef

/**
 * 日記の画面で使う色と部品（DESIGN.md の「色」「文字」「部品」）。
 * 共通の部品（presentation/shared）が DESIGN.md に合わせて揃ったら、そちらに置き換える
 */
internal object Diary {
    // 色は共通の DS（presentation/theme/DesignSystem.kt）をそのまま使う（ほかのタブとずれないように）
    val background: Color @Composable get() = DS.background
    /** 一段上の面（入力欄・二次ボタン・空のマス） */
    val raised: Color @Composable get() = DS.raised
    val textPrimary: Color @Composable get() = DS.text
    val textSecondary: Color @Composable get() = DS.textSecondary
    val textMuted: Color @Composable get() = DS.textMuted
    val hairline: Color @Composable get() = DS.hairline
    /** アクセント（主ボタン・いまの丸・未読） */
    val accent: Color @Composable get() = DS.accent
    /** カメラの赤（黒い画面の上なので常にダーク側） */
    val cameraAccent = Color(0xFFE0324F)
}

/** 押したら 0.97 に縮む（150ms） */
@Composable
internal fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(150), label = "press")
    return this.scale(scale).clickable(source, indication = null, enabled = enabled, onClick = onClick)
}

/** 主ボタン（アクセントの塗り・白文字・高さ 44・角 10） */
@Composable
internal fun DiaryPrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    DiaryButton(text, icon, enabled, busy, Diary.accent, Color.White, modifier, onClick)
}

/** 二次ボタン（一段上の面・文字（主）） */
@Composable
internal fun DiarySecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DiaryButton(text, icon, enabled, false, Diary.raised, Diary.textPrimary, modifier, onClick)
}

@Composable
private fun DiaryButton(
    text: String,
    icon: ImageVector?,
    enabled: Boolean,
    busy: Boolean,
    container: Color,
    content: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(10.dp)
    // 幅を指定されなければ全幅（Row の中で weight を渡したときはそれに従う）
    Row(
        (if (modifier == Modifier) Modifier.fillMaxWidth() else modifier)
            .height(44.dp)
            .clip(shape)
            .background(if (enabled) container else container.copy(alpha = 0.4f), shape)
            .pressable(enabled && !busy, onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (enabled) content else content.copy(alpha = 0.6f)
        if (busy) {
            CircularProgressIndicator(color = tint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 丸いアバター。写真がない人は一段上の面に頭文字 */
@Composable
internal fun DiaryAvatar(person: ResidentRef, size: Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(Color(0xFF262626)), contentAlignment = Alignment.Center) {
        Text(
            person.displayName.take(1),
            fontSize = (size.value * 0.4f).sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFA8A8A8),
        )
        if (!person.avatarUrl.isNullOrEmpty()) {
            AsyncImage(person.avatarUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
        }
    }
}
