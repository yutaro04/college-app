package college.hlab.collegeapp.presentation.shared

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.presentation.theme.Theme

/**
 * iOS の NavigationStack + NavigationLink に相当する、画面の積み重ね。
 * 画面からは `LocalNavigator.current.push { ResidentDetailView(resident) }` で次の画面を出し、
 * 戻るボタン（`AppTopBar` の ← と端末の戻る操作）で 1 つ戻る。
 *
 * 積んだ画面の `rememberSaveable` の状態は、上に別の画面を積んでも保たれる（`remember` は保たれない）
 */
class Navigator {
    internal class Entry(val key: Int, val content: @Composable () -> Unit)

    internal val stack = mutableStateListOf<Entry>()
    private var nextKey = 1

    val canPop: Boolean get() = stack.isNotEmpty()

    fun push(content: @Composable () -> Unit) {
        stack.add(Entry(nextKey++, content))
    }

    /** 戻って消えた画面。NavStack がその保存状態を捨てる */
    internal val removed = mutableListOf<Int>()

    fun pop() {
        if (stack.isNotEmpty()) removed += stack.removeAt(stack.lastIndex).key
    }

    fun popToRoot() {
        removed += stack.map { it.key }
        stack.clear()
    }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("NavStack の外です") }

/** 今いる画面が積まれた画面（戻れる）か。`AppTopBar` が ← を出すかの判断に使う */
private val LocalIsPushed = staticCompositionLocalOf { false }

/** 今いる画面が NavStack で積まれた画面か（`ScreenTopBar` が ← を出すかの判断に使う） */
@Composable
fun isPushedScreen(): Boolean = LocalIsPushed.current

@Composable
fun NavStack(navigator: Navigator, root: @Composable () -> Unit) {
    val holder = rememberSaveableStateHolder()
    BackHandler(enabled = navigator.canPop) { navigator.pop() }
    val top = navigator.stack.lastOrNull()
    CompositionLocalProvider(LocalNavigator provides navigator) {
        AnimatedContent(
            targetState = top,
            transitionSpec = {
                val forward = (targetState?.key ?: 0) > (initialState?.key ?: 0)
                if (forward) {
                    slideInHorizontally { it } togetherWith slideOutHorizontally { -it / 3 }
                } else {
                    slideInHorizontally { -it / 3 } togetherWith slideOutHorizontally { it }
                }
            },
            label = "nav",
        ) { entry ->
            holder.SaveableStateProvider(entry?.key ?: 0) {
                CompositionLocalProvider(LocalIsPushed provides (entry != null)) {
                    if (entry == null) root() else entry.content()
                }
            }
        }
    }
    // 戻って消えた画面の保存状態を捨てる
    SideEffect {
        navigator.removed.forEach { holder.removeState(it) }
        navigator.removed.clear()
    }
}

/**
 * 画面上部のバー（iOS の navigationTitle + toolbar）。積まれた画面なら ← を出す。
 * `onBack` を渡すと ← の動きを差し替えられる（シートを閉じるときなど）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val pushed = LocalIsPushed.current
    val navigator = runCatching { LocalNavigator.current }.getOrNull()
    TopAppBar(
        title = { Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            val back = onBack ?: if (pushed && navigator != null) ({ navigator.pop() }) else null
            if (back != null) {
                IconButton(onClick = back) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "戻る")
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Theme.surface,
            scrolledContainerColor = Theme.surface,
            navigationIconContentColor = Theme.primary,
            actionIconContentColor = Theme.primary,
        ),
    )
}
