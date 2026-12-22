package college.hlab.collegeapp.presentation.shared

/*
 * SNS 型デザインの共通部品（/DESIGN.md。iOS の DesignSystem.swift と同じ名前・同じ見た目）。
 * どれも `SocialTheme { }` の中で使う前提（色は `DS` から取る）。
 *
 * ScreenTopBar(title, onBack = null, actions = {})
 *   - タブの最初の画面（積まれていない・onBack なし）: 左に 28sp/600 の画面タイトル、右に線アイコンのボタン（24dp、間隔 16）。高さ 52
 *   - 積まれた画面（NavStack で push した画面）か onBack を渡したとき: ← ＋ 17sp/600 の小さなバー
 *   - actions には TopBarIcon(icon, "説明") { … } を並べる
 *
 * UnderlineTabs(options, selection, onSelect, badge = { 0 })
 *   - 文字のタブ＋下線（Instagram のプロフィールのタブ）。options は SegmentOption の列（enum の entries）
 *   - 3 つまでは等幅、4 つ以上は横スクロール（選んだタブが見えるようにスクロールする）
 *   - badge(option) が 1 以上なら文字の右にクリムゾンの丸＋数字
 *   - 下に細線が付く。ScreenTopBar の直下に置く
 */

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.composed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.presentation.theme.DS

// MARK: - 文字の大きさ（/DESIGN.md の 6 段）

object DSType {
    val screenTitle = 28.sp
    val section = 17.sp
    val name = 15.sp
    val body = 15.sp
    val caption = 13.sp
    val meta = 12.sp
}

// MARK: - 押したら少し縮む

/** 押したら 0.97 に縮む（150ms）。clickable と同じ引数 */
fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(150), label = "press")
    this
        .scale(scale)
        .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
}

// MARK: - 上部バー

@Composable
fun ScreenTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val navigator = runCatching { LocalNavigator.current }.getOrNull()
    val back = onBack ?: if (navigator != null && isPushedScreen()) ({ navigator.pop() }) else null
    if (back == null) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).background(DS.background).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                fontSize = DSType.screenTitle,
                fontWeight = FontWeight.SemiBold,
                color = DS.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    } else {
        Row(
            Modifier.fillMaxWidth().height(52.dp).background(DS.background).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = back) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "戻る", tint = DS.text, modifier = Modifier.size(24.dp))
            }
            Text(
                title,
                fontSize = DSType.section,
                fontWeight = FontWeight.SemiBold,
                color = DS.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

/** 上部バーの線アイコンのボタン（24dp） */
@Composable
fun TopBarIcon(icon: ImageVector, description: String, tint: Color = DS.text, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(24.dp))
    }
}

/** 文字だけの上部バーのボタン（「保存」など） */
@Composable
fun TopBarTextButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text,
        fontSize = DSType.body,
        fontWeight = FontWeight.SemiBold,
        color = if (enabled) DS.accent else DS.textMuted,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

// MARK: - 文字のタブ＋下線

@Composable
fun <T : SegmentOption> UnderlineTabs(
    options: List<T>,
    selection: T,
    onSelect: (T) -> Unit,
    badge: (T) -> Int = { 0 },
) {
    Column(Modifier.fillMaxWidth().background(DS.background)) {
        if (options.size <= 3) {
            Row(Modifier.fillMaxWidth()) {
                options.forEach { option ->
                    UnderlineTab(option.label, option == selection, badge(option), Modifier.weight(1f)) { onSelect(option) }
                }
            }
        } else {
            val listState = rememberLazyListState()
            LaunchedEffect(selection) {
                val index = options.indexOf(selection)
                val info = listState.layoutInfo
                val fully = info.visibleItemsInfo.any { it.index == index && it.offset >= 0 && it.offset + it.size <= info.viewportEndOffset }
                if (index >= 0 && !fully) listState.animateScrollToItem(index)
            }
            LazyRow(state = listState, contentPadding = PaddingValues(horizontal = 8.dp)) {
                itemsIndexed(options) { _, option ->
                    UnderlineTab(option.label, option == selection, badge(option), Modifier.padding(horizontal = 8.dp).width(IntrinsicSize.Max)) { onSelect(option) }
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = DS.hairline)
    }
}

@Composable
private fun UnderlineTab(label: String, selected: Boolean, count: Int, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.height(44.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                fontSize = DSType.body,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) DS.text else DS.textSecondary,
                maxLines = 1,
            )
            if (count > 0) {
                Spacer(Modifier.width(6.dp))
                CountBadge(count)
            }
        }
        // 下線は文字の幅（等幅のときはタブの幅）
        Box(Modifier.fillMaxWidth().height(2.dp).background(if (selected) DS.text else Color.Transparent))
    }
}

/** クリムゾンの丸＋数字（未読・申請の件数） */
@Composable
fun CountBadge(count: Int) {
    Box(
        Modifier.defaultMinSize(minWidth = 18.dp, minHeight = 18.dp).clip(CircleShape).background(DS.accent).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 99) "99+" else "$count", fontSize = DSType.meta, fontWeight = FontWeight.SemiBold, color = Color.White, lineHeight = 14.sp)
    }
}

// MARK: - しるし（いまの丸）

