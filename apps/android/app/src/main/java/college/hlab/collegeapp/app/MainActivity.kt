package college.hlab.collegeapp.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.infrastructure.auth.GoogleAuth
import college.hlab.collegeapp.infrastructure.config.LaunchArgs
import college.hlab.collegeapp.infrastructure.notifications.PushRegistrar
import college.hlab.collegeapp.presentation.login.LoginView
import college.hlab.collegeapp.presentation.root.RootView
import college.hlab.collegeapp.presentation.shared.LocalToast
import college.hlab.collegeapp.presentation.shared.ToastCenter
import college.hlab.collegeapp.presentation.theme.CollegeTheme
import college.hlab.collegeapp.presentation.theme.Theme
import kotlinx.coroutines.CompletableDeferred

class MainActivity : ComponentActivity() {
    /** Google の同意画面など（GoogleAuth.resolver から使う） */
    private var pendingIntentResult: CompletableDeferred<ActivityResult>? = null
    private val intentSenderLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        pendingIntentResult?.complete(it)
        pendingIntentResult = null
    }

    /** 通知の許可（Android 13 以降） */
    private var pendingPermission: CompletableDeferred<Boolean>? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingPermission?.complete(it)
        pendingPermission = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LaunchArgs.load(intent)
        handleNotificationIntent(intent)
        enableEdgeToEdge()

        GoogleAuth.resolver = { sender ->
            val deferred = CompletableDeferred<ActivityResult>()
            pendingIntentResult = deferred
            intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
            deferred.await()
        }
        PushRegistrar.shared.requestPermission = {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            ) {
                true
            } else {
                val deferred = CompletableDeferred<Boolean>()
                pendingPermission = deferred
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                deferred.await()
            }
        }

        val auth = AuthStore.shared
        setContent {
            val toast = remember { ToastCenter() }
            CollegeTheme {
                CompositionLocalProvider(LocalToast provides toast) {
                    LaunchedEffect(Unit) { auth.restore() }
                    // アプリ全体がログイン必須。一度ログインすれば保存したセッションから復元されるので、以後この画面は出ない
                    when {
                        auth.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Theme.primary)
                        }
                        auth.isSignedIn -> RootView()
                        else -> LoginView()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    /** 通知を開いて起動したときは、その機能のタブを開く（`screen` は FCM の data / ローカル通知の extra） */
    private fun handleNotificationIntent(intent: Intent?) {
        intent?.getStringExtra("screen")?.let { PushRegistrar.shared.pendingScreen = it }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            GoogleAuth.resolver = null
            PushRegistrar.shared.requestPermission = null
        }
    }
}
