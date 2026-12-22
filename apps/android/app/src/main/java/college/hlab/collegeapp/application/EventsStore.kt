package college.hlab.collegeapp.application

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.infrastructure.network.CalendarPage
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.calendarEvents
import college.hlab.collegeapp.infrastructure.persistence.CalendarCache
import college.hlab.collegeapp.infrastructure.persistence.CalendarCacheFile
import college.hlab.collegeapp.shared.DateUtil
import java.util.Date

/**
 * カレンダーの予定。Web 版 `useEvents` の移植に、ページ読み込みと端末キャッシュを足したもの。
 *
 * サーバー（D1）の読み込みを減らすため:
 * - 最初は今日から 30 日分だけ読み、カレンダーを一番下までスクロールしたら次の 30 日を読む（`loadMore`）
 * - 読んだ予定は版と一緒に端末に保存する（`CalendarCacheFile`）。起動時はキャッシュを表示し、サーバーには版だけを
 *   問い合わせる。予定が変わっていなければサーバーは予定を読まない
 * - 版の問い合わせは、サーバーの同期間隔（15 分）より短い間隔では行わない（引っ張って更新したときを除く）
 */
class EventsStore {
    companion object {
        /** 一度に読む日数 */
        const val pageDays = 30
        /** 版の問い合わせの最短間隔（サーバーの同期間隔） */
        private const val CHECK_INTERVAL_MS = 15 * 60 * 1000L

        private fun addDays(days: Int, key: String): String {
            val date = DateUtil.dateFromKey(key) ?: return key
            return DateUtil.dateKey(DateUtil.addDays(date, days))
        }
    }

    var events by mutableStateOf<List<CalendarEvent>>(emptyList())
        private set
    /** キャッシュが無く、初回の読み込み中 */
    var loading by mutableStateOf(true)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var cache by mutableStateOf<CalendarCache?>(CalendarCacheFile.load())
    private var lastChecked: Long? = null
    /** 投稿直後に一覧へ反映されるまでの間、楽観的に表示するイベント（プライベートの予定は一覧に載らないので、これで出す） */
    private val localAdded = mutableListOf<CalendarEvent>()

    init {
        loading = cache == null
        rebuild()
    }

    /** まだ先の予定があるか（カレンダーの一番下で次を読むか） */
    val hasMore: Boolean get() = cache?.hasMore ?: true
    /** 読み込み済みの最後の日。スクロールで次を読んだら変わる */
    val loadedTo: String get() = cache?.to ?: ""

    /** 画面を開いたとき。前回の確認から 15 分以内ならサーバーに問い合わせない */
    suspend fun load() {
        val last = lastChecked
        if (last != null && System.currentTimeMillis() - last < CHECK_INTERVAL_MS && cache != null) return
        refresh()
    }

    /** 引っ張って更新したとき。今日から 30 日分の版を確かめ、変わっていれば読み直す */
    suspend fun refresh() {
        error = null
        val from = DateUtil.dateKey(Date())
        val to = addDays(pageDays - 1, from)
        try {
            val known = if (cache?.covers(from, to) == true) cache?.version else null
            val page = CollegeAPI.calendarEvents(from, to, known)
            lastChecked = System.currentTimeMillis()
            if (page is CalendarPage.Page) {
                if (page.version == cache?.version) {
                    merge(from, to, page.events, page.hasMore)
                } else {
                    // 予定が変わった。ほかの期間のキャッシュも古いので捨て、今日から 30 日分だけにする
                    cache = CalendarCache(page.version, from, to, page.events, page.hasMore)
                }
                save()
            }
        } catch (e: Exception) {
            error = e.message
        }
        loading = false
    }

    /** カレンダーの一番下まで来たとき。次の 30 日を読む */
    suspend fun loadMore() {
        val current = cache ?: return
        if (!current.hasMore || loadingMore) return
        loadingMore = true
        try {
            val from = addDays(1, current.to)
            fetch(from, addDays(pageDays - 1, from))
        } finally {
            loadingMore = false
        }
    }

    fun addLocalEvent(event: CalendarEvent) {
        if (localAdded.any { it.id == event.id }) return
        localAdded.add(event)
        rebuild()
    }

    /** キャッシュに続く期間を読む。途中で予定が変わっていたら、キャッシュを捨てて今日から読み直してから、もう一度読む */
    private suspend fun fetch(from: String, to: String, retry: Boolean = true) {
        try {
            val page = CollegeAPI.calendarEvents(from, to, null) as? CalendarPage.Page ?: return
            if (page.version != cache?.version) {
                cache = null
                refresh()
                if (retry && cache != null) fetch(from, to, retry = false)
                return
            }
            merge(from, to, page.events, page.hasMore)
            save()
        } catch (e: Exception) {
            error = e.message
        }
    }

    /** 同じ版の期間をキャッシュにつなげる。つながらない期間なら（日付が大きく進んだときなど）そこだけにする */
    private fun merge(from: String, to: String, fetched: List<CalendarEvent>, more: Boolean) {
        val current = cache
        if (current == null || from > addDays(1, current.to) || addDays(-1, current.from) > to) {
            current?.version?.let { cache = CalendarCache(it, from, to, fetched, more) }
            return
        }
        cache = current.copy(
            events = current.events.filter { it.dateKey < from || it.dateKey > to } + fetched,
            hasMore = if (to >= current.to) more else current.hasMore,
            from = minOf(current.from, from),
            to = maxOf(current.to, to),
        )
    }

    private fun save() {
        CalendarCacheFile.save(cache)
        rebuild()
    }

    /** キャッシュの予定 + まだ一覧に載っていないローカル追加分をマージし、繰り返しフラグを付与 */
    private fun rebuild() {
        val fetched = (cache?.events ?: emptyList()).sortedBy { it.startISO }
        val fetchedIDs = fetched.map { it.id }.toSet()
        val pending = localAdded.filter { it.id !in fetchedIDs }
        val merged = pending + fetched
        val counts = merged.groupingBy { it.id }.eachCount()
        events = merged.map { it.copy(isRecurring = it.isRecurring || (counts[it.id] ?: 0) > 1) }
    }
}
