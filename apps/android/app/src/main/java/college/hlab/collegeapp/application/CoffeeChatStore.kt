package college.hlab.collegeapp.application

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import college.hlab.collegeapp.domain.CoffeeChatRequest
import college.hlab.collegeapp.infrastructure.network.CoffeeChatBox
import college.hlab.collegeapp.infrastructure.network.CollegeAPI
import college.hlab.collegeapp.infrastructure.network.coffeeChatRequests
import college.hlab.collegeapp.infrastructure.network.createCoffeeChatRequest
import college.hlab.collegeapp.infrastructure.network.respondCoffeeChatRequest
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** コーヒーチャット（1on1）申請の送受信 */
class CoffeeChatStore {
    var received by mutableStateOf<List<CoffeeChatRequest>>(emptyList())
        private set
    var sent by mutableStateOf<List<CoffeeChatRequest>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    val pendingReceivedCount: Int get() = received.count { it.status == CoffeeChatRequest.Status.pending }

    /** 相手との間に返事待ちの申請があるか（同一ペアの pending は API 側で重複禁止） */
    fun pendingRequest(residentId: String): CoffeeChatRequest? =
        (sent + received).firstOrNull {
            it.status == CoffeeChatRequest.Status.pending && (it.recipientId == residentId || it.requesterId == residentId)
        }

    suspend fun load() {
        error = null
        try {
            coroutineScope {
                val r = async { CollegeAPI.coffeeChatRequests(CoffeeChatBox.received) }
                val s = async { CollegeAPI.coffeeChatRequests(CoffeeChatBox.sent) }
                received = r.await()
                sent = s.await()
            }
        } catch (e: Exception) {
            error = e.message
        }
        loading = false
    }

    suspend fun send(residentId: String, message: String) {
        val trimmed = message.trim()
        val created = CollegeAPI.createCoffeeChatRequest(residentId, trimmed.ifEmpty { null })
        sent = listOf(created) + sent
    }

    suspend fun respond(request: CoffeeChatRequest, action: CoffeeChatRequest.Action) {
        val updated = CollegeAPI.respondCoffeeChatRequest(request.id, action)
        received = received.map { if (it.id == updated.id) updated else it }
        sent = sent.map { if (it.id == updated.id) updated else it }
    }
}
