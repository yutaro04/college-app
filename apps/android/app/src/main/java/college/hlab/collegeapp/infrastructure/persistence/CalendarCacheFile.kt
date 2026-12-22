package college.hlab.collegeapp.infrastructure.persistence

import college.hlab.collegeapp.app.AppContext
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File

/**
 * カレンダーの予定の端末内キャッシュ（filesDir/calendar-cache.json）。
 *
 * 読んだ期間（日本時間の日付。両端を含む）の予定を、サーバーの版（`version`）と一緒に保存する。
 * 起動時はまずこれを表示し、サーバーには版だけを問い合わせる。版が同じならサーバーは予定を読まずに済む
 */
@Serializable
data class CalendarCache(
    val version: String,
    /** 読んだ期間 yyyy-MM-dd（両端を含む。途切れのない 1 区間） */
    val from: String,
    val to: String,
    val events: List<CalendarEvent>,
    /** `to` より先にまだ予定があるか（サーバーは 60 日先まで同期している） */
    val hasMore: Boolean,
) {
    fun covers(from: String, to: String): Boolean = this.from <= from && to <= this.to
}

object CalendarCacheFile {
    private val file: File get() = File(AppContext.context.filesDir, "calendar-cache.json")

    fun load(): CalendarCache? = runCatching {
        if (!file.exists()) null else CollegeAPI.json.decodeFromString<CalendarCache>(file.readText())
    }.getOrNull()

    fun save(cache: CalendarCache?) {
        if (cache == null) return clear()
        runCatching {
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(CollegeAPI.json.encodeToString(cache))
            temp.renameTo(file)
        }
    }

    fun clear() {
        file.delete()
    }
}
