package college.hlab.collegeapp.domain

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** コーヒーチャット（1on1）申請 */
@Serializable
data class CoffeeChatRequest(
    val id: String,
    val requesterId: String,
    val recipientId: String,
    val status: Status,
    val message: String? = null,
    val createdAt: String,
    val respondedAt: String? = null,
    val requester: ResidentRef,
    val recipient: ResidentRef,
) {
    @Serializable
    enum class Status(val label: String) {
        @SerialName("pending") pending("返事待ち"),
        @SerialName("accepted") accepted("承諾"),
        @SerialName("declined") declined("見送り"),
        @SerialName("cancelled") cancelled("取り消し"),
    }

    @Serializable
    enum class Action {
        @SerialName("accept") accept,
        @SerialName("decline") decline,
        @SerialName("cancel") cancel,
    }

    /** 自分から見た相手 */
    fun counterpart(myId: String): ResidentRef = if (requesterId == myId) recipient else requester
}
