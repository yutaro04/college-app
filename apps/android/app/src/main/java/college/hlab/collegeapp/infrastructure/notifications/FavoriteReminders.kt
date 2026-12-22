package college.hlab.collegeapp.infrastructure.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import college.hlab.collegeapp.app.AppContext
import college.hlab.collegeapp.domain.CalendarEvent
import college.hlab.collegeapp.infrastructure.persistence.Defaults
import college.hlab.collegeapp.shared.DateUtil
import java.util.Date

/**
 * お気に入りしたイベントの通知（端末内で予約するローカル通知。サーバーは使わない）。
 * 時刻のある予定は 24 時間前と 1 時間前、終日の予定は前日 20 時と当日 8 時に知らせる。
 * お気に入りか予定が変わるたびに予約を作り直す。予約できるのは読み込み済み（今日から 30 日以上先まで）の予定だけ。
 *
 * Android では AlarmManager に予約し、時刻になったら `FavoriteReminderReceiver` が通知を出す。
 * 予約は再起動で消えるので、予約内容を保存しておき起動完了時に入れ直す
 */
object FavoriteReminders {
    private const val PREFIX = "favorite-"
    /** iOS と同じ上限（iOS は 1 アプリ 64 件まで。ほかの通知のために少し残していた） */
    private const val LIMIT = 56
    /** 予約中のリマインド（再起動後に入れ直す・次回の取り消し用） */
    private const val STORE_KEY = "favoriteReminders.scheduled"

    internal const val EXTRA_TITLE = "title"
    internal const val EXTRA_BODY = "body"
    internal const val EXTRA_ID = "id"

    private data class Reminder(val id: String, val date: Date, val title: String, val body: String)

    fun reschedule(events: List<CalendarEvent>, favoriteIds: Set<String>) {
        val context = AppContext.context
        cancelAll(context)

        val now = Date()
        val reminders = events
            .filter { it.id in favoriteIds }
            .flatMap { reminders(it) }
            .filter { it.date.after(now) }
            .distinctBy { it.id }
            .sortedBy { it.date }
            .take(LIMIT)
        reminders.forEach { schedule(context, it) }
        Defaults.prefs.edit().putStringSet(STORE_KEY, reminders.map { encode(it) }.toSet()).apply()
    }

    /** 端末の再起動後に、保存しておいた予約を入れ直す */
    internal fun restore(context: Context) {
        val now = Date()
        stored().mapNotNull { decode(it) }.filter { it.date.after(now) }.forEach { schedule(context, it) }
    }

    private fun cancelAll(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        stored().mapNotNull { decode(it) }.forEach { alarms.cancel(pendingIntent(context, it)) }
    }

    private fun stored(): Set<String> = Defaults.prefs.getStringSet(STORE_KEY, null) ?: emptySet()

    private fun schedule(context: Context, reminder: Reminder) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = pendingIntent(context, reminder)
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        try {
            if (exact) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.date.time, intent)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.date.time, intent)
            }
        } catch (_: SecurityException) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.date.time, intent)
        }
    }

    private fun pendingIntent(context: Context, reminder: Reminder): PendingIntent {
        val intent = Intent(context, FavoriteReminderReceiver::class.java).apply {
            action = reminder.id
            putExtra(EXTRA_ID, reminder.id)
            putExtra(EXTRA_TITLE, reminder.title)
            putExtra(EXTRA_BODY, reminder.body)
        }
        return PendingIntent.getBroadcast(
            context, reminder.id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    // 保存形式: id \t 時刻(ms) \t タイトル \t 本文
    private fun encode(r: Reminder) =
        listOf(r.id, r.date.time.toString(), r.title, r.body).joinToString("\t") { it.replace("\t", " ") }

    private fun decode(s: String): Reminder? {
        val p = s.split("\t")
        if (p.size != 4) return null
        val time = p[1].toLongOrNull() ?: return null
        return Reminder(p[0], Date(time), p[2], p[3])
    }

    private fun reminders(event: CalendarEvent): List<Reminder> {
        val place = if (event.location.isEmpty()) "" else "・${event.location}"
        if (event.isAllDay) {
            val day = DateUtil.dateFromKey(event.dateKey) ?: return emptyList()
            val eve = Date(day.time - 4 * 3600_000L)
            val morning = Date(day.time + 8 * 3600_000L)
            return listOf(
                Reminder("$PREFIX${event.rowKey}-eve", eve, event.title, "明日（終日）$place"),
                Reminder("$PREFIX${event.rowKey}-morning", morning, event.title, "今日（終日）$place"),
            )
        }
        val start = event.startDate ?: return emptyList()
        return listOf(
            Reminder(
                "$PREFIX${event.rowKey}-24h", Date(start.time - 24 * 3600_000L),
                event.title, "明日 ${event.startTime} から$place",
            ),
            Reminder(
                "$PREFIX${event.rowKey}-1h", Date(start.time - 3600_000L),
                event.title, "1時間後（${event.startTime}）に始まります$place",
            ),
        )
    }
}

/** 予約した時刻にお気に入りのリマインドを出す。端末の再起動後は予約を入れ直す */
class FavoriteReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            if (!isAppContextReady()) AppContext.init(context)
            FavoriteReminders.restore(context)
            return
        }
        val title = intent.getStringExtra(FavoriteReminders.EXTRA_TITLE) ?: return
        val body = intent.getStringExtra(FavoriteReminders.EXTRA_BODY) ?: ""
        val id = intent.getStringExtra(FavoriteReminders.EXTRA_ID) ?: title
        LocalNotifier.show(context, title, body, channel = LocalNotifier.CHANNEL_REMINDER, id = id.hashCode())
    }

    private fun isAppContextReady(): Boolean = runCatching { AppContext.context }.isSuccess
}
