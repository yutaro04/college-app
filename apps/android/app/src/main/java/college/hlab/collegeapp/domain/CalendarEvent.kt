package college.hlab.collegeapp.domain

import college.hlab.collegeapp.shared.ISODate
import kotlinx.serialization.Serializable
import java.util.Date

/**
 * Web 版 `src/lib/types.ts` の CalendarEvent をそのまま移植。
 * 値は GAS（Google カレンダー）由来の文字列なので、型もできるだけ原文に合わせている。
 * 欠けている項目は既定値で埋める（iOS の init(from:) と同じ）
 */
@Serializable
data class CalendarEvent(
    val id: String,
    val calendarName: String = "",
    val title: String = "",
    val description: String = "",
    val location: String = "",
    val startISO: String = "",
    val endISO: String = "",
    /** yyyy-MM-dd */
    val dateKey: String = "",
    /** HH:mm */
    val startTime: String = "",
    val endTime: String = "",
    /** M/d */
    val displayDate: String = "",
    val isAllDay: Boolean = false,
    val color: String = "",
    val isRecurring: Boolean = false,
) {
    /** 同じ ID でも日付違いで複数回現れる（繰り返し予定）ため、リスト用のキーは ID + 日付で作る */
    val rowKey: String get() = "$id-$dateKey"

    val startDate: Date? get() = ISODate.parse(startISO)
    val endDate: Date? get() = ISODate.parse(endISO)
}
