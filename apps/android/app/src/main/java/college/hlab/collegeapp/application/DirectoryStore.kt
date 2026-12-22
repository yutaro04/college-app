package college.hlab.collegeapp.application

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.domain.AttributeCategory
import college.hlab.collegeapp.domain.Resident
import college.hlab.collegeapp.domain.ResidentAttribute
import college.hlab.collegeapp.domain.ResidentMatch
import college.hlab.collegeapp.infrastructure.media.AvatarImage
import college.hlab.collegeapp.infrastructure.network.APIError
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.ResidentQuery
import college.hlab.collegeapp.infrastructure.network.addMyAttribute
import college.hlab.collegeapp.infrastructure.network.attributeCategories
import college.hlab.collegeapp.infrastructure.network.deleteMyAvatar
import college.hlab.collegeapp.infrastructure.network.matches
import college.hlab.collegeapp.infrastructure.network.removeMyAttribute
import college.hlab.collegeapp.infrastructure.network.resident
import college.hlab.collegeapp.infrastructure.network.residents
import college.hlab.collegeapp.infrastructure.network.searchAttributes
import college.hlab.collegeapp.infrastructure.network.updateMe
import college.hlab.collegeapp.infrastructure.network.uploadMyAvatar
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** カレッジ生図鑑。居住者一覧・属性による絞り込み・マッチング・自分の図鑑プロフィールを扱う。 */
class DirectoryStore {
    var me by mutableStateOf<Resident?>(null)
        private set
    var categories by mutableStateOf<List<AttributeCategory>>(emptyList())
        private set
    var residents by mutableStateOf<List<Resident>>(emptyList())
        private set
    var matches by mutableStateOf<List<ResidentMatch>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** 名前・タグのフリーワード検索 */
    var query by mutableStateOf("")
    /** 絞り込み中のタグ（OR 条件） */
    var selectedAttributes by mutableStateOf<List<ResidentAttribute>>(emptyList())
        private set

    fun category(key: String): AttributeCategory? = categories.firstOrNull { it.key == key }

    // MARK: - 取得

    suspend fun load() {
        error = null
        try {
            coroutineScope {
                val me = async { CollegeAPI.me() }
                val categories = async { CollegeAPI.attributeCategories() }
                val matches = async { CollegeAPI.matches() }
                this@DirectoryStore.me = me.await().resident
                this@DirectoryStore.categories = categories.await().sortedBy { it.sortOrder }
                this@DirectoryStore.matches = matches.await()
            }
            search()
        } catch (e: Exception) {
            error = e.message ?: "読み込みに失敗しました"
        }
        loading = false
    }

    suspend fun search() {
        residents = CollegeAPI.residents(ResidentQuery(q = query, attributeIds = selectedAttributes.map { it.id }))
    }

    suspend fun toggleFilter(attribute: ResidentAttribute) {
        selectedAttributes = if (attribute in selectedAttributes) {
            selectedAttributes - attribute
        } else {
            selectedAttributes + attribute
        }
        runCatching { search() }
    }

    suspend fun clearFilters() {
        selectedAttributes = emptyList()
        runCatching { search() }
    }

    suspend fun resident(id: String): Resident = CollegeAPI.resident(id)

    // MARK: - 自分の図鑑プロフィール

    suspend fun updateDisplayName(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        applyMe(CollegeAPI.updateMe(displayName = trimmed, bio = null))
        runCatching { search() }
    }

    /** 写真から選んだ画像を、正方形の JPEG にしてプロフィール画像にする */
    suspend fun updateAvatar(image: Bitmap) {
        val jpeg = AvatarImage.jpeg(image) ?: throw APIError("画像を読み込めませんでした")
        applyMe(CollegeAPI.uploadMyAvatar(jpeg))
        runCatching { search() }
    }

    suspend fun removeAvatar() {
        applyMe(CollegeAPI.deleteMyAvatar())
        runCatching { search() }
    }

    /** 名前・画像はログイン情報（設定画面など）にも出ているので、そちらも合わせる */
    private fun applyMe(resident: Resident) {
        me = resident
        AuthStore.shared.apply(resident)
    }

    suspend fun updateBio(bio: String) {
        me = CollegeAPI.updateMe(displayName = null, bio = bio)
        refreshAfterMyChange()
    }

    suspend fun addMyAttribute(categoryKey: String, value: String) {
        val added = CollegeAPI.addMyAttribute(categoryKey, value)
        me?.let { if (added !in it.attributes) me = it.copy(attributes = it.attributes + added) }
        refreshAfterMyChange()
    }

    suspend fun removeMyAttribute(attribute: ResidentAttribute) {
        CollegeAPI.removeMyAttribute(attribute.id)
        me?.let { current -> me = current.copy(attributes = current.attributes.filter { it.id != attribute.id }) }
        refreshAfterMyChange()
    }

    suspend fun suggestAttributes(categoryKey: String?, q: String): List<ResidentAttribute> =
        runCatching { CollegeAPI.searchAttributes(categoryKey, q) }.getOrDefault(emptyList())

    /** 自分の属性が変わるとマッチングと一覧のタグ表示も変わるので取り直す */
    private suspend fun refreshAfterMyChange() {
        matches = runCatching { CollegeAPI.matches() }.getOrDefault(matches)
        runCatching { search() }
    }
}