/** 「いま」を表すクリムゾンの小さな丸（8dp）。ひま中・使用中・未読にだけ使う */
@Composable
fun LiveDot(modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CircleShape).background(DS.accent))
}

// MARK: - ストーリー列

/**
 * ストーリーの輪のついたアバター（64dp。2dp のクリムゾンの輪、2dp の隙間）＋下に名前。
 * `ring = false` で輪なし（自分の「ひまを出す」）。`plus = true` で右下に＋の小さな丸
 */
@Composable
fun StoryAvatar(
    name: String,
    ring: Boolean,
    plus: Boolean = false,
    onClick: () -> Unit,
    avatar: @Composable (Dp) -> Unit,
) {
    Column(
        Modifier.width(72.dp).pressable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(72.dp)) {
            Box(
                Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .then(if (ring) Modifier.border(BorderStroke(2.dp, DS.accent), CircleShape) else Modifier),
                contentAlignment = Alignment.Center,
            ) { avatar(64.dp) }
            if (plus) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = (-2).dp, y = (-2).dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(DS.background)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(DS.accent),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp)) }
            }
        }
        Text(name, fontSize = DSType.meta, color = DS.text, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

// MARK: - 投稿の行

/**
 * Threads 風の投稿の行。左にアバター 40、右に「名前 ・ 時刻」、本文、操作の行。下に細線。
 * カードにしない
 */
@Composable
fun PostRow(
    name: String,
    meta: String?,
    avatar: @Composable (Dp) -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            avatar(40.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, fontSize = DSType.name, fontWeight = FontWeight.SemiBold, color = DS.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (!meta.isNullOrEmpty()) {
                        Text("  ·  $meta", fontSize = DSType.meta, color = DS.textMuted, maxLines = 1)
                    }
                    Spacer(Modifier.weight(1f))
                    trailing?.invoke()
                }
                content()
            }
        }
        Hairline(Modifier.padding(start = 68.dp))
    }
}

/** 投稿の行の本文（15/400） */
@Composable
fun PostBody(text: String, maxLines: Int = Int.MAX_VALUE) {
    if (text.isNotEmpty()) Text(text, fontSize = DSType.body, color = DS.text, lineHeight = 22.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** 投稿の行の補足（13/400 副） */
@Composable
fun PostCaption(text: String, color: Color = DS.textSecondary, maxLines: Int = Int.MAX_VALUE) {
    if (text.isNotEmpty()) Text(text, fontSize = DSType.caption, color = color, lineHeight = 18.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** 投稿の行の操作アイコン（線 22dp） */
@Composable
fun PostAction(icon: ImageVector, description: String, tint: Color = DS.text, label: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(22.dp))
        if (label != null) Text(label, fontSize = DSType.caption, color = DS.textSecondary)
    }
}

/** 細線（文字色の 10%） */
@Composable
fun Hairline(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier, thickness = 0.5.dp, color = DS.hairline)
}

/** セクション見出し（17/600）。右に「すべて見る」などを置ける */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = DSType.section, fontWeight = FontWeight.SemiBold, color = DS.text, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

// MARK: - 検索欄・チップ

@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(10.dp)).background(DS.raised).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = DS.textSecondary, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, fontSize = DSType.body, color = DS.textMuted, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(fontSize = DSType.body, color = DS.text),
                cursorBrush = SolidColor(DS.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "消す",
                tint = DS.textSecondary,
                modifier = Modifier.size(18.dp).clip(CircleShape).clickable { onValueChange(""); onSearch() },
            )
        }
    }
}

/** タグのチップ（一段上の面・角 8・13/400・高さ 28）。選んだら文字色の塗り */
@Composable
fun TagChip(
    text: String,
    selected: Boolean = false,
    leading: ImageVector? = null,
    trailing: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val fg = if (selected) DS.background else DS.text
    Row(
        modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) DS.text else DS.raised)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (leading != null) Icon(leading, contentDescription = null, tint = if (selected) fg else DS.textSecondary, modifier = Modifier.size(14.dp))
        Text(text, fontSize = DSType.caption, color = fg, maxLines = 1)
        if (trailing != null) Icon(trailing, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
    }
}

// MARK: - 空の状態

@Composable
fun EmptyState(icon: ImageVector, text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = DS.textMuted, modifier = Modifier.size(32.dp))
        Text(text, fontSize = DSType.body, color = DS.textSecondary, textAlign = TextAlign.Center, lineHeight = 22.sp)
        action?.invoke()
    }
}

/** 重なった小さなアバター（参加者など）。最大 5 人 */
@Composable
fun AvatarStack(count: Int, size: Dp = 24.dp, avatar: @Composable (index: Int, size: Dp) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(-(size / 3))) {
        repeat(minOf(count, 5)) { i ->
            Box(Modifier.size(size + 4.dp).clip(CircleShape).background(DS.background).padding(2.dp)) { avatar(i, size) }
        }
    }
}

/** 影のない平らな囲み（細線の枠・角丸 12）。カレンダーの `cardStyle` の代わりに SNS 型の画面で使う */
fun Modifier.dsCard(padding: androidx.compose.ui.unit.Dp = 16.dp): Modifier = composed {
    this
        .fillMaxWidth()
        .border(0.5.dp, DS.hairline, RoundedCornerShape(12.dp))
        .padding(padding)
}
