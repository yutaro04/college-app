package college.hlab.collegeapp.application

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.domain.DailyClip
import college.hlab.collegeapp.domain.EventClip
import college.hlab.collegeapp.domain.EventSummary
import college.hlab.collegeapp.infrastructure.config.AppConfig
import college.hlab.collegeapp.infrastructure.media.ClipFileStore
import college.hlab.collegeapp.infrastructure.media.ClipProcessing
import college.hlab.collegeapp.infrastructure.media.MemoryVideoComposer
import college.hlab.collegeapp.infrastructure.mock.MockBackend
import college.hlab.collegeapp.infrastructure.mock.SampleClipGenerator
import college.hlab.collegeapp.infrastructure.network.APIError
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.createEvent
import college.hlab.collegeapp.infrastructure.network.dailyClipCounts
import college.hlab.collegeapp.infrastructure.network.dailyClips
import college.hlab.collegeapp.infrastructure.network.deleteDailyClip
import college.hlab.collegeapp.infrastructure.network.deleteEventClip
import college.hlab.collegeapp.infrastructure.network.downloadDailyClip
import college.hlab.collegeapp.infrastructure.network.downloadDailyThumbnail
import college.hlab.collegeapp.infrastructure.network.downloadEventClip
import college.hlab.collegeapp.infrastructure.network.eventClips
import college.hlab.collegeapp.infrastructure.network.events
import college.hlab.collegeapp.infrastructure.network.myDailyClips
import college.hlab.collegeapp.infrastructure.network.postDailyClip
import college.hlab.collegeapp.infrastructure.network.uploadEventClip
import college.hlab.collegeapp.shared.DateUtil
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.io.File
import java.util.Calendar
import java.util.Date

/**
 * 日記（setlog 風）の「日常」。1 人 1 日 3 本までの 2 秒クリップを、みんなで見る。
 *
 * 正はサーバー（`/daily-clips`）。一覧（カレンダーのマス・その日のクリップ）はサムネイルだけを取り、
 * 動画は再生・思い出ビデオのときに取る（どちらも `ClipFileStore` にキャッシュする）。
 * カレンダーのマスには、その日のみんなの本数と自分のクリップのサムネイルを出す
 */
class DiaryStore {
    companion object {
        /** 1 人が 1 日に投稿できる本数（サーバーと同じ。消せば枠が戻る） */
        const val perDayMax = 3

        private fun monthKey(month: Date): String = DateUtil.dateKey(month).take(7)

        /** モックのサーバーが登録した「他の人のクリップ」（動画本体は無い） */
        fun isMockSample(id: String): Boolean = AppConfig.useMockAPI && id.startsWith(MockBackend.sampleClipPrefix)

        /** サンプル動画の色（クリップごとに変える） */
        fun sampleHue(id: String): Float = Math.floorMod(id.hashCode(), 100) / 100f
    }

    /** 自分のクリップ（全日付。日付・投稿順） */
    var mine by mutableStateOf<List<DailyClip>>(emptyList())
        private set
    /** 日付 → みんなの本数（読み込んだ月の分） */
    var counts by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    /** 日付 → その日のみんなのクリップ（開いた日の分） */
    var clipsByDate by mutableStateOf<Map<String, List<DailyClip>>>(emptyMap())
        private set
    /** 端末にあるサムネイル・動画のクリップ ID */
    var thumbnails by mutableStateOf<Set<String>>(emptySet())
        private set
    var videos by mutableStateOf<Set<String>>(emptySet())
        private set
    var loadingDay by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var loadedMine = false
    private var loadedMonths = mutableSetOf<String>()

    val todayKey: String get() = DateUtil.dateKey(Date())

    fun myClips(on: String): List<DailyClip> = mine.filter { it.date == on }

    /** その日にあと何本投稿できるか */
    fun remaining(on: String): Int = maxOf(0, perDayMax - myClips(on).size)

    fun count(on: String): Int = counts[on] ?: 0

    /** 今日（今日まだなら昨日）から遡って、自分が何日続けて投稿しているか */
    val streak: Int
        get() {
            val dates = mine.map { it.date }.toSet()
            var day = Date()
            if (DateUtil.dateKey(day) !in dates) day = DateUtil.addDays(day, -1)
            var count = 0
            while (DateUtil.dateKey(day) in dates) {
                count++
                day = DateUtil.addDays(day, -1)
            }
            return count
        }

