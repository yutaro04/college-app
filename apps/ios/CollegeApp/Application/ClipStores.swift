import CoreGraphics
import Foundation
import Observation

/// 日記（setlog 風）の「日常」。1 人 1 日 3 本までの 2 秒クリップを、みんなで見る。
///
/// 正はサーバー（`/daily-clips`）。一覧（カレンダーのマス・その日のクリップ）はサムネイルだけを取り、
/// 動画は再生・思い出ビデオのときに取る（どちらも `ClipFileStore` にキャッシュする）。
/// カレンダーのマスには、その日のみんなの本数と自分のクリップのサムネイルを出す
@MainActor
@Observable
final class DiaryStore {
    /// 1 人が 1 日に投稿できる本数（サーバーと同じ。消せば枠が戻る）
    static let perDayMax = 3

    /// 自分のクリップ（全日付。日付・投稿順）
    private(set) var mine: [DailyClip] = []
    /// 日付 → みんなの本数（読み込んだ月の分）
    private(set) var counts: [String: Int] = [:]
    /// 日付 → その日のみんなのクリップ（開いた日の分）
    private(set) var clipsByDate: [String: [DailyClip]] = [:]
    /// 端末にあるサムネイル・動画のクリップ ID
    private(set) var thumbnails: Set<String> = []
    private(set) var videos: Set<String> = []
    private(set) var loadingDay = false
    private(set) var error: String?

    private var loadedMine = false
    private var loadedMonths: Set<String> = []

    var todayKey: String { DateUtil.dateKey(Date()) }

    func myClips(on date: String) -> [DailyClip] { mine.filter { $0.date == date } }

    /// その日にあと何本投稿できるか
    func remaining(on date: String) -> Int { max(0, Self.perDayMax - myClips(on: date).count) }

    func count(on date: String) -> Int { counts[date] ?? 0 }

    /// 今日（今日まだなら昨日）から遡って、自分が何日続けて投稿しているか
    var streak: Int {
        let dates = Set(mine.map(\.date))
        var day = Date()
        if !dates.contains(DateUtil.dateKey(day)) {
            day = Calendar.current.date(byAdding: .day, value: -1, to: day)!
        }
        var count = 0
        while dates.contains(DateUtil.dateKey(day)) {
            count += 1
            day = Calendar.current.date(byAdding: .day, value: -1, to: day)!
        }
        return count
    }

    func thumbnailURL(_ clip: DailyClip) -> URL? {
        thumbnails.contains(clip.id) ? ClipFileStore.dailyThumbnailURL(clip) : nil
    }

    func videoURL(_ clip: DailyClip) -> URL? {
        videos.contains(clip.id) ? ClipFileStore.dailyClipURL(clip) : nil
    }

    /// 日記を開いたとき・月を移したとき。自分のクリップは起動後に一度、本数は月ごとに一度だけ取る
    func load(month: Date) async {
        error = nil
        if !loadedMine { await refreshMine() }
        let key = Self.monthKey(month)
        if !loadedMonths.contains(key) { await loadCounts(month) }
        await fetchThumbnails(mine.filter { $0.date.hasPrefix(key) })
    }

    /// 引っ張って更新したとき
    func refresh(month: Date) async {
        loadedMine = false
        loadedMonths.remove(Self.monthKey(month))
        await load(month: month)
    }

    /// 日付を開いたとき。その日のみんなのクリップとサムネイルを取る
    func loadDay(_ date: String) async {
        loadingDay = clipsByDate[date] == nil
        defer { loadingDay = false }
        do {
            let clips = try await CollegeAPI.dailyClips(on: date)
            clipsByDate[date] = clips
            counts[date] = clips.count
            await fetchThumbnails(clips)
        } catch {
            self.error = error.localizedDescription
        }
    }

    /// 再生する前に動画を手元に用意する
    func prepareVideo(_ clip: DailyClip) async -> URL? {
        if videos.contains(clip.id) || ClipFileStore.exists(ClipFileStore.dailyClipURL(clip)) {
            videos.insert(clip.id)
            return ClipFileStore.dailyClipURL(clip)
        }
        guard await Self.fetchVideo(clip) else { return nil }
        videos.insert(clip.id)
        return ClipFileStore.dailyClipURL(clip)
    }

