package college.hlab.collegeapp.infrastructure.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import college.hlab.collegeapp.app.AppContext
import college.hlab.collegeapp.domain.LaundryMachine
import college.hlab.collegeapp.infrastructure.persistence.Defaults
import java.util.Date

/**
 * 自分が開始したランドリーの終了通知（端末内のローカル通知。サーバーは使わない）。
 * 開始したら終了予定時刻に予約し、取り出した・状態を変えたら取り消す。一覧を読むたびに突き合わせる
 * （ほかの人が「取り出した」を押した場合など）。
 *
 * お気に入りの通知（`FavoriteReminders`）とは別の受け手・別の保存先にしてあり、互いの予約を取り消さない
 */
object LaundryReminders {
    private const val ACTION_PREFIX = "laundry-"
    /** 予約中の通知（再起動後に入れ直す・取り消し用）。保存形式: 機械 id \t 時刻(ms) \t 本文 */
    private const val STORE_KEY = "laundryReminders.scheduled"

    internal const val EXTRA_MACHINE_ID = "machineId"
    internal const val EXTRA_BODY = "body"
    const val TITLE = "ランドリー"
    /** 通知を開いたときに移るタブ（`RootView` が見る） */
    const val SCREEN = "laundry"

    private data class Reminder(val machineId: String, val date: Date, val body: String)

    /** 一覧を読んだ後: 自分が使用中で終了前の機械だけを予約し、ほかは取り消す */
    fun reconcile(machines: List<LaundryMachine>) {
        val context = AppContext.context
        val now = Date()
        val wanted = machines.mapNotNull { reminder(it, now) }.associateBy { it.machineId }
        val current = stored().associateBy { it.machineId }
        current.values.filter { wanted[it.machineId] != it }.forEach { cancel(context, it.machineId) }
        wanted.values.filter { current[it.machineId] != it }.forEach { schedule(context, it) }
        save(wanted.values)
    }

    /** 1 台が変わったとき（開始・取り出し・状態変更） */
    fun update(machine: LaundryMachine) {
        val context = AppContext.context
        val others = stored().filter { it.machineId != machine.id }
        cancel(context, machine.id)
        val next = reminder(machine, Date())
        if (next != null) schedule(context, next)
        save(others + listOfNotNull(next))
    }

    /** 端末の再起動後に、保存しておいた予約を入れ直す */
    internal fun restore(context: Context) {
        val now = Date()
        stored().filter { it.date.after(now) }.forEach { schedule(context, it) }
    }

    private fun reminder(machine: LaundryMachine, now: Date): Reminder? {
        if (!machine.startedByMe || machine.effectiveStatus(now) != LaundryMachine.Status.active) return null
        val end = machine.finishedDate ?: return null
        return Reminder(machine.id, end, "${machine.displayName}（${machine.room.label}）が終わりました。取り出しましょう")
    }

    private fun save(reminders: Collection<Reminder>) {
        Defaults.prefs.edit().putStringSet(STORE_KEY, reminders.map { encode(it) }.toSet()).apply()
    }

    private fun stored(): List<Reminder> =
        (Defaults.prefs.getStringSet(STORE_KEY, null) ?: emptySet()).mapNotNull { decode(it) }

    private fun schedule(context: Context, reminder: Reminder) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = pendingIntent(context, reminder.machineId, reminder.body)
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

    private fun cancel(context: Context, machineId: String) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context, machineId, ""))
    }

    // 取り消しでも同じものと見なされるよう、action（機械 id）とリクエストコードで見分ける（extras は比較されない）
    private fun pendingIntent(context: Context, machineId: String, body: String): PendingIntent {
        val intent = Intent(context, LaundryReminderReceiver::class.java).apply {
            action = ACTION_PREFIX + machineId
            putExtra(EXTRA_MACHINE_ID, machineId)
            putExtra(EXTRA_BODY, body)
        }
        return PendingIntent.getBroadcast(
            context, (ACTION_PREFIX + machineId).hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun encode(r: Reminder) =
        listOf(r.machineId, r.date.time.toString(), r.body).joinToString("\t") { it.replace("\t", " ") }

    private fun decode(s: String): Reminder? {
        val p = s.split("\t")
        if (p.size != 3) return null
        val time = p[1].toLongOrNull() ?: return null
        return Reminder(p[0], Date(time), p[2])
    }
}

/** 予約した時刻にランドリーの終了通知を出す。端末の再起動後は予約を入れ直す */
class LaundryReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            if (runCatching { AppContext.context }.isFailure) AppContext.init(context)
            LaundryReminders.restore(context)
            return
        }
        val machineId = intent.getStringExtra(LaundryReminders.EXTRA_MACHINE_ID) ?: return
        val body = intent.getStringExtra(LaundryReminders.EXTRA_BODY) ?: return
        LocalNotifier.show(
            context, LaundryReminders.TITLE, body,
            screen = LaundryReminders.SCREEN,
            channel = LocalNotifier.CHANNEL_REMINDER,
            id = ("laundry-" + machineId).hashCode(),
        )
    }
}
