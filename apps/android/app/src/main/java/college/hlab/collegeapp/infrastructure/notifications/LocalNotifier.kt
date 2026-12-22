package college.hlab.collegeapp.infrastructure.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import college.hlab.collegeapp.R
import college.hlab.collegeapp.app.MainActivity

/** 端末内の通知を出す（プッシュ通知をアプリ表示中に受けたとき・お気に入りのリマインド・ランドリーの終了） */
object LocalNotifier {
    /** サーバーからのプッシュ通知（コヒチャ・文通など） */
    const val CHANNEL_DEFAULT = "default"
    /** お気に入りイベントのリマインドとランドリーの終了通知（端末内で予約） */
    const val CHANNEL_REMINDER = "reminder"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DEFAULT, "お知らせ", NotificationManager.IMPORTANCE_HIGH),
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_REMINDER, "リマインド（お気に入り・ランドリー）", NotificationManager.IMPORTANCE_HIGH),
        )
    }

    /** 通知を出す。`screen` を渡すと、開いたときにそのタブへ移る（`MainActivity.handleNotificationIntent`） */
    fun show(
        context: Context,
        title: String,
        body: String,
        screen: String? = null,
        channel: String = CHANNEL_DEFAULT,
        id: Int = (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        ) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (screen != null) putExtra("screen", screen)
        }
        val pending = PendingIntent.getActivity(
            context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
