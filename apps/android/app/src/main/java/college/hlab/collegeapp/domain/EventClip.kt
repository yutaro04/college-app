package college.hlab.collegeapp.domain

import kotlinx.serialization.Serializable

/**
 * 日記の「イベント」用の 2 秒クリップ（`services/api` の `event_video_clips`）。参加者みんなで撮ってみんなで見る。
 * 動画本体は `GET /events/:eventId/clips/:clipId/file` から取り、端末にキャッシュする（`ClipFileStore`）
 */
@Serializable
data class EventClip(
    val id: String,
    val eventId: String,
    val residentId: String,
    val author: ResidentRef,
    val durationMs: Int? = null,
    val createdAt: String,
)

/** クリップを集めるイベント（`events` の行）とクリップ数。カレンダーの予定とは結び付けず、居住者がその都度作る */
@Serializable
data class EventSummary(
    val id: String,
    val title: String,
    /** yyyy-MM-dd */
    val eventDate: String,
    val clipCount: Int = 0,
)
