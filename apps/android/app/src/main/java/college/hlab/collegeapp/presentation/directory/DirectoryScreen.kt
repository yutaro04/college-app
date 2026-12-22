package college.hlab.collegeapp.presentation.directory

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.application.DirectoryStore
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.domain.Resident
import college.hlab.collegeapp.domain.ResidentAttribute
import college.hlab.collegeapp.domain.ResidentMatch
import college.hlab.collegeapp.presentation.shared.ErrorRetryView
import college.hlab.collegeapp.presentation.shared.LoadingView
import college.hlab.collegeapp.presentation.shared.LocalNavigator
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import college.hlab.collegeapp.presentation.shared.EmptyState
import college.hlab.collegeapp.presentation.shared.SectionHeader
import college.hlab.collegeapp.presentation.shared.pressable
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import kotlinx.coroutines.launch

/**
 * 交流タブの「図鑑」。居住者一覧・タグ絞り込み・共通点の多い人（マッチング）。
 * おすすめ店・誘っては交流タブの別のセグメント（CommunityBoardViews.kt）
 */
@Composable
fun DirectoryPeopleView() {
    val auth = AuthStore.shared
    val store = LocalStores.current.directory
    val scope = rememberCoroutineScope()

    LaunchedEffect(auth.session?.user?.id) {
        if (auth.isSignedIn) store.load()
    }

    Column(Modifier.fillMaxSize()) {
        SearchField(store)
        when {
            store.loading -> LoadingView()
            store.error != null && store.residents.isEmpty() ->
                ErrorRetryView(store.error ?: "") { scope.launch { store.load() } }
            else -> PeopleContent(store)
        }
    }
}

/** 交流タブの「図鑑」のときだけ上部バーに出す、タグで絞り込むボタン */
@Composable
fun DirectoryFilterButton() {
    val store = LocalStores.current.directory
    var showingFilter by remember { mutableStateOf(false) }
    IconButton(onClick = { showingFilter = true }) {
        Icon(
            if (store.selectedAttributes.isEmpty()) Icons.Outlined.FilterAlt else Icons.Filled.FilterAlt,
            contentDescription = "タグで絞り込み",
            tint = DS.text,
            modifier = Modifier.size(24.dp),
        )
    }
    if (showingFilter) {
        AttributeFilterSheet(store) { showingFilter = false }
    }
}

