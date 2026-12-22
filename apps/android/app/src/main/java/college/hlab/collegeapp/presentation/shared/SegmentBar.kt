package college.hlab.collegeapp.presentation.shared

import androidx.compose.runtime.Composable
import college.hlab.collegeapp.infrastructure.config.LaunchArgs

/** タブ内の画面切り替え（ひま / 交流 / ランドリー / 日記タブの上部）に使う選択肢。enum に実装する */
interface SegmentOption {
    val label: String
}

/** 起動時の extra `-e InitialSegment likes` などで最初に開くセグメントを指定できる（スクリーンショット確認用） */
inline fun <reified T> initialSegment(fallback: T): T where T : Enum<T>, T : SegmentOption =
    LaunchArgs.string("InitialSegment")?.let { key -> enumValues<T>().firstOrNull { it.name == key } } ?: fallback

/** 旧名。中身は `UnderlineTabs`（文字のタブ＋下線）。新しいコードは UnderlineTabs を使う */
@Composable
fun <T : SegmentOption> SegmentBar(
    options: List<T>,
    selection: T,
    onSelect: (T) -> Unit,
    badge: (T) -> Int = { 0 },
) = UnderlineTabs(options, selection, onSelect, badge)
