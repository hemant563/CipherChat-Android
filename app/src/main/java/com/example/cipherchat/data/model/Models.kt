package com.example.cipherchat.data.model

import com.google.firebase.firestore.PropertyName
import com.google.gson.annotations.SerializedName

// --- USER & SETTINGS ---
data class User(
    @SerializedName("_id")
    @get:PropertyName("_id")
    @PropertyName("_id")
    val id: String = "",
    val username: String = "",
    val email: String? = null,
    val authEmail: String? = null,
    val displayName: String? = null,
    val avatar: String? = null,
    val bio: String? = null,
    val publicKey: String? = null,
    val isVerified: Boolean = false,
    val verifiedTier: String = "none", // "admin", "yearly", "monthly", "none"
    val isPremium: Boolean = false,
    val trustedDevices: List<TrustedDevice> = emptyList(),
    val settings: UserSettings = UserSettings(),
    val chatPin: String? = null,
    val phoneNumber: String? = null,
    val isOnline: Boolean = false,
    val lastSeen: String? = null
) {
    fun getEffectiveName(): String = displayName.takeIf { !it.isNull_or_empty() } ?: username

    private fun String?.isNull_or_empty(): Boolean = this == null || this.isBlank()
}

fun parseAvatarModel(avatarUrl: String?): Any? {
    if (avatarUrl.isNullOrBlank()) return null
    if (avatarUrl.startsWith("data:image")) {
        return try {
            val base64Data = avatarUrl.substringAfter(",")
            android.util.Base64.decode(base64Data, android.util.Base64.NO_WRAP)
        } catch (e: Exception) {
            avatarUrl
        }
    }
    return avatarUrl
}

data class TrustedDevice(
    val id: String? = null,
    val name: String = "Unknown Device",
    val location: String = "Unknown Location",
    val lastActive: String = ""
)

data class UserSettings(
    val privacy: PrivacySettings = PrivacySettings(),
    val notifications: NotificationSettings = NotificationSettings()
)

data class PrivacySettings(
    val hideActiveStatus: Boolean = false,
    val readReceipts: Boolean = true
)

data class NotificationSettings(
    val vibrate: Boolean = true,
    val inAppAlerts: Boolean = true
)

// --- MESSAGES & CHATS ---
data class Message(
    @SerializedName("_id")
    @get:PropertyName("_id")
    @PropertyName("_id")
    val id: String = "",
    val conversationId: String = "",
    val sender: User = User(),
    val type: String = "text", // "text", "image", "system"
    val content: String = "",
    val readBy: List<ReadReceipt> = emptyList(),
    val deletedFor: List<String> = emptyList(),
    val iv: String? = null,
    val encryptedKeys: Map<String, String>? = null,
    val createdAt: String = ""
) {
    fun isImageMessage(): Boolean {
        return type == "image" ||
                content.startsWith("![Image](") ||
                content.startsWith("http://") ||
                content.startsWith("https://") ||
                content.startsWith("data:image/")
    }

    fun getImageUrl(): String? {
        if (!isImageMessage()) return null
        val trimmed = content.trim()
        if (trimmed.startsWith("![Image](")) {
            val start = trimmed.indexOf("(") + 1
            val end = trimmed.lastIndexOf(")")
            if (start > 0 && end > start) {
                return trimmed.substring(start, end)
            }
        }
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("data:image/")) {
            return trimmed
        }
        return if (type == "image") trimmed else null
    }
}

data class ReadReceipt(
    val user: String = "",
    val readAt: String = ""
)