/** 名前・タグで検索（iOS の .searchable） */
@Composable
private fun SearchField(store: DirectoryStore) {
    val scope = rememberCoroutineScope()
    college.hlab.collegeapp.presentation.shared.SearchField(
        value = store.query,
        onValueChange = {
            store.query = it
            // クリアで空になったときは全件に戻す
            if (it.isEmpty()) scope.launch { runCatching { store.search() } }
        },
        placeholder = "名前・タグで検索",
        onSearch = { scope.launch { runCatching { store.search() } } },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PeopleContent(store: DirectoryStore) {
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    val myAttributes = store.me?.attributes?.toSet() ?: emptySet()

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                store.load()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (store.selectedAttributes.isNotEmpty()) {
                item { SelectedFilters(store) }
            } else if (store.query.isEmpty() && store.matches.isNotEmpty()) {
                item { MatchesSection(store.matches) { navigator.push { ResidentDetailView(it) } } }
            }

            item {
                SectionHeader(if (store.selectedAttributes.isEmpty() && store.query.isEmpty()) "みんな" else "検索結果") {
                    Text("${store.residents.size}人", fontSize = 12.sp, color = DS.textMuted)
                }
            }

            if (store.residents.isEmpty()) {
                item { EmptyState(Icons.Outlined.PersonSearch, "該当する人がいません") }
            } else {
                items(store.residents, key = { it.id }) { resident ->
                    ResidentRow(
                        resident = resident,
                        myAttributes = myAttributes,
                        isMe = resident.id == store.me?.id,
                        onClick = { navigator.push { ResidentDetailView(resident.id) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun MatchesSection(matches: List<ResidentMatch>, onOpen: (String) -> Unit) {
    Column {
        SectionHeader("共通点が多い人")
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(matches, key = { it.id }) { match -> MatchCard(match) { onOpen(match.resident.id) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedFilters(store: DirectoryStore) {
    val scope = rememberCoroutineScope()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("タグで絞り込み中（いずれかに一致）", fontSize = 13.sp, color = DS.textSecondary, modifier = Modifier.weight(1f))
            Text(
                "クリア",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = DS.text,
                modifier = Modifier.clickable { scope.launch { store.clearFilters() } },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            store.selectedAttributes.forEach { attribute ->
                AttributeChip(
                    attribute,
                    highlighted = true,
                    removable = true,
                    modifier = Modifier.clickable { scope.launch { store.toggleFilter(attribute) } },
                )
            }
        }
    }
}

/** 一覧の 1 行（アバター 56、名前、所属かタグ 1 行） */
@Composable
private fun ResidentRow(resident: Resident, myAttributes: Set<ResidentAttribute>, isMe: Boolean, onClick: () -> Unit) {
    val shared = if (isMe) 0 else resident.attributes.count { it in myAttributes }
    val line = resident.affiliation
        ?: resident.bio?.takeIf { it.isNotBlank() }
        ?: resident.attributes.take(4).joinToString("・") { it.value }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ResidentAvatar(resident.id, resident.displayName, resident.avatarUrl, 56.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(resident.displayName, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (isMe) Text("あなた", fontSize = 12.sp, color = DS.textMuted)
            }
            if (line.isNotEmpty()) Text(line, fontSize = 13.sp, color = DS.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (shared > 0) Text("共通のタグ $shared", fontSize = 12.sp, color = DS.textMuted)
        }
    }
}

/** 「共通点が多い人」の縦長カード（アバター 64、名前、共通のタグ数） */
@Composable
private fun MatchCard(match: ResidentMatch, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(0.5.dp, DS.hairline, RoundedCornerShape(12.dp))
            .pressable(onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ResidentAvatar(match.resident.id, match.resident.displayName, match.resident.avatarUrl, 64.dp)
        Spacer(Modifier.height(4.dp))
        Text(
            match.resident.displayName,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = DS.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text("共通のタグ ${match.sharedAttributes.size}", fontSize = 12.sp, color = DS.textSecondary)
        Text(
            match.sharedAttributes.take(2).joinToString("・") { it.value },
            fontSize = 12.sp,
            color = DS.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** カテゴリ別に、図鑑に登場するタグを選んで絞り込むシート */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AttributeFilterSheet(store: DirectoryStore, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf<List<ResidentAttribute>>(emptyList()) }
    LaunchedEffect(Unit) { all = store.suggestAttributes(categoryKey = null, q = "") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(), containerColor = DS.background) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { scope.launch { store.clearFilters() } },
                enabled = store.selectedAttributes.isNotEmpty(),
            ) { Text("クリア", fontSize = 15.sp, color = DS.text) }
            Text(
                "タグで絞り込み",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) { Text("完了", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DS.accent) }
        }
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            store.categories.forEach { category ->
                val tags = all.filter { it.categoryKey == category.key }
                if (tags.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryLabel(category.key, category.label, fontSize = 13)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            tags.forEach { tag ->
                                AttributeChip(
                                    tag,
                                    highlighted = tag in store.selectedAttributes,
                                    modifier = Modifier.clickable { scope.launch { store.toggleFilter(tag) } },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** カテゴリのアイコン + 名前（iOS の Label(category.label, systemImage:)） */
@Composable
internal fun CategoryLabel(key: String, label: String, fontSize: Int = 13) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(CategoryStyle.icon(key), contentDescription = null, tint = DS.textSecondary, modifier = Modifier.size(16.dp))
        Text(label, fontSize = maxOf(fontSize, 13).sp, fontWeight = FontWeight.SemiBold, color = DS.textSecondary)
    }
}
