package com.example.devspot.data

import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

data class LoginRequest(
    val email: String,
    val password: String
)

data class RegisterRequest(
    val email: String,
    val password: String,
    val fullName: String,
    val role: String,
    val githubUrl: String? = null,
    val companyName: String? = null
)

data class ForgotPasswordRequest(
    val email: String
)

data class ResetPasswordRequest(
    val email: String,
    val token: String,
    val newPassword: String
)

data class LoginResponse(
    val userId: Int,
    val email: String,
    val fullName: String,
    val role: String,
    val token: String? = null,
    val companyName: String? = null
)

data class CreatorDto(
    val userId: Int,
    val fullName: String,
    val headline: String? = null,
    val school: String? = null,
    val location: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val skills: String? = null,
    val bio: String? = null,
    val major: String? = null,
    val githubUrl: String? = null,
    val portfolioUrl: String? = null
)

data class ProjectDto(
    val projectId: Int,
    val creatorId: Int,
    val title: String,
    val tagline: String? = null,
    val description: String? = null,
    val repositoryUrl: String? = null,
    val demoUrl: String? = null,
    val coverImageUrl: String? = null,
    val location: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationPrivacy: String? = "Area",
    val status: String? = "Published",
    val createdAt: String? = null
) {
    val safeLocationPrivacy: String get() = locationPrivacy ?: "Area"
    val safeStatus: String get() = status ?: "Published"
}

data class CreateProjectRequest(
    val creatorId: Int,
    val title: String,
    val tagline: String? = null,
    val description: String? = null,
    val repositoryUrl: String? = null,
    val demoUrl: String? = null,
    val coverImageUrl: String? = null,
    val location: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationPrivacy: String? = "Area",
    val status: String? = "Published"
)

data class UpdateProjectRequest(
    val creatorId: Int,
    val title: String,
    val tagline: String? = null,
    val description: String? = null,
    val repositoryUrl: String? = null,
    val demoUrl: String? = null,
    val coverImageUrl: String? = null,
    val location: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationPrivacy: String? = "Area",
    val status: String? = "Published"
)

data class MessageDto(
    val messageId: Long,
    val senderId: Int,
    val receiverId: Int,
    val content: String,
    val isRead: Boolean,
    val sentAt: String? = null,
    val senderName: String? = null,
    val receiverName: String? = null
)

data class SendMessageRequest(
    val senderId: Int,
    val receiverId: Int,
    val content: String
)

data class InterviewDto(
    val invitationId: Int,
    val recruiterId: Int,
    val creatorId: Int,
    val projectId: Int? = null,
    val scheduledAt: String? = null,
    val location: String? = null,
    val salaryOffer: String? = null,
    val note: String? = null,
    val status: String? = "Pending",
    val createdAt: String? = null,
    val recruiterName: String? = null,
    val creatorName: String? = null,
    val projectTitle: String? = null
) {
    val safeStatus: String get() = status ?: "Pending"
}

data class CreateInterviewRequest(
    val recruiterId: Int,
    val creatorId: Int,
    val projectId: Int? = null,
    val scheduledAt: String? = null,
    val location: String? = null,
    val salaryOffer: String? = null,
    val note: String? = null
)

data class UpdateInterviewStatusRequest(
    val status: String,
    val proposedScheduledAt: String? = null,
    val note: String? = null
)

data class ProjectCommentDto(
    val commentId: Int,
    val projectKey: String,
    val userId: Int? = null,
    val authorName: String,
    val authorRole: String,
    val content: String,
    val createdAt: String? = null
)

data class CreateProjectCommentRequest(
    val userId: Int? = null,
    val authorName: String,
    val authorRole: String,
    val content: String
)

data class ProjectReviewDto(
    val reviewId: Int,
    val projectKey: String,
    val userId: Int? = null,
    val authorName: String,
    val authorRole: String,
    val rating: Double,
    val comment: String,
    val createdAt: String? = null
)

data class CreateProjectReviewRequest(
    val userId: Int? = null,
    val authorName: String,
    val authorRole: String,
    val rating: Double,
    val comment: String
)

data class UploadImageResponse(
    val url: String,
    val fileName: String? = null
)

interface DevSpotApi {
    @Multipart
    @POST("api/uploads/project-image")
    suspend fun uploadProjectImage(@Part file: MultipartBody.Part): Response<UploadImageResponse>
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<LoginResponse>

    @POST("api/auth/forgot-password")
    suspend fun forgotPassword(@Body request: ForgotPasswordRequest): Response<Any>

    @POST("api/auth/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<Any>

    @GET("api/creators")
    suspend fun getCreators(): Response<List<CreatorDto>>

    @GET("api/creators/{userId}")
    suspend fun getCreatorById(@Path("userId") userId: Int): Response<CreatorDto>

    @GET("api/projects")
    suspend fun getAllProjects(): Response<List<ProjectDto>>

    @GET("api/projects/creator/{creatorId}")
    suspend fun getCreatorProjects(@Path("creatorId") creatorId: Int): Response<List<ProjectDto>>

    @GET("api/projects/{id}")
    suspend fun getProjectDetail(@Path("id") id: Int): Response<ProjectDto>

    @POST("api/projects")
    suspend fun createProject(@Body request: CreateProjectRequest): Response<ProjectDto>

    @PUT("api/projects/{id}")
    suspend fun updateProject(@Path("id") id: Int, @Body request: UpdateProjectRequest): Response<Any>

    @DELETE("api/projects/{id}")
    suspend fun deleteProject(@Path("id") id: Int, @Query("creatorId") creatorId: Int): Response<Any>

    @GET("api/messages/{userId}")
    suspend fun getUserMessages(@Path("userId") userId: Int): Response<List<MessageDto>>

    @POST("api/messages/{userId}/read")
    suspend fun markMessagesRead(
        @Path("userId") userId: Int,
        @Query("senderId") senderId: Int
    ): Response<Any>

    @POST("api/messages")
    suspend fun sendMessage(@Body request: SendMessageRequest): Response<MessageDto>

    @GET("api/interviews/user/{userId}")
    suspend fun getUserInterviews(@Path("userId") userId: Int): Response<List<InterviewDto>>

    @GET("api/interviews/{id}")
    suspend fun getInterviewById(@Path("id") id: Int): Response<InterviewDto>

    @POST("api/interviews")
    suspend fun createInterview(@Body request: CreateInterviewRequest): Response<InterviewDto>

    @PUT("api/interviews/{id}/status")
    suspend fun updateInterviewStatus(@Path("id") id: Int, @Body request: UpdateInterviewStatusRequest): Response<Any>

    @GET("api/projects/{projectKey}/comments")
    suspend fun getProjectComments(@Path("projectKey") projectKey: String): Response<List<ProjectCommentDto>>

    @POST("api/projects/{projectKey}/comments")
    suspend fun createProjectComment(
        @Path("projectKey") projectKey: String,
        @Body request: CreateProjectCommentRequest
    ): Response<ProjectCommentDto>

    @GET("api/projects/{projectKey}/reviews")
    suspend fun getProjectReviews(@Path("projectKey") projectKey: String): Response<List<ProjectReviewDto>>

    @POST("api/projects/{projectKey}/reviews")
    suspend fun createProjectReview(
        @Path("projectKey") projectKey: String,
        @Body request: CreateProjectReviewRequest
    ): Response<ProjectReviewDto>
}
