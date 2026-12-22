package college.hlab.collegeapp.infrastructure.notifications

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.app.AppContext
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.infrastructure.config.AppConfig
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.registerDevice
import college.hlab.collegeapp.infrastructure.network.unregisterDevice
import college.hlab.collegeapp.infrastructure.persistence.Defaults
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * プッシュ通知（FCM）。通知の許可を求め、FCM の登録トークンを新 API（`/devices`、environment は "fcm"）に登録する。
 * 通知はサーバーが送る（コヒチャの申請・承諾、文通の手紙、気になるのマッチ、ひま募集への参加）。
 * 開いた通知の `screen` は `pendingScreen` に入れ、`RootView` がそのタブを開く。
 *
 * Firebase の設定ファイル（app/google-services.json）が無いビルドでは FirebaseApp が無いので、何もしない
 */
class PushRegistrar private constructor() {
    companion object {
        val shared = PushRegistrar()
        private const val REGISTERED_KEY = "push.registered"
    }

    /** 通知を開いたときに出す画面（`RootView` が読んだら null に戻す） */
    var pendingScreen by mutableStateOf<String?>(null)

    /** 通知の許可を求める（`MainActivity` が用意する） */
    var requestPermission: (suspend () -> Boolean)? = null

    private var deviceToken: String? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val firebaseAvailable: Boolean
        get() = FirebaseApp.getApps(AppContext.context).isNotEmpty()

    /** ログイン後に呼ぶ。許可されたら FCM の登録トークンを取って登録する */
    suspend fun start() {
        val granted = requestPermission?.invoke() ?: false
        if (!granted || AppConfig.useMockAPI || !firebaseAvailable) return
        val token = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull() ?: return
        deviceToken = token
        register()
    }

    /** FCM がトークンを作り直したとき（`CollegeMessagingService.onNewToken`） */
    fun didRegister(token: String) {
        deviceToken = token
        scope.launch { register() }
    }

    /** 同じ人・同じトークンで登録済みなら送らない */
    private suspend fun register() {
        val token = deviceToken ?: return
        val userId = AuthStore.shared.user?.id ?: return
        val key = "$userId:$token:${AppConfig.pushEnvironment}"
        if (Defaults.prefs.getString(REGISTERED_KEY, null) == key) return
        try {
            CollegeAPI.registerDevice(token, AppConfig.pushEnvironment)
            Defaults.prefs.edit().putString(REGISTERED_KEY, key).apply()
        } catch (_: Exception) {
            // 次の起動で登録し直す
        }
    }

    /** ログアウトの前に呼ぶ（セッションが消えると削除を送れないため） */
    suspend fun unregister() {
        Defaults.prefs.edit().remove(REGISTERED_KEY).apply()
        val token = deviceToken ?: return
        runCatching { CollegeAPI.unregisterDevice(token) }
    }
}

/** FCM のトークン更新と、アプリ表示中に届いた通知を受ける（アプリが裏にあるときは OS が通知を出す） */
class CollegeMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        CoroutineScope(Dispatchers.Main).launch { PushRegistrar.shared.didRegister(token) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["body"] ?: ""
        LocalNotifier.show(applicationContext, title, body, screen = message.data["screen"])
    }
}
