package college.hlab.collegeapp.presentation.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Web 版 `Toast.tsx` の移植。2 秒で自動的に消える。画面からは `LocalToast.current.show("…")` で出す */
class ToastCenter {
    var message by mutableStateOf("")
        private set
    var visible by mutableStateOf(false)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var hideJob: Job? = null

    fun show(message: String) {
        this.message = message
        visible = true
        hideJob?.cancel()
        hideJob = scope.launch {
            delay(2000)
            visible = false
        }
    }
}

val LocalToast = staticCompositionLocalOf<ToastCenter> { error("ToastCenter が渡されていません") }

@Composable
fun ToastView(center: ToastCenter, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = center.visible,
        enter = fadeIn() + slideInVertically { it },
        exit = fadeOut() + slideOutVertically { it },
        modifier = modifier,
    ) {
        Text(
            center.message,
            fontSize = 13.sp,
            // iOS と同じく、ライト・ダークどちらでも白地に黒文字
            color = Color.Black,
            modifier = Modifier
                .padding(bottom = 24.dp)
                .shadow(6.dp, RoundedCornerShape(12.dp))
                .background(Color.White, RoundedCornerShape(12.dp))
                .border(1.dp, Color.Black.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                .padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
}

