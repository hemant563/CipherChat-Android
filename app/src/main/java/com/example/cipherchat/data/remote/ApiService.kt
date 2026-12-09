package com.example.cipherchat.data.remote

import com.example.cipherchat.data.model.*
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.*

interface ApiService {

    // --- AUTH ---
    @POST("auth/send-otp")
    suspend fun sendOtp(@Body request: SendOtpRequest): Response<AuthResponse>

    @POST("auth/verify-otp")
    suspend fun verifyOtp(@Body request: VerifyOtpRequest): Response<AuthResponse>

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<AuthResponse>

    @GET("auth/check-username")
    suspend fun checkUsername(@Query("username") username: String): Response<CheckUsernameResponse>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<AuthResponse>

    @POST("auth/refresh-token")
    suspend fun refreshToken(@Body request: RefreshTokenRequest): Response<AuthResponse>

    @POST("auth/logout")
    suspend fun logout(): Response<AuthResponse>

    // --- USERS ---
    @GET("users/me")
    suspend fun getProfile(): Response<User>

    @PATCH("users/me")
    suspend fun updateProfile(@Body body: Map<String, String?>): Response<User>

    @PATCH("users/me/settings")
    suspend fun updateSettings(@Body settings: UserSettings): Response<User>

    @POST("users/chat-pin/setup")
    suspend fun setupChatPin(@Body request: ChatPinSetupRequest): Response<ChatPinVerifyResponse>

    @POST("users/chat-pin/verify")
    suspend fun verifyChatPin(@Body request: ChatPinVerifyRequest): Response<ChatPinVerifyResponse>

    @POST("users/block/{userId}")
    suspend fun blockUser(@Path("userId") userId: String): Response<AuthResponse>

    // --- CONTACTS ---
    @POST("contacts/request")
    suspend fun sendContactRequest(@Body request: AddContactRequest): Response<AuthResponse>

    @GET("contacts/requests")
    suspend fun getPendingContactRequests(): Response<List<ContactRequestItem>>

    @POST("contacts/accept/{id}")
    suspend fun acceptContactRequest(@Path("id") requestId: String): Response<AuthResponse>

    @POST("contacts/reject/{id}")
    suspend fun rejectContactRequest(@Path("id") requestId: String): Response<AuthResponse>

    @GET("contacts/list")
    suspend fun getContactsList(): Response<List<User>>

    // --- CHATS ---
    @GET("chats")
    suspend fun getConversations(): Response<List<ChatConversation>>

    @GET("chats/{id}/messages")
    suspend fun getMessages(
        @Path("id") conversationId: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50
    ): Response<List<Message>>

    @POST("chats/{id}/toggle-lock")
    suspend fun toggleChatLock(@Path("id") conversationId: String): Response<ToggleLockResponse>

    @DELETE("chats/{id}/messages")
    suspend fun clearChatHistory(@Path("id") conversationId: String): Response<AuthResponse>

    @DELETE("chats/messages/{messageId}")
    suspend fun deleteMessage(@Path("messageId") messageId: String): Response<AuthResponse>

    // --- GROUPS / COMMUNITIES ---
    @GET("groups/explore")
    suspend fun getExploreGroups(): Response<List<Group>>

    @POST("groups")
    suspend fun createGroup(@Body request: CreateGroupRequest): Response<Group>

    @POST("groups/{id}/join")
    suspend fun joinGroup(@Path("id") groupId: String): Response<Group>

    // --- CALLS ---
    @GET("calls/history")
    suspend fun getCallHistory(): Response<List<CallRecord>>

    // --- AI ---
    @POST("ai/smart-replies")
    suspend fun getSmartReplies(@Body request: SmartRepliesRequest): Response<SmartRepliesResponse>

    // --- PAYMENT ---
    @POST("payment/create-order")
    suspend fun createPaymentOrder(@Body request: CreateOrderRequest): Response<CreateOrderResponse>

    @POST("payment/verify")
    suspend fun verifyPayment(@Body request: VerifyPaymentRequest): Response<VerifyPaymentResponse>

    // --- MEDIA ---
    @Multipart
    @POST("media/upload")
    suspend fun uploadMedia(@Part file: MultipartBody.Part): Response<FileUploadResponse>
}