    /// 撮影・選択した動画の先頭 2 秒を横長 720p に切り出し、サムネイルと一緒に投稿する。
    /// `alreadyTrimmed` はアプリ内カメラのプレビューで切り出し済みのとき（もう一度書き出さない）
    func add(source: URL, date: String, alreadyTrimmed: Bool = false) async throws {
        guard remaining(on: date) > 0 else {
            throw APIError.message("1日に投稿できるのは\(Self.perDayMax)本までです")
        }
        let trimmed = ClipFileStore.newPendingClipURL()
        defer { ClipFileStore.delete(trimmed) }
        try await Self.prepare(source: source, destination: trimmed, size: ClipProcessing.dailySize, alreadyTrimmed: alreadyTrimmed)
        let thumbnail = await ClipProcessing.thumbnailJPEG(for: trimmed)
        let durationMs = await ClipProcessing.durationMs(of: trimmed)
        let clip = try await CollegeAPI.postDailyClip(date: date, file: trimmed, thumbnail: thumbnail, durationMs: durationMs)

        // 自分で撮ったものはダウンロードし直さずにキャッシュへ移す
        if (try? FileManager.default.moveItem(at: trimmed, to: ClipFileStore.dailyClipURL(clip))) != nil {
            videos.insert(clip.id)
        }
        if let thumbnail, (try? thumbnail.write(to: ClipFileStore.dailyThumbnailURL(clip))) != nil {
            thumbnails.insert(clip.id)
        }
        mine.append(clip)
        clipsByDate[date]?.append(clip)
        counts[date, default: 0] += 1
    }

    /// 投稿するファイルを用意する。切り出し済みならコピーだけ、そうでなければ 2 秒・横長に書き出す
    nonisolated static func prepare(source: URL, destination: URL, size: CGSize, alreadyTrimmed: Bool) async throws {
        if alreadyTrimmed {
            try? FileManager.default.removeItem(at: destination)
            try FileManager.default.copyItem(at: source, to: destination)
        } else {
            try await ClipProcessing.trimToClip(source: source, destination: destination, size: size)
        }
    }

    /// 表示中の月の自分のクリップ（日付順）。「この月を再生」で使う
    func myClips(inMonth month: Date) -> [DailyClip] {
        let prefix = String(DateUtil.dateKey(month).prefix(7))
        return mine.filter { $0.date.hasPrefix(prefix) }.sorted { ($0.date, $0.createdAt) < ($1.date, $1.createdAt) }
    }

    func delete(_ clip: DailyClip) async throws {
        try await CollegeAPI.deleteDailyClip(clip)
        ClipFileStore.delete(ClipFileStore.dailyClipURL(clip))
        ClipFileStore.delete(ClipFileStore.dailyThumbnailURL(clip))
        videos.remove(clip.id)
        thumbnails.remove(clip.id)
        mine.removeAll { $0.id == clip.id }
        clipsByDate[clip.date]?.removeAll { $0.id == clip.id }
        counts[clip.date] = max(0, (counts[clip.date] ?? 1) - 1)
    }

    /// 期間内の自分のクリップ（日付・投稿順）
    func myClips(from start: Date, to end: Date) -> [DailyClip] {
        let startKey = DateUtil.dateKey(start)
        let endKey = DateUtil.dateKey(end)
        return mine.filter { $0.date >= startKey && $0.date <= endKey }
    }

    /// 自分のクリップをつなげる（手元に無い動画は先に取る。取れなかったものは入れない）
    func compose(from start: Date, to end: Date, music: URL?) async throws -> URL {
        var urls: [URL] = []
        for clip in myClips(from: start, to: end) {
            if let url = await prepareVideo(clip) { urls.append(url) }
        }
        let output = ClipFileStore.newExportURL()
        try await MemoryVideoComposer.compose(clips: urls, music: music, to: output)
        return output
    }

    private func refreshMine() async {
        do {
            mine = try await CollegeAPI.myDailyClips()
            loadedMine = true
        } catch {
            self.error = error.localizedDescription
        }
    }

    /// カレンダーに出す月（前後の週にはみ出す分は出さない）のみんなの本数
    private func loadCounts(_ month: Date) async {
        let cal = Calendar.current
        let end = cal.date(byAdding: DateComponents(month: 1, day: -1), to: month)!
        do {
            let fetched = try await CollegeAPI.dailyClipCounts(from: DateUtil.dateKey(month), to: DateUtil.dateKey(end))
            let key = Self.monthKey(month)
            for date in counts.keys where date.hasPrefix(key) { counts[date] = nil }
            for item in fetched { counts[item.date] = item.count }
            loadedMonths.insert(key)
        } catch {
            self.error = error.localizedDescription
        }
    }

    /// まだ手元に無いサムネイルを 4 枚ずつ並行して取る
    private func fetchThumbnails(_ clips: [DailyClip]) async {
        for clip in clips where ClipFileStore.exists(ClipFileStore.dailyThumbnailURL(clip)) { thumbnails.insert(clip.id) }
        let missing = clips.filter { !thumbnails.contains($0.id) }
        for start in stride(from: 0, to: missing.count, by: 4) {
            let batch = missing[start..<min(start + 4, missing.count)]
            await withTaskGroup(of: String?.self) { group in
                for clip in batch {
                    group.addTask { await Self.fetchThumbnail(clip) ? clip.id : nil }
                }
                for await id in group {
                    if let id { thumbnails.insert(id) }
                }
            }
        }
    }

    /// サーバーのサムネイルを取る。無い（0009 より前の投稿）ときは動画を取って端末で作る
    private nonisolated static func fetchThumbnail(_ clip: DailyClip) async -> Bool {
        let destination = ClipFileStore.dailyThumbnailURL(clip)
        if clip.hasThumbnail, !isMockSample(clip) {
            return (try? await CollegeAPI.downloadDailyThumbnail(clip, to: destination)) != nil
        }
        let video = ClipFileStore.dailyClipURL(clip)
        if !ClipFileStore.exists(video) {
            guard await fetchVideo(clip) else { return false }
        }
        guard let data = await ClipProcessing.thumbnailJPEG(for: video) else { return false }
        return (try? data.write(to: destination)) != nil
    }

    private nonisolated static func fetchVideo(_ clip: DailyClip) async -> Bool {
        let destination = ClipFileStore.dailyClipURL(clip)
        if isMockSample(clip) {
            // モックのサーバーは動画本体を持たないので、他の人が撮ったことにしたサンプルをその場で作る
            return (try? await SampleClipGenerator.generate(
                to: destination, title: clip.date, subtitle: "by \(clip.author.displayName)",
                hue: CGFloat(UInt(bitPattern: clip.id.hashValue) % 100) / 100
            )) != nil
        }
        return (try? await CollegeAPI.downloadDailyClip(clip, to: destination)) != nil
    }

    private nonisolated static func isMockSample(_ clip: DailyClip) -> Bool {
        AppConfig.useMockAPI && clip.id.hasPrefix(MockBackend.sampleClipPrefix)
    }

    private static func monthKey(_ month: Date) -> String {
        String(DateUtil.dateKey(month).prefix(7))
    }
}

/// イベントごとのクリップ。参加者みんなで撮って、みんなで見る。
///
/// イベントはカレンダーの予定と結び付けず、居住者がその都度作る（`POST /events`）。
/// クリップは新 API（`/events/:eventId/clips`）に上げて共有する。動画本体は R2 にあり、見るときに端末へダウンロードして
/// キャッシュする（`ClipFileStore.eventClipURL`）
@MainActor
@Observable
final class EventClipsStore {
    /// 過去 1 年と先 1 か月のイベント（日付の新しい順）
    private(set) var events: [EventSummary] = []
    private(set) var clipsByEvent: [String: [EventClip]] = [:]
    /// ダウンロード済み（キャッシュにある）クリップの ID。サムネイルの表示切り替えに使う
    private(set) var cached: Set<String> = []
    private(set) var loadingEvents = false
    private(set) var loading = false
    private(set) var error: String?

    private var loadedEvents = false

    func clips(for event: EventSummary) -> [EventClip] {
        clipsByEvent[event.id] ?? []
    }

    func count(for event: EventSummary) -> Int {
        clipsByEvent[event.id]?.count ?? event.clipCount
    }

    /// キャッシュにあればそのファイル。まだダウンロード中なら nil
    func localURL(_ clip: EventClip) -> URL? {
        cached.contains(clip.id) ? ClipFileStore.eventClipURL(clip) : nil
    }

