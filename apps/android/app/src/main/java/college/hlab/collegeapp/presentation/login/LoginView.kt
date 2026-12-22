package college.hlab.collegeapp.presentation.login

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import college.hlab.collegeapp.application.AuthStore
import college.hlab.collegeapp.infrastructure.config.AppConfig
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import college.hlab.collegeapp.presentation.theme.DS
import college.hlab.collegeapp.presentation.theme.SocialTheme
import kotlinx.coroutines.launch

/** Web 版 `LoginScreen.tsx` の移植 */
@Composable
fun LoginView(modifier: Modifier = Modifier) = SocialTheme { LoginContent(modifier) }

@Composable
private fun LoginContent(modifier: Modifier) {
    val auth = AuthStore.shared
    val scope = rememberCoroutineScope()
    var signingIn by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxSize().background(DS.background).padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("COLLEGE APP", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = DS.text)
        Text(
            "SHIMOKITA COLLEGE の寮生専用。${AppConfig.allowedDomain} の Google アカウントでログインします",
            fontSize = 15.sp,
            color = DS.textSecondary,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        auth.authError?.let {
            Text(
                it,
                fontSize = 13.sp,
                color = DS.accent,
                modifier = Modifier
                    .background(DS.raised, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        OutlinedButton(
            onClick = {
                scope.launch {
                    signingIn = true
                    auth.signInWithGoogle()
                    signingIn = false
                }
            },
            enabled = !signingIn,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(0.5.dp, DS.hairline),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = DS.raised),
            modifier = Modifier.fillMaxWidth().height(44.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                GoogleMark()
                Text(
                    if (signingIn) "ログイン中" else "Google でログイン",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = DS.text,
                )
            }
        }
    }
}

/** Google の 4 色マーク */
@Composable
private fun GoogleMark() {
    val colors = listOf(Color(0xFFEA4335), Color(0xFFFBBC05), Color(0xFF34A853), Color(0xFF4285F4))
    Canvas(Modifier.size(18.dp)) {
        val stroke = 4.dp.toPx()
        colors.forEachIndexed { i, color ->
            drawArc(
                color = color,
                startAngle = -45f + i * 90f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke),
            )
        }
    }
}
