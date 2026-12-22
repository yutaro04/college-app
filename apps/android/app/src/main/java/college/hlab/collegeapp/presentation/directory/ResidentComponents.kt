package college.hlab.collegeapp.presentation.directory

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import college.hlab.collegeapp.domain.ResidentAttribute
import college.hlab.collegeapp.domain.ResidentRef
import college.hlab.collegeapp.presentation.shared.TagChip
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.colorFromHex

/** 顔写真（avatarUrl）があればそれを、無ければイニシャル入りの丸アイコンを出す */
@Composable
fun ResidentAvatar(id: String, name: String, avatarUrl: String? = null, size: Dp = 44.dp) {
    // 写真がない人は一段上の面に頭文字（/DESIGN.md）
    val initials = @Composable {
        Box(
            Modifier.size(size).clip(CircleShape).background(DS.raised),
            contentAlignment = Alignment.Center,
        ) {
            Text(name.take(1), fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.SemiBold, color = DS.textSecondary)
        }
    }
    if (avatarUrl.isNullOrEmpty()) {
        initials()
    } else {
        SubcomposeAsyncImage(
            model = avatarUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape),
            loading = { initials() },
            error = { initials() },
        )
    }
}

@Composable
fun ResidentRef.Avatar(size: Dp) = ResidentAvatar(id, displayName, avatarUrl, size)

/** 属性カテゴリごとの色とアイコン */
object CategoryStyle {
    fun color(key: String): Color = when (key) {
        "hobby" -> colorFromHex("#F59E0B")!!
        "interest" -> colorFromHex("#8B5CF6")!!
        "specialty" -> colorFromHex("#3B82F6")!!
        "university" -> colorFromHex("#10B981")!!
        "company" -> colorFromHex("#64748B")!!
        else -> Theme.primary
    }

    fun icon(key: String): ImageVector = when (key) {
        "hobby" -> Icons.Outlined.FavoriteBorder
        "interest" -> Icons.Outlined.AutoAwesome
        "specialty" -> Icons.Outlined.Lightbulb
        "university" -> Icons.Outlined.AccountBalance
        "company" -> Icons.Outlined.Work
        else -> @Suppress("DEPRECATION") Icons.Outlined.Label
    }
}

/** 属性タグのチップ */
@Composable
fun AttributeChip(
    attribute: ResidentAttribute,
    highlighted: Boolean = false,
    removable: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // 色分けはせず、一段上の面のチップにする。共通のタグ（highlighted）は文字色の塗り（/DESIGN.md）
    TagChip(
        attribute.value,
        selected = highlighted,
        leading = CategoryStyle.icon(attribute.categoryKey),
        trailing = if (removable) Icons.Default.Close else null,
        modifier = modifier,
    )
}