    /// 一覧を開いたとき（起動後に一度だけ。`force` で取り直す）
    func loadEvents(force: Bool = false) async {
        guard force || !loadedEvents else { return }
        loadingEvents = events.isEmpty
        defer { loadingEvents = false }
        let cal = Calendar.current
        let from = cal.date(byAdding: .year, value: -1, to: Date())!
        let to = cal.date(byAdding: .month, value: 1, to: Date())!
        do {
            events = try await CollegeAPI.events(from: DateUtil.dateKey(from), to: DateUtil.dateKey(to))
            loadedEvents = true
        } catch {
            self.error = error.localizedDescription
        }
    }

    /// イベントを作る。作ったイベントを返す（そのまま開けるように）
    func create(title: String, date: Date) async throws -> EventSummary {
        let event = try await CollegeAPI.createEvent(
            title: title.trimmingCharacters(in: .whitespacesAndNewlines), eventDate: DateUtil.dateKey(date)
        )
        events.append(event)
        events.sort { $0.eventDate > $1.eventDate }
        return event
    }

    /// イベントを開いたとき: クリップ一覧を取り、まだ手元に無い動画をダウンロードする
    func load(_ event: EventSummary) async {
        loading = clipsByEvent[event.id] == nil
        error = nil
        defer { loading = false }
        do {
            let clips = try await CollegeAPI.eventClips(eventId: event.id)
            clipsByEvent[event.id] = clips
            await fetchFiles(clips)
        } catch {
            self.error = error.localizedDescription
        }
    }

    func add(source: URL, to event: EventSummary, alreadyTrimmed: Bool = false) async throws {
        let trimmed = ClipFileStore.newPendingClipURL()
        defer { ClipFileStore.delete(trimmed) }
        try await DiaryStore.prepare(source: source, destination: trimmed, size: ClipProcessing.eventSize, alreadyTrimmed: alreadyTrimmed)
        let durationMs = await ClipProcessing.durationMs(of: trimmed)
        let clip = try await CollegeAPI.uploadEventClip(eventId: event.id, file: trimmed, durationMs: durationMs)
        // 自分で撮ったものはダウンロードし直さずにキャッシュへ移す
        try? FileManager.default.moveItem(at: trimmed, to: ClipFileStore.eventClipURL(clip))
        if ClipFileStore.isCached(clip) { cached.insert(clip.id) }
        clipsByEvent[event.id, default: []].append(clip)
    }

    func delete(_ clip: EventClip) async throws {
        try await CollegeAPI.deleteEventClip(clip)
        ClipFileStore.delete(ClipFileStore.eventClipURL(clip))
        cached.remove(clip.id)
        clipsByEvent[clip.eventId]?.removeAll { $0.id == clip.id }
    }

    /// イベントの思い出ビデオは居住者が用意した音源が必須（`event_memory_videos.music_r2_key` が NOT NULL）。
    /// まだダウンロードできていないクリップは入れない
    func compose(_ event: EventSummary, music: URL) async throws -> URL {
        let output = ClipFileStore.newExportURL()
        try await MemoryVideoComposer.compose(clips: clips(for: event).compactMap(localURL), music: music, to: output)
        return output
    }

    /// キャッシュに無い動画を 3 本ずつ並行して取る
    private func fetchFiles(_ clips: [EventClip]) async {
        for clip in clips where ClipFileStore.isCached(clip) { cached.insert(clip.id) }
        let missing = clips.filter { !cached.contains($0.id) }
        for start in stride(from: 0, to: missing.count, by: 3) {
            let batch = missing[start..<min(start + 3, missing.count)]
            await withTaskGroup(of: String?.self) { group in
                for clip in batch {
                    group.addTask { await Self.fetch(clip) ? clip.id : nil }
                }
                for await id in group {
                    if let id { cached.insert(id) }
                }
            }
        }
    }

    private nonisolated static func fetch(_ clip: EventClip) async -> Bool {
        let destination = ClipFileStore.eventClipURL(clip)
        if AppConfig.useMockAPI, clip.id.hasPrefix(MockBackend.sampleClipPrefix) {
            // モックのサーバーは動画本体を持たないので、他の人が撮ったことにしたサンプルをその場で作る
            return (try? await SampleClipGenerator.generate(
                to: destination, title: "サンプル", subtitle: "by \(clip.author.displayName)",
                hue: CGFloat(UInt(bitPattern: clip.id.hashValue) % 100) / 100
            )) != nil
        }
        return (try? await CollegeAPI.downloadEventClip(clip, to: destination)) != nil
    }
}
