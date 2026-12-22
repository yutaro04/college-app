package college.hlab.collegeapp.application

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.myCalendarEventIds
import college.hlab.collegeapp.infrastructure.persistence.Defaults

/** Web 版 `useFavorites` の移植。localStorage の代わりに SharedPreferences に保存する */
class FavoritesStore {
    companion object {
        private const val STORAGE_KEY = "cal_favorites"
    }

    var ids by mutableStateOf<Set<String>>(Defaults.prefs.getStringSet(STORAGE_KEY, null)?.toSet() ?: emptySet())
        private set

    fun isFavorite(id: String): Boolean = id in ids

    /** お気に入りを切り替え、切り替え後の状態を返す */
    fun toggle(id: String): Boolean {
        val added = id !in ids
        ids = if (added) ids + id else ids - id
        persist()
        return added
    }

    fun add(id: String) {
        if (id in ids) return
        ids = ids + id
        persist()
    }

    private fun persist() {
        Defaults.prefs.edit().putStringSet(STORAGE_KEY, HashSet(ids)).apply()
    }
}

/** Web 版 `useMyCreatedEvents` の移植。MY EVENT タブ用に自分が作成したイベント ID を持つ */
class MyCreatedEventsStore {
    var ids by mutableStateOf<Set<String>>(emptySet())
        private set

    suspend fun refresh() {
        if (AuthStore.shared.user == null) {
            ids = emptySet()
            return
        }
        val eventIds = runCatching { CollegeAPI.myCalendarEventIds() }.getOrNull()
        ids = eventIds?.toSet() ?: emptySet()
    }

    fun add(id: String) {
        ids = ids + id
    }

    fun isMine(id: String): Boolean = id in ids
}
