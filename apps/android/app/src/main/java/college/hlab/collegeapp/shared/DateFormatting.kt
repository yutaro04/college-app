package college.hlab.collegeapp.shared

import java.text.SimpleDateFormat
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Web 版 `src/lib/constants.ts` */
object AppConstants {
    val dayNames = listOf("日", "月", "火", "水", "木", "金", "土")
    val dayNamesEN = listOf("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT")
    val monthNamesEN = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
}

/** ISO8601 文字列 ⇄ Date。秒以下の桁数（0〜6 桁）の揺れはどれも受け付ける */
object ISODate {
    fun parse(iso: String?): Date? {
        if (iso.isNullOrEmpty()) return null
        return try {
            Date.from(OffsetDateTime.parse(iso).toInstant())
        } catch (_: Exception) {
            try {
                Date.from(Instant.parse(iso))
            } catch (_: Exception) {
                null
            }
        }
    }

    /** UTC・ミリ秒 3 桁（`2026-01-02T03:04:05.678Z`） */
    fun string(date: Date): String =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
            .withZone(java.time.ZoneOffset.UTC)
            .format(date.toInstant())
}

/** Web 版 `src/lib/utils.ts` の移植 */
object DateUtil {
    private val ja = Locale.JAPAN

    fun calendar(date: Date = Date()): Calendar = Calendar.getInstance().apply { time = date }

    /** yyyy-MM-dd 形式の日付キーを生成 */
    fun dateKey(date: Date): String {
        val c = calendar(date)
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    /** yyyy-MM-dd をローカル時刻の 0:00 として Date に戻す */
    fun dateFromKey(key: String): Date? {
        val p = key.split("-").mapNotNull { it.toIntOrNull() }
        if (p.size != 3) return null
        return Calendar.getInstance().apply {
            clear()
            set(p[0], p[1] - 1, p[2], 0, 0, 0)
        }.time
    }

    /** yyyy-MM-dd + HH:mm（ローカル時刻）→ UTC ISO 文字列 */
    fun iso(dateKey: String, time: String): String {
        val d = dateKey.split("-").mapNotNull { it.toIntOrNull() }
        val t = time.split(":").mapNotNull { it.toIntOrNull() }
        if (d.size != 3 || t.size != 2) return ""
        val date = Calendar.getInstance().apply {
            clear()
            set(d[0], d[1] - 1, d[2], t[0], t[1], 0)
        }.time
        return ISODate.string(date)
    }

    fun isToday(date: Date): Boolean = dateKey(date) == dateKey(Date())

    fun isTomorrow(date: Date): Boolean = dateKey(date) == dateKey(addDays(Date(), 1))

    fun addDays(date: Date, days: Int): Date = calendar(date).apply { add(Calendar.DAY_OF_MONTH, days) }.time

    /** その日の 0:00 */
    fun startOfDay(date: Date): Date = calendar(date).apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.time

    /** 残り時間を簡潔に表示（日/時間/分）。interval は秒 */
    fun timeUntil(intervalSeconds: Long): String {
        if (intervalSeconds <= 0) return "開催中"
        val days = intervalSeconds / 86400
        val hours = (intervalSeconds % 86400) / 3600
        val mins = (intervalSeconds % 3600) / 60
        if (days > 0) return "あと${days}日${if (hours > 0) "${hours}時間" else ""}"
        if (hours > 0) return "あと${hours}時間${mins}分"
        return "あと${mins}分"
    }

    /** 「あとX分」（有効期限の表示用） */
    fun relativeFuture(iso: String): String {
        val date = ISODate.parse(iso) ?: return ""
        val diff = (date.time - System.currentTimeMillis()) / 1000
        if (diff <= 0) return "期限切れ"
        val min = diff / 60
        if (min < 60) return "あと${min}分"
        val hr = min / 60
        if (hr < 24) return "あと${hr}時間"
        return "あと${hr / 24}日"
    }

    /** 「X分前」（受信した誘いの表示用） */
    fun relativePast(iso: String): String {
        val date = ISODate.parse(iso) ?: return ""
        val min = (System.currentTimeMillis() - date.time) / 1000 / 60
        if (min < 1) return "たった今"
        if (min < 60) return "${min}分前"
        val hr = min / 60
        if (hr < 24) return "${hr}時間前"
        return "${hr / 24}日前"
    }

    /** 「10/27 14:30」形式 */
    fun shortDateTime(iso: String): String {
        val date = ISODate.parse(iso) ?: return ""
        return SimpleDateFormat("M/d H:mm", ja).format(date)
    }

    /** 任意の書式（ja_JP）で整形する。例: format(date, "M/d(E)") */
    fun format(date: Date, pattern: String): String = SimpleDateFormat(pattern, ja).format(date)

    /** タイトルの【】内に「全員」「新入生」が含まれるか */
    fun isMandatoryEvent(title: String): Boolean =
        bracketLabels(title).any { it.contains("全員") || it.contains("新入生") }

    /** タイトルの【】内のテキストをすべて抽出 */
    fun bracketLabels(title: String): List<String> =
        Regex("【([^】]*)】").findAll(title).map { it.groupValues[1] }.toList()
}

/** 空き時間・募集の時間帯表示（「11/18(水) 19:00〜21:00」） */
object TimeRangeFormat {
    fun dayLabel(date: Date): String {
        val day = DateUtil.format(date, "M/d(E)")
        if (DateUtil.isToday(date)) return "今日 $day"
        if (DateUtil.isTomorrow(date)) return "明日 $day"
        return day
    }

    fun timeRange(start: Date, end: Date): String =
        "${DateUtil.format(start, "H:mm")}〜${DateUtil.format(end, "H:mm")}"

    fun full(startISO: String, endISO: String): String {
        val start = ISODate.parse(startISO) ?: return ""
        val end = ISODate.parse(endISO) ?: return ""
        return "${dayLabel(start)} ${timeRange(start, end)}"
    }
}

/** Web 版の `EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/` 相当の簡易バリデーション */
object EmailValidator {
    private val re = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    fun isValid(email: String): Boolean = re.matches(email)
}
