package college.hlab.collegeapp.domain

/** 「ひま」の表明 */
data class AvailabilityEntry(
    val id: String,
    val user_id: String,
    val display_name: String,
    val message: String,
    val expires_at: String,
    val created_at: String,
)

/** 「誘う」 */
data class AvailabilityInvite(
    val id: String,
    val inviter_id: String,
    val inviter_name: String,
    val message: String,
    val created_at: String,
)
