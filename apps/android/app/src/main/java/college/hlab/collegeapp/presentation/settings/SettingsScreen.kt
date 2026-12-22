package college.hlab.collegeapp.presentation.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.infrastructure.config.AppConfig
import college.hlab.collegeapp.presentation.directory.MyDirectoryProfileView
import college.hlab.collegeapp.presentation.info.InfoScreen
import college.hlab.collegeapp.presentation.shared.AppTopBar
import college.hlab.collegeapp.presentation.shared.LocalNavigator
import college.hlab.collegeapp.presentation.shared.LocalToast
import college.hlab.collegeapp.presentation.shared.NavStack
import college.hlab.collegeapp.presentation.shared.Navigator
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.OutlinedTextFieldDefaults
import college.hlab.collegeapp.presentation.directory.ResidentAvatar
import college.hlab.collegeapp.presentation.hima.SecondaryButton
import college.hlab.collegeapp.presentation.shared.Hairline
import college.hlab.collegeapp.presentation.shared.ScreenTopBar
import college.hlab.collegeapp.presentation.shared.SectionHeader
import college.hlab.collegeapp.presentation.shared.TopBarIcon
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.SocialTheme
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.presentation.theme.cardStyle
import kotlinx.coroutines.launch

/**
 * 設定（プロフィール・各種情報・ログアウト）を全画面のシートで出す。日記タブ右上の歯車から開く（iOS と同じ）
 */
@Composable
fun SettingsSheet(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val navigator = remember { Navigator() }
        SocialTheme { NavStack(navigator) { SettingsScreen(onClose = onDismiss) } }
    }
}

/** Web 版 `SettingsView.tsx` + `ProfileView.tsx` の移植 */
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    val auth = AuthStore.shared
    val toast = LocalToast.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()

    var name by rememberSaveable { mutableStateOf(auth.profile?.display_name ?: "") }
    var saving by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    val canSave = !saving && name.trim().isNotEmpty() && name.trim() != auth.profile?.display_name

    LaunchedEffect(auth.profile?.display_name) {
        val new = auth.profile?.display_name
        if (new != null && name.isEmpty()) name = new
    }

    Scaffold(
        containerColor = DS.background,
        topBar = {
            ScreenTopBar("設定", actions = {
                TopBarIcon(Icons.Default.Close, "閉じる", onClick = onClose)
            })
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            if (AppConfig.useMockAPI) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Science, contentDescription = null, tint = DS.textSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("モックモード: 表示中のデータはすべてダミーです", fontSize = 13.sp, color = DS.textSecondary)
                }
            }

            // 自分（アバター 64・名前・メール）
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val me = auth.profile
                ResidentAvatar(me?.id ?: "me", me?.display_name ?: "", me?.avatar_url, 64.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(me?.display_name ?: "", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
                    Text(auth.user?.email ?: "-", fontSize = 13.sp, color = DS.textSecondary)
                }
            }

            SectionHeader("ユーザー名")
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    placeholder = { Text("ユーザー名") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = DS.raised,
                        unfocusedContainerColor = DS.raised,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    if (saving) "保存中" else "保存",
                    {
                        scope.launch {
                            saving = true
                            try {
                                auth.updateDisplayName(name)
                                toast.show("名前を変更しました")
                            } catch (_: Exception) {
                                toast.show("変更に失敗しました")
                            } finally {
                                saving = false
                            }
                        }
                    },
                    enabled = canSave,
                    height = 44.dp,
                )
            }

            Spacer(Modifier.height(16.dp))
            Hairline()
            SettingsLink("プロフィール編集", Icons.Outlined.Badge) { navigator.push { MyDirectoryProfileView() } }
            SettingsLink("各種情報", Icons.Outlined.Info) { navigator.push { InfoScreen() } }
            SettingsLink("ログアウト", Icons.AutoMirrored.Outlined.Logout, tint = DS.accent, chevron = false) { showSignOutConfirm = true }
        }
    }

    if (showSignOutConfirm) {
        AlertDialog(
            onDismissRequest = { showSignOutConfirm = false },
            title = { Text("ログアウトしますか") },
            confirmButton = {
                TextButton(onClick = {
                    showSignOutConfirm = false
                    onClose()
                    // シートを閉じると画面のスコープは止まるので、アプリのスコープでログアウトする
                    auth.signOutInBackground()
                }) { Text("ログアウト", color = Color.Red) }
            },
            dismissButton = { TextButton(onClick = { showSignOutConfirm = false }) { Text("キャンセル") } },
        )
    }
}

/** 細線で区切った行（線アイコン 22 ＋ 文字 15） */
@Composable
private fun SettingsLink(title: String, icon: ImageVector, tint: Color = DS.text, chevron: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Text(title, fontSize = 15.sp, color = tint, modifier = Modifier.weight(1f))
        if (chevron) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = DS.textMuted)
    }
    Hairline(Modifier.padding(start = 54.dp))
}