    fun thumbnailURL(clip: DailyClip): File? =
        if (clip.id in thumbnails) ClipFileStore.dailyThumbnailURL(clip) else null

    fun videoURL(clip: DailyClip): File? = if (clip.id in videos) ClipFileStore.dailyClipURL(clip) else null

    /** 日記を開いたとき・月を移したとき。自分のクリップは起動後に一度、本数は月ごとに一度だけ取る */
    suspend fun load(month: Date) {
        error = null
        if (!loadedMine) refreshMine()
        val key = monthKey(month)
        if (key !in loadedMonths) loadCounts(month)
        fetchThumbnails(mine.filter { it.date.startsWith(key) })
    }

    /** 引っ張って更新したとき */
    suspend fun refresh(month: Date) {
        loadedMine = false
        loadedMonths.remove(monthKey(month))
        load(month)
    }

    /** 日付を開いたとき。その日のみんなのクリップとサムネイルを取る */
    suspend fun loadDay(date: String) {
        loadingDay = clipsByDate[date] == null
        try {
            val clips = CollegeAPI.dailyClips(date)
            clipsByDate = clipsByDate + (date to clips)
            counts = counts + (date to clips.size)
            fetchThumbnails(clips)
        } catch (e: Exception) {
            error = e.message
        } finally {
            loadingDay = false
        }
    }

    /** 再生する前に動画を手元に用意する */
    suspend fun prepareVideo(clip: DailyClip): File? {
        val file = ClipFileStore.dailyClipURL(clip)
        if (clip.id in videos || ClipFileStore.exists(file)) {
            videos = videos + clip.id
            return file
        }
        if (!fetchVideo(clip)) return null
        videos = videos + clip.id
        return file
    }

    /**
     * 撮影・選択した動画の先頭 2 秒を横長 720p に切り出し、サムネイルと一緒に投稿する。
     * アプリ内カメラのプレビューで切り出し済み（[processed]）なら、もう一度は書き出さない
     */
    suspend fun add(source: File, date: String, processed: Boolean = false) {
        if (remaining(date) <= 0) throw APIError("1日に投稿できるのは${perDayMax}本までです")
        val trimmed = ClipFileStore.newPendingClipURL()
        try {
            if (processed) source.copyTo(trimmed, overwrite = true)
            else ClipProcessing.trimToClip(source, trimmed, ClipProcessing.dailySize)
            val thumbnail = ClipProcessing.thumbnailJPEG(trimmed)
            val durationMs = ClipProcessing.durationMs(trimmed)
            val clip = CollegeAPI.postDailyClip(date, trimmed, thumbnail, durationMs)

            // 自分で撮ったものはダウンロードし直さずにキャッシュへ移す
            if (ClipFileStore.move(trimmed, ClipFileStore.dailyClipURL(clip))) videos = videos + clip.id
            if (thumbnail != null && runCatching { ClipFileStore.dailyThumbnailURL(clip).writeBytes(thumbnail) }.isSuccess) {
                thumbnails = thumbnails + clip.id
            }
            mine = mine + clip
            clipsByDate[date]?.let { clipsByDate = clipsByDate + (date to (it + clip)) }
            counts = counts + (date to (counts[date] ?: 0) + 1)
        } finally {
            ClipFileStore.delete(trimmed)
        }
    }

    suspend fun delete(clip: DailyClip) {
        CollegeAPI.deleteDailyClip(clip)
        ClipFileStore.delete(ClipFileStore.dailyClipURL(clip))
        ClipFileStore.delete(ClipFileStore.dailyThumbnailURL(clip))
        videos = videos - clip.id
        thumbnails = thumbnails - clip.id
        mine = mine.filter { it.id != clip.id }
        clipsByDate[clip.date]?.let { list -> clipsByDate = clipsByDate + (clip.date to list.filter { it.id != clip.id }) }
        counts = counts + (clip.date to maxOf(0, (counts[clip.date] ?: 1) - 1))
    }

    /** 期間内の自分のクリップ（日付・投稿順） */
    fun myClips(from: Date, to: Date): List<DailyClip> {
        val startKey = DateUtil.dateKey(from)
        val endKey = DateUtil.dateKey(to)
        return mine.filter { it.date >= startKey && it.date <= endKey }
    }

