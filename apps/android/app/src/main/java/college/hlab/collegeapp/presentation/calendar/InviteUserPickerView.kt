package college.hlab.collegeapp.presentation.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.application.InvitePickerStore
import college.hlab.collegeapp.presentation.theme.Theme
import college.hlab.collegeapp.shared.EmailValidator
import kotlinx.coroutines.launch

/**
 * Web 版 `InviteUserPicker.tsx` の移植。
 * 登録ユーザー / メーリングリストの予測変換 + 自由入力 + 個人用グループの保存に対応する
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InviteUserPickerView(selected: List<String>, onChange: (List<String>) -> Unit) {
    val store = remember { InvitePickerStore() }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var showGroupForm by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }
    var groupError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { store.load() }

    val trimmedQuery = query.trim()
    val canAddFreeText = EmailValidator.isValid(trimmedQuery) && trimmedQuery !in selected
    val suggestions = store.suggestions(query, selected)
    val fill = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)

    fun add(email: String) {
        if (email in selected) return
        onChange(selected + email)
        query = ""
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (selected.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                selected.forEach { email ->
                    Row(
                        Modifier.background(fill, CircleShape).padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(email, fontSize = 11.sp, color = Theme.textPrimary)
                        Icon(
                            Icons.Default.Close, contentDescription = "外す", tint = Theme.textTertiary,
                            modifier = Modifier.size(14.dp).clickable { onChange(selected.filter { it != email }) },
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("名前・メールアドレスで検索、または直接入力", fontSize = 13.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )

        if (suggestions.isNotEmpty() || canAddFreeText) {
            Column(Modifier.fillMaxWidth().background(fill, RoundedCornerShape(8.dp))) {
                suggestions.forEach { suggestion ->
                    SuggestionRow(suggestion.label, Theme.textPrimary) { add(suggestion.email) }
                }
                if (canAddFreeText) SuggestionRow("「$trimmedQuery」を追加", Theme.primary) { add(trimmedQuery) }
            }
        }

        if (AuthStore.shared.isSignedIn) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                store.groups.forEach { group ->
                    Row(
                        Modifier.background(Theme.primaryLight, CircleShape).padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "${group.name}（${group.emails.size}）", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Theme.primary,
                            modifier = Modifier.clickable { onChange((selected + group.emails).distinct()) },
                        )
                        Icon(
                            Icons.Default.Close, contentDescription = "グループを削除", tint = Theme.primary.copy(alpha = 0.6f),
                            modifier = Modifier.size(14.dp).clickable {
                                scope.launch { runCatching { store.deleteGroup(group.id) } }
                            },
                        )
                    }
                }
                if (!showGroupForm) {
                    TextButton(onClick = { showGroupForm = true }, enabled = selected.isNotEmpty()) {
                        Text("+ 選択中をグループ保存", fontSize = 11.sp, color = if (selected.isNotEmpty()) Theme.textTertiary else Theme.textTertiary.copy(alpha = 0.4f))
                    }
                }
            }

            if (showGroupForm) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = groupName, onValueChange = { groupName = it },
                        placeholder = { Text("グループ名", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val name = groupName.trim()
                                if (name.isEmpty() || selected.isEmpty()) return@launch
                                try {
                                    store.createGroup(name, selected)
                                    groupName = ""
                                    groupError = null
                                    showGroupForm = false
                                } catch (e: Exception) {
                                    groupError = e.message
                                }
                            }
                        },
                        enabled = groupName.isNotBlank() && selected.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = Theme.primary),
                    ) { Text("保存", fontSize = 12.sp) }
                    TextButton(onClick = {
                        showGroupForm = false
                        groupName = ""
                    }) { Text("取消", fontSize = 12.sp) }
                }
            }

            groupError?.let { Text(it, fontSize = 11.sp, color = Color.Red) }
        }
    }
}

@Composable
private fun SuggestionRow(label: String, color: Color, onClick: () -> Unit) {
    Text(
        label, fontSize = 13.sp, color = color,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
