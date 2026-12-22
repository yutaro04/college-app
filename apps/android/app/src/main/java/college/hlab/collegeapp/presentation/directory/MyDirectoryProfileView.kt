package college.hlab.collegeapp.presentation.directory

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.LocalStores
import college.hlab.collegeapp.domain.AttributeCategory
import college.hlab.collegeapp.domain.Recommendation
import college.hlab.collegeapp.domain.ResidentAttribute
import college.hlab.collegeapp.infrastructure.media.AvatarImage
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.recommendations
import college.hlab.collegeapp.presentation.shared.LocalToast
import college.hlab.collegeapp.presentation.shared.ScreenTopBar
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.shared.dsCard
import kotlinx.coroutines.launch

/** 自分の図鑑プロフィール（画像・名前・自己紹介 + 属性タグ）の編集 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyDirectoryProfileView() {
    val stores = LocalStores.current
    val store = stores.directory
    val recommendations = stores.recommendations
    val wishes = stores.inviteWishes
    val toast = LocalToast.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by rememberSaveable { mutableStateOf("") }
    var savingName by remember { mutableStateOf(false) }
    var updatingAvatar by remember { mutableStateOf(false) }
    var bio by rememberSaveable { mutableStateOf("") }
    var savingBio by remember { mutableStateOf(false) }
    var addingCategory by remember { mutableStateOf<AttributeCategory?>(null) }
    var myRecommendations by remember { mutableStateOf<List<Recommendation>>(emptyList()) }
    var addingRecommendation by remember { mutableStateOf(false) }
    var addingWish by remember { mutableStateOf(false) }

    suspend fun reloadRecommendations() {
        val id = store.me?.id ?: return
        myRecommendations = runCatching { CollegeAPI.recommendations(residentId = id) }.getOrDefault(myRecommendations)
    }

    LaunchedEffect(Unit) {
        if (store.me == null) store.load()
        if (name.isEmpty()) name = store.me?.displayName ?: ""
        if (bio.isEmpty()) bio = store.me?.bio ?: ""
        wishes.load()
        reloadRecommendations()
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            updatingAvatar = true
            try {
                val image = AvatarImage.load(context, uri)
                if (image == null) {
                    toast.show("画像を読み込めませんでした")
                } else {
                    store.updateAvatar(image)
                    toast.show("プロフィール画像を変更しました")
                }
            } catch (e: Exception) {
                toast.show(e.message ?: "変更に失敗しました")
            } finally {
                updatingAvatar = false
            }
        }
    }
    val choosePhoto = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    val trimmedName = name.trim()
    val canSaveName = !savingName && trimmedName.isNotEmpty() && trimmedName != store.me?.displayName

    Scaffold(containerColor = DS.background, topBar = { ScreenTopBar("プロフィール編集") }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp)
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // プロフィール画像と名前
            Column(
                Modifier.dsCard(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.clickable(enabled = !updatingAvatar, onClick = choosePhoto),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ResidentAvatar(store.me?.id ?: "", store.me?.displayName ?: name, store.me?.avatarUrl, 88.dp)
                        if (updatingAvatar) {
                            Box(
                                Modifier.size(88.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)),
                                contentAlignment = Alignment.Center,
                            ) { CircularProgressIndicator(color = Color.White, modifier = Modifier.size(28.dp)) }
                        }
                    }
                    Box(
                        Modifier
                            .size(30.dp)
                            .border(2.dp, DS.background, CircleShape)
                            .clip(CircleShape)
                            .background(DS.accent),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.PhotoCamera, contentDescription = "写真を変更", tint = Color.White, modifier = Modifier.size(14.dp)) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    TextButton(onClick = choosePhoto, enabled = !updatingAvatar) {
                        Text("写真を変更", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (store.me?.avatarUrl != null) {
                        TextButton(
                            enabled = !updatingAvatar,
                            onClick = {
                                scope.launch {
                                    updatingAvatar = true
                                    try {
                                        store.removeAvatar()
                                        toast.show("プロフィール画像を外しました")
                                    } catch (e: Exception) {
                                        toast.show(e.message ?: "失敗しました")
                                    } finally {
                                        updatingAvatar = false
                                    }
                                }
                            },
                        ) { Text("写真を外す", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.Red) }
                    }
                }

                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("名前", fontSize = 12.sp, color = Theme.textTertiary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(40) },
                            placeholder = { Text("名前") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            enabled = canSaveName,
                            onClick = {
                                scope.launch {
                                    savingName = true
                                    try {
                                        store.updateDisplayName(trimmedName)
                                        name = store.me?.displayName ?: name
                                        toast.show("名前を保存しました")
                                    } catch (e: Exception) {
                                        toast.show(e.message ?: "保存に失敗しました")
                                    } finally {
                                        savingName = false
                                    }
                                }
                            },
                        ) { Text(if (savingName) "保存中..." else "保存", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }

            // 自己紹介
            val bioUnchanged = bio == (store.me?.bio ?: "")
            Column(Modifier.dsCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("自己紹介", fontSize = 12.sp, color = Theme.textTertiary)
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    placeholder = { Text("どんな人か、話しかけてほしい話題など", fontSize = 14.sp) },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
                DirectoryPrimaryButton(if (savingBio) "保存中..." else "保存", enabled = !savingBio && !bioUnchanged) {
                    scope.launch {
                        savingBio = true
                        try {
                            store.updateBio(bio)
                            toast.show("自己紹介を保存しました")
                        } catch (_: Exception) {
                            toast.show("保存に失敗しました")
                        } finally {
                            savingBio = false
                        }
                    }
                }
            }

            store.categories.forEach { category ->
                val tags = store.me?.attributes(category.key) ?: emptyList()
                Column(Modifier.dsCard(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { CategoryLabel(category.key, category.label, fontSize = 13) }
                        AddButton { addingCategory = category }
                    }
                    if (tags.isEmpty()) {
                        Text("未設定", fontSize = 12.sp, color = Theme.textTertiary)
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            tags.forEach { tag ->
                                AttributeChip(
                                    tag,
                                    removable = true,
                                    modifier = Modifier.clickable {
                                        scope.launch {
                                            try {
                                                store.removeMyAttribute(tag)
                                            } catch (_: Exception) {
                                                toast.show("削除に失敗しました")
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Text(
                "タグは自由に追加できます。同じタグを持つ人が図鑑の「共通点が多い人」に表示されます。",
                fontSize = 12.sp,
                color = Theme.textTertiary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            SectionHeader("こんなことあったら誘って", Icons.Outlined.WavingHand) { addingWish = true }
            wishes.mine(myId = store.me?.id).forEach { wish ->
                Row(Modifier.dsCard(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(wish.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Theme.textPrimary)
                        wish.note?.let { Text(it, fontSize = 12.sp, color = Theme.textSecondary) }
                    }
                    IconButton(onClick = {
                        scope.launch {
                            try {
                                wishes.delete(wish)
                            } catch (_: Exception) {
                                toast.show("削除に失敗しました")
                            }
                        }
                    }) { Icon(Icons.Outlined.Delete, contentDescription = "削除", tint = Color.Red, modifier = Modifier.size(18.dp)) }
                }
            }

            SectionHeader("おすすめの店", Icons.Outlined.Storefront) { addingRecommendation = true }
            myRecommendations.forEach { recommendation ->
                RecommendationCard(recommendation = recommendation, onDelete = {
                    scope.launch {
                        try {
                            recommendations.delete(recommendation)
                            myRecommendations = myRecommendations.filter { it.id != recommendation.id }
                        } catch (_: Exception) {
                            toast.show("削除に失敗しました")
                        }
                    }
                })
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.EventAvailable, contentDescription = null, tint = Theme.textTertiary, modifier = Modifier.size(13.dp))
                Text("空き時間は「ひま」タブ >「空き時間」から登録できます", fontSize = 12.sp, color = Theme.textTertiary)
            }
        }
    }

    if (addingRecommendation) {
        AddRecommendationSheet(onDismiss = { addingRecommendation = false }, onAdded = { scope.launch { reloadRecommendations() } })
    }
    if (addingWish) {
        AddInviteWishSheet(onDismiss = { addingWish = false })
    }
    addingCategory?.let { category ->
        AddAttributeSheet(category) { addingCategory = null }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
        Spacer(Modifier.size(4.dp))
        Text("追加", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector, onAdd: () -> Unit) {
    Row(Modifier.padding(horizontal = 4.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Theme.textSecondary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.size(6.dp))
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Theme.textSecondary, modifier = Modifier.weight(1f))
        AddButton(onAdd)
    }
}

/** タグ追加シート。既存タグを候補に出しつつ、無ければ新規作成できる（フリータグ） */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddAttributeSheet(category: AttributeCategory, onDismiss: () -> Unit) {
    val store = LocalStores.current.directory
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var text by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<ResidentAttribute>>(emptyList()) }
    val trimmed = text.trim()
    val mine = store.me?.attributes?.map { it.id }?.toSet() ?: emptySet()

    LaunchedEffect(trimmed) {
        suggestions = store.suggestAttributes(categoryKey = category.key, q = trimmed)
    }

    fun add(value: String) {
        if (value.isEmpty()) return
        scope.launch {
            try {
                store.addMyAttribute(category.key, value)
                toast.show("「$value」を追加しました")
                onDismiss()
            } catch (e: Exception) {
                toast.show(e.message ?: "追加に失敗しました")
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        containerColor = Theme.surface,
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onDismiss) { Text("閉じる") }
            Text(
                "${category.label}を追加",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(64.dp, 1.dp))
        }
        Column(
            Modifier
                .padding(16.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("${category.label}を入力") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add(trimmed) }),
                modifier = Modifier.fillMaxWidth(),
            )

            if (trimmed.isNotEmpty() && suggestions.none { it.value.lowercase() == trimmed.lowercase() }) {
                Row(
                    Modifier.clickable { add(trimmed) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Filled.AddCircle, contentDescription = null, tint = DS.accent, modifier = Modifier.size(18.dp))
                    Text("「$trimmed」を新しいタグとして追加", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DS.accent)
                }
            }

            if (suggestions.isNotEmpty()) {
                Text(if (trimmed.isEmpty()) "みんなが使っているタグ" else "既存のタグ", fontSize = 12.sp, color = Theme.textTertiary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.filter { it.id !in mine }.forEach { tag ->
                        AttributeChip(tag, modifier = Modifier.clickable { add(tag.value) })
                    }
                }
            }
            Spacer(Modifier.size(24.dp))
        }
    }
}