    /** 自分のクリップをつなげる（手元に無い動画は先に取る。取れなかったものは入れない） */
    suspend fun compose(from: Date, to: Date, music: File?): File {
        val files = myClips(from, to).mapNotNull { prepareVideo(it) }
        val output = ClipFileStore.newExportURL()
        MemoryVideoComposer.compose(files, music, output)
        return output
    }

    private suspend fun refreshMine() {
        try {
            mine = CollegeAPI.myDailyClips()
            loadedMine = true
        } catch (e: Exception) {
            error = e.message
        }
    }

    /** カレンダーに出す月（前後の週にはみ出す分は出さない）のみんなの本数 */
    private suspend fun loadCounts(month: Date) {
        val end = Calendar.getInstance().apply {
            time = month
            add(Calendar.MONTH, 1)
            add(Calendar.DAY_OF_MONTH, -1)
        }.time
        try {
            val fetched = CollegeAPI.dailyClipCounts(DateUtil.dateKey(month), DateUtil.dateKey(end))
            val key = monthKey(month)
            counts = counts.filterKeys { !it.startsWith(key) } + fetched.associate { it.date to it.count }
            loadedMonths.add(key)
        } catch (e: Exception) {
            error = e.message
        }
    }

    /** まだ手元に無いサムネイルを 4 枚ずつ並行して取る */
    private suspend fun fetchThumbnails(clips: List<DailyClip>) {
        thumbnails = thumbnails + clips.filter { ClipFileStore.exists(ClipFileStore.dailyThumbnailURL(it)) }.map { it.id }
        val missing = clips.filter { it.id !in thumbnails }
        for (batch in missing.chunked(4)) {
            val fetched = coroutineScope {
                batch.map { clip -> async { if (fetchThumbnail(clip)) clip.id else null } }.awaitAll()
            }
            thumbnails = thumbnails + fetched.filterNotNull()
        }
    }

    /** サーバーのサムネイルを取る。無い（0009 より前の投稿）ときは動画を取って端末で作る */
    private suspend fun fetchThumbnail(clip: DailyClip): Boolean {
        val destination = ClipFileStore.dailyThumbnailURL(clip)
        if (clip.hasThumbnail && !isMockSample(clip.id)) {
            return runCatching { CollegeAPI.downloadDailyThumbnail(clip, destination) }.isSuccess
        }
        val video = ClipFileStore.dailyClipURL(clip)
        if (!ClipFileStore.exists(video) && !fetchVideo(clip)) return false
        val data = ClipProcessing.thumbnailJPEG(video) ?: return false
        return runCatching { destination.writeBytes(data) }.isSuccess
    }

    private suspend fun fetchVideo(clip: DailyClip): Boolean {
        val destination = ClipFileStore.dailyClipURL(clip)
        if (isMockSample(clip.id)) {
            // モックのサーバーは動画本体を持たないので、他の人が撮ったことにしたサンプルをその場で作る
            return runCatching {
                SampleClipGenerator.generate(destination, clip.date, "by ${clip.author.displayName}", sampleHue(clip.id))
            }.isSuccess
        }
        return runCatching { CollegeAPI.downloadDailyClip(clip, destination) }.isSuccess
    }
}

/**
 * イベントごとのクリップ。参加者みんなで撮って、みんなで見る。
 *
 * イベントはカレンダーの予定と結び付けず、居住者がその都度作る（`POST /events`）。
 * クリップは新 API（`/events/:eventId/clips`）に上げて共有する。動画本体は R2 にあり、見るときに端末へダウンロードして
 * キャッシュする（`ClipFileStore.eventClipURL`）
 */
class EventClipsStore {
    /** 過去 1 年と先 1 か月のイベント（日付の新しい順） */
    var events by mutableStateOf<List<EventSummary>>(emptyList())
        private set
    var clipsByEvent by mutableStateOf<Map<String, List<EventClip>>>(emptyMap())
        private set
    /** ダウンロード済み（キャッシュにある）クリップの ID。サムネイルの表示切り替えに使う */
    var cached by mutableStateOf<Set<String>>(emptySet())
        private set
    var loadingEvents by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var loadedEvents = false

    fun clips(event: EventSummary): List<EventClip> = clipsByEvent[event.id] ?: emptyList()

    fun count(event: EventSummary): Int = clipsByEvent[event.id]?.size ?: event.clipCount

    /** キャッシュにあればそのファイル。まだダウンロード中なら null */
    fun localURL(clip: EventClip): File? = if (clip.id in cached) ClipFileStore.eventClipURL(clip) else null

