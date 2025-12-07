import kotlinx.serialization.Serializable

@Serializable
data class CreateReportDTO(
    val reportedUserId: Int? = null,
    val reportedPostId: Int? = null,
    val reportedCommentId: Int? = null,
    val reason: String
)