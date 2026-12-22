package college.hlab.collegeapp.domain

import kotlinx.serialization.Serializable

/**
 * 日記の「日常」の 2 秒クリップ（`services/api` の `daily_clips`）。1 人 1 日 3 本まで、みんなが見られる。
 * 動画は `GET /daily-clips/:id/file`、一覧用のサムネイルは `/thumbnail` から取り、端末にキャッシュする（`ClipFileStore`）
 */
@Serializable
data class DailyClip(
    val id: String,
    /** yyyy-MM-dd */
    val date: String,
    val residentId: String,
    val author: ResidentRef,
    val durationMs: Int? = null,
    /** 一覧用の JPEG があるか（サーバー側の 0009 より前の投稿には無い。そのときは動画から作る） */
    val hasThumbnail: Boolean = false,
    val createdAt: String,
)

/** 日ごとのみんなの本数（カレンダーの月表示用） */
@Serializable
data class DailyClipCount(val date: String, val count: Int)