    /** 一覧を開いたとき（起動後に一度だけ。`force` で取り直す） */
    suspend fun loadEvents(force: Boolean = false) {
        if (!force && loadedEvents) return
        loadingEvents = events.isEmpty()
        val from = Calendar.getInstance().apply { add(Calendar.YEAR, -1) }.time
        val to = Calendar.getInstance().apply { add(Calendar.MONTH, 1) }.time
        try {
            events = CollegeAPI.events(DateUtil.dateKey(from), DateUtil.dateKey(to))
            loadedEvents = true
        } catch (e: Exception) {
            error = e.message
        } finally {
            loadingEvents = false
        }
    }

    /** イベントを作る。作ったイベントを返す（そのまま開けるように） */
    suspend fun create(title: String, date: Date): EventSummary {
        val event = CollegeAPI.createEvent(title.trim(), DateUtil.dateKey(date))
        events = (events + event).sortedByDescending { it.eventDate }
        return event
    }

    /** イベントを開いたとき: クリップ一覧を取り、まだ手元に無い動画をダウンロードする */
    suspend fun load(event: EventSummary) {
        loading = clipsByEvent[event.id] == null
        error = null
        try {
            val clips = CollegeAPI.eventClips(event.id)
            clipsByEvent = clipsByEvent + (event.id to clips)
            fetchFiles(clips)
        } catch (e: Exception) {
            error = e.message
        } finally {
            loading = false
        }
    }

    /** [processed] は DiaryStore.add と同じ（アプリ内カメラで切り出し済み） */
    suspend fun add(source: File, event: EventSummary, processed: Boolean = false) {
        val trimmed = ClipFileStore.newPendingClipURL()
        try {
            if (processed) source.copyTo(trimmed, overwrite = true)
            else ClipProcessing.trimToClip(source, trimmed, ClipProcessing.eventSize)
            val durationMs = ClipProcessing.durationMs(trimmed)
            val clip = CollegeAPI.uploadEventClip(event.id, trimmed, durationMs)
            // 自分で撮ったものはダウンロードし直さずにキャッシュへ移す
            ClipFileStore.move(trimmed, ClipFileStore.eventClipURL(clip))
            if (ClipFileStore.isCached(clip)) cached = cached + clip.id
            clipsByEvent = clipsByEvent + (event.id to (clipsByEvent[event.id].orEmpty() + clip))
        } finally {
            ClipFileStore.delete(trimmed)
        }
    }

    suspend fun delete(clip: EventClip) {
        CollegeAPI.deleteEventClip(clip)
        ClipFileStore.delete(ClipFileStore.eventClipURL(clip))
        cached = cached - clip.id
        clipsByEvent[clip.eventId]?.let { list ->
            clipsByEvent = clipsByEvent + (clip.eventId to list.filter { it.id != clip.id })
        }
    }

    /**
     * イベントの思い出ビデオは居住者が用意した音源が必須（`event_memory_videos.music_r2_key` が NOT NULL）。
     * まだダウンロードできていないクリップは入れない
     */
    suspend fun compose(event: EventSummary, music: File): File {
        val output = ClipFileStore.newExportURL()
        MemoryVideoComposer.compose(clips(event).mapNotNull { localURL(it) }, music, output)
        return output
    }

    /** キャッシュに無い動画を 3 本ずつ並行して取る */
    private suspend fun fetchFiles(clips: List<EventClip>) {
        cached = cached + clips.filter { ClipFileStore.isCached(it) }.map { it.id }
        val missing = clips.filter { it.id !in cached }
        for (batch in missing.chunked(3)) {
            val fetched = coroutineScope {
                batch.map { clip -> async { if (fetch(clip)) clip.id else null } }.awaitAll()
            }
            cached = cached + fetched.filterNotNull()
        }
    }

    private suspend fun fetch(clip: EventClip): Boolean {
        val destination = ClipFileStore.eventClipURL(clip)
        if (DiaryStore.isMockSample(clip.id)) {
            // モックのサーバーは動画本体を持たないので、他の人が撮ったことにしたサンプルをその場で作る
            return runCatching {
                SampleClipGenerator.generate(destination, "サンプル", "by ${clip.author.displayName}", DiaryStore.sampleHue(clip.id))
            }.isSuccess
        }
        return runCatching { CollegeAPI.downloadEventClip(clip, destination) }.isSuccess
    }
}