data class ChatConversation(
    @SerializedName("_id")
    @get:PropertyName("_id")
    @PropertyName("_id")
    val id: String = "",
    val isGroupChat: Boolean = false,
    val name: String? = "Direct Message",
    val avatar: String? = null,
    val createdBy: String = "",
    val isAdminOnlyMessaging: Boolean = false,
    val participants: List<User> = emptyList(),
    val participantIds: List<String> = emptyList(),
    val lastMessage: Message? = null,
    val unreadCount: Int = 0,
    val lockedBy: List<String> = emptyList(),
    val typingUsers: List<String> = emptyList(),
    val autoDeleteMode: String = "midnight", // "midnight", "after_view"
    val clearedBy: List<String> = emptyList(),
    val clearedTimestamps: Map<String, String> = emptyMap(),
    val updatedAt: String = "",
    val createdAt: String = ""
) {
    fun getTitle(currentUserId: String): String {
        if (isGroupChat || (!name.isNullOrBlank() && name != "Direct Message")) {
            return name?.takeIf { it.isNotBlank() } ?: "Group Chat"
        }
        val friend = participants.firstOrNull { it.id != currentUserId }
        return friend?.getEffectiveName()?.takeIf { it.isNotBlank() } ?: "Cipher User"
    }

    fun getAvatarUrl(currentUserId: String): String? {
        if (isGroupChat || (!name.isNullOrBlank() && name != "Direct Message")) {
            return avatar
        }
        val friend = participants.firstOrNull { it.id != currentUserId }
        return friend?.avatar
    }

    fun getFriendUser(currentUserId: String): User? {
        return if (isGroupChat) null else participants.firstOrNull { it.id != currentUserId }
    }
}

// --- COMMUNITIES & GROUPS ---
data class Group(
    @SerializedName("_id")
    @get:PropertyName("_id")
    @PropertyName("_id")
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = "General",
    val avatar: String? = null,
    val createdBy: String = "",
    val membersCount: Int = 1,
    val members: List<String> = emptyList(),
    val isAdminOnlyMessaging: Boolean = false,
    val isAdminApprovalRequired: Boolean = false,
    val isJoined: Boolean = false
)

// --- CALL RECORDS ---
data class CallRecord(
    @SerializedName("_id")
    @get:PropertyName("_id")
    @PropertyName("_id")
    val id: String = "",
    val caller: User = User(),
    val recipient: User = User(),
    val type: String = "audio", // "audio", "video"
    val status: String = "missed", // "incoming", "outgoing", "missed"
    val duration: String = "00:00",
    val timestamp: String = ""
)

// --- AUTH DTOs ---
data class SendOtpRequest(val email: String)
data class VerifyOtpRequest(val email: String, val otp: String)
data class LoginRequest(val username: String, val password: String)
data class RegisterRequest(
    val username: String,
    val password: String,
    val email: String,
    val displayName: String
)
data class ResetPasswordRequest(val email: String)
data class RefreshTokenRequest(val refreshToken: String)

data class AuthResponse(
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val user: User? = null,
    val message: String? = null
)

data class CheckUsernameResponse(
    val available: Boolean = false,
    val message: String? = null
)

// --- CONTACTS DTOs ---
data class AddContactRequest(val username: String)

data class ContactRequestItem(
    @SerializedName("_id")
    @get:PropertyName("_id")
    @PropertyName("_id")
    val id: String = "",
    val recipientId: String = "",
    val sender: User = User(),
    val recipient: User = User(),
    val status: String = "pending",
    val createdAt: String = ""
)

// --- GROUPS DTOs ---
data class CreateGroupRequest(
    val name: String,
    val description: String,
    val category: String,
    val isAdminOnlyMessaging: Boolean,
    val isAdminApprovalRequired: Boolean
)

// --- PIN DTOs ---
data class ChatPinSetupRequest(val pin: String, val oldPin: String? = null)
data class ChatPinVerifyRequest(val pin: String)
data class ChatPinVerifyResponse(val success: Boolean, val message: String? = null)
data class ToggleLockResponse(val isLocked: Boolean)

// --- AI DTOs ---
data class SmartRepliesRequest(val messages: List<String>)
data class SmartRepliesResponse(val suggestions: List<String> = emptyList())

// --- PAYMENT DTOs ---
data class CreateOrderRequest(val plan: String) // "monthly" or "yearly"
data class CreateOrderResponse(
    val orderId: String = "",
    val amount: Int = 0,
    val currency: String = "INR",
    val keyId: String = ""
)

data class VerifyPaymentRequest(
    val razorpay_order_id: String,
    val razorpay_payment_id: String,
    val razorpay_signature: String
)

data class VerifyPaymentResponse(
    val success: Boolean = false,
    val message: String? = null
)

// --- MEDIA DTOs ---
data class FileUploadResponse(
    val url: String = "",
    val message: String? = null
)
