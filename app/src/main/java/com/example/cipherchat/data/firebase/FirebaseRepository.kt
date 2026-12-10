package com.example.cipherchat.data.firebase

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.cipherchat.data.local.TokenManager
import com.example.cipherchat.data.model.*
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID

object FirebaseRepository {

    val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    val firestore: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    val currentUserId: String? get() = auth.currentUser?.uid

    // Deterministic Chat Sandbox ID for 1-on-1 Direct Messages
    fun getSandboxedConversationId(userId1: String, userId2: String): String {
        val sorted = listOf(userId1.trim(), userId2.trim()).sorted()
        return "dm_${sorted[0]}_${sorted[1]}"
    }

    // --- AUTHENTICATION ---
    suspend fun registerUser(
        email: String,
        pass: String,
        username: String,
        displayName: String,
        phoneNumber: String? = null
    ): Result<User> {
        return try {
            val normalizedEmail = email.trim().lowercase()
            
            // DO NOT use fake internal email - use real email so Firebase verification links work!
            val authEmail = normalizedEmail

            val result = auth.createUserWithEmailAndPassword(authEmail, pass).await()
            val uid = result.user?.uid ?: throw Exception("Auth failed")

            // Wait for verification email dispatch to finish
            result.user?.sendEmailVerification()?.await()

            val newUser = User(
                id = uid,
                username = username.trim(),
                email = normalizedEmail,
                authEmail = authEmail,
                displayName = displayName.ifBlank { username },
                phoneNumber = phoneNumber?.trim()
            )

            firestore.collection("users").document(uid).set(newUser).await()
            Result.success(newUser)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun loginUser(emailOrUsername: String, pass: String): Result<User> {
        val identifier = emailOrUsername.trim()
        return try {
            // 1. If user entered an email address, try direct Firebase Auth login first
            if (identifier.contains("@")) {
                try {
                    val authResult = auth.signInWithEmailAndPassword(identifier.lowercase(), pass).await()
                    if (authResult.user?.isEmailVerified == false) {
                        try {
                            authResult.user?.sendEmailVerification()
                        } catch (_: Exception) {}
                        auth.signOut()
                        return Result.failure(Exception("⚠️ Email not verified yet. A fresh verification link has been sent to your email. Please check your inbox and click it."))
                    }
                    val uid = authResult.user?.uid
                    if (uid != null) {
                        val userDoc = firestore.collection("users").document(uid).get().await()
                        val user = userDoc.toObject(User::class.java)?.copy(id = uid)
                            ?: User(id = uid, email = identifier)
                        return Result.success(user)
                    }
                } catch (e: Exception) {
                    if (e.message?.contains("verify your email") == true) {
                        return Result.failure(e)
                    }
                    // Direct auth failed or user is mapped to custom authEmail in Firestore
                }
            }

            // 2. Query Firestore users collection with case-insensitive matching for email, authEmail, or username
            val allUsersSnap = firestore.collection("users").get().await()
            val targetDoc = allUsersSnap.documents.firstOrNull { doc ->
                val uEmail = doc.getString("email") ?: ""
                val uAuthEmail = doc.getString("authEmail") ?: ""
                val uName = doc.getString("username") ?: ""

                if (identifier.contains("@")) {
                    uEmail.equals(identifier, ignoreCase = true) || uAuthEmail.equals(identifier, ignoreCase = true)
                } else {
                    uName.equals(identifier, ignoreCase = true)
                }
            }

            if (targetDoc == null) {
                // Final fallback: try signing in directly with Firebase Auth
                val authResult = auth.signInWithEmailAndPassword(identifier, pass).await()
                if (authResult.user?.isEmailVerified == false) {
                    try {
                        authResult.user?.sendEmailVerification()
                    } catch (_: Exception) {}
                    auth.signOut()
                    return Result.failure(Exception("⚠️ Email not verified yet. A fresh verification link has been sent to your email. Please check your inbox and click it."))
                }
                val uid = authResult.user?.uid ?: throw Exception("User '@$identifier' not found.")
                val userDoc = firestore.collection("users").document(uid).get().await()
                val user = userDoc.toObject(User::class.java)?.copy(id = uid)
                    ?: User(id = uid, email = identifier)
                return Result.success(user)
            }

            val targetAuthEmail = targetDoc.getString("authEmail")
                ?: targetDoc.getString("email")
                ?: identifier

            val result = auth.signInWithEmailAndPassword(targetAuthEmail, pass).await()
            if (result.user?.isEmailVerified == false) {
                try {
                    result.user?.sendEmailVerification()
                } catch (_: Exception) {}
                auth.signOut()
                return Result.failure(Exception("⚠️ Email not verified yet. A fresh verification link has been sent to your email. Please check your inbox and click it."))
            }
            val uid = result.user?.uid ?: throw Exception("Login failed")

            val userDoc = firestore.collection("users").document(uid).get().await()
            val user = userDoc.toObject(User::class.java)?.copy(id = uid)
                ?: targetDoc.toObject(User::class.java)?.copy(id = targetDoc.id)
                ?: User(id = uid)

            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(password: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(Exception("No user logged in"))
        return try {
            val uid = user.uid
            val userDoc = firestore.collection("users").document(uid).get().await()
            val authEmail = userDoc.getString("authEmail") ?: userDoc.getString("email") ?: user.email
            
            if (authEmail.isNullOrBlank()) {
                return Result.failure(Exception("Unable to determine authentication email."))
            }

            // Re-authenticate
            try {
                val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(authEmail, password)
                user.reauthenticate(credential).await()
            } catch (e: com.google.firebase.auth.FirebaseAuthInvalidUserException) {
                return Result.failure(Exception("No user found with these credentials. Account may already be deleted."))
            } catch (e: Exception) {
                return Result.failure(Exception("Incorrect password."))
            }

            // 1. Delete all Call History involving this user
            val callerCalls = firestore.collection("calls").whereEqualTo("callerId", uid).get().await()
            val targetCalls = firestore.collection("calls").whereEqualTo("targetUserId", uid).get().await()
            (callerCalls.documents + targetCalls.documents).map { it.reference }.chunked(500).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            // 2. Delete all Contact Requests
            val sentReqs = firestore.collection("contactRequests").whereEqualTo("sender.id", uid).get().await()
            val recvReqs = firestore.collection("contactRequests").whereEqualTo("recipientId", uid).get().await()
            (sentReqs.documents + recvReqs.documents).map { it.reference }.chunked(500).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }

            // 3. Delete or Leave Chat Conversations
            val convos = firestore.collection("conversations").whereArrayContains("participantIds", uid).get().await()
            for (conv in convos.documents) {
                val isGroup = conv.getBoolean("isGroupChat") ?: false
                if (isGroup) {
                    // Remove user from Group Chat
                    val pIds = conv.get("participantIds") as? List<*> ?: emptyList<Any>()
                    val newPIds = pIds.filter { it != uid }
                    
                    val participants = conv.get("participants") as? List<*> ?: emptyList<Any>()
                    val newParticipants = participants.filter { (it as? Map<*, *>)?.get("id") != uid }

                    conv.reference.update(
                        mapOf(
                            "participants" to newParticipants,
                            "participantIds" to newPIds
                        )
                    ).await()
                } else {
                    // 1-on-1 Direct Message: Delete all messages, then delete conversation
                    val msgs = conv.reference.collection("messages").get().await()
                    msgs.documents.map { it.reference }.chunked(500).forEach { chunk ->
                        val batch = firestore.batch()
                        chunk.forEach { batch.delete(it) }
                        batch.commit().await()
                    }
                    conv.reference.delete().await()
                }
            }

            // Delete user document in Firestore
            firestore.collection("users").document(uid).delete().await()

            // Delete Firebase Auth user
            user.delete().await()
            
            cachedUserProfile = null
            
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resetPassword(email: String): Result<Unit> {
        return try {
            auth.sendPasswordResetEmail(email.trim()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    var cachedUserProfile: User? = null

    suspend fun getCurrentUserProfile(forceRefresh: Boolean = false): User? {
        val uid = currentUserId ?: return null
        if (!forceRefresh) {
            cachedUserProfile?.let { if (it.id == uid) return it }
        }
        return try {
            val doc = firestore.collection("users").document(uid).get().await()
            val user = doc.toObject(User::class.java)?.copy(id = doc.id)
            if (user != null) {
                cachedUserProfile = user
            }
            user
        } catch (e: Exception) {
            null
        }
    }

    fun listenCurrentUserProfile(): Flow<User?> = callbackFlow {
        val uid = currentUserId ?: run {
            trySend(null)
            close()
            return@callbackFlow
        }

        val listener = firestore.collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
                val user = snapshot.toObject(User::class.java)?.copy(id = snapshot.id)
                if (user != null) {
                    cachedUserProfile = user
                    trySend(user)
                }
            }

        awaitClose { listener.remove() }
    }

    fun listenUserProfile(userId: String): Flow<User?> = callbackFlow {
        if (userId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }

        val listener = firestore.collection("users").document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
                val user = snapshot.toObject(User::class.java)?.copy(id = snapshot.id)
                if (user != null) {
                    trySend(user)
                }
            }

        awaitClose { listener.remove() }
    }

    // --- CONTACT REQUESTS ---
    suspend fun sendContactRequest(targetUsername: String): Result<Unit> {
        val currentUid = currentUserId ?: return Result.failure(Exception("Not logged in"))
        return try {
            val query = firestore.collection("users")
                .get()
                .await()

            val targetDoc = query.documents.firstOrNull { doc ->
                val un = doc.getString("username") ?: ""
                un.equals(targetUsername.trim(), ignoreCase = true)
            } ?: return Result.failure(Exception("No account found with username @$targetUsername"))

            val targetUser = targetDoc.toObject(User::class.java)?.copy(id = targetDoc.id)
                ?: return Result.failure(Exception("Invalid user"))

            if (targetUser.id == currentUid) {
                return Result.failure(Exception("You cannot send a contact request to yourself"))
            }

            val currentProfile = getCurrentUserProfile() ?: User(id = currentUid)
            val requestId = UUID.randomUUID().toString()

            val req = ContactRequestItem(
                id = requestId,
                recipientId = targetUser.id,
                sender = currentProfile,
                recipient = targetUser,
                status = "pending",
                createdAt = System.currentTimeMillis().toString()
            )

            // Save to Firestore contactRequests collection
            firestore.collection("contactRequests").document(requestId).set(req).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun listenPendingContactRequests(): Flow<List<ContactRequestItem>> = callbackFlow {
        val uid = currentUserId ?: run {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val listener = firestore.collection("contactRequests")
            .whereEqualTo("recipientId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }

                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(ContactRequestItem::class.java)?.copy(id = doc.id)
                }?.filter { it.status == "pending" } ?: emptyList()

                trySend(list)
            }

        awaitClose { listener.remove() }
    }

    suspend fun acceptContactRequest(request: ContactRequestItem): Result<ChatConversation> {
        val uid = currentUserId ?: return Result.failure(Exception("Not logged in"))
        return try {
            // Update request status to accepted
            firestore.collection("contactRequests").document(request.id).update("status", "accepted").await()

            val friendUser = request.sender
            val currentProfile = getCurrentUserProfile() ?: User(id = uid)
            val convId = getSandboxedConversationId(uid, friendUser.id)
            val timestamp = System.currentTimeMillis().toString()

            val convDoc = firestore.collection("conversations").document(convId).get().await()

            if (convDoc.exists()) {
                firestore.collection("conversations").document(convId)
                    .update("clearedBy", FieldValue.arrayRemove(uid))
                    .await()

                val conv = convDoc.toObject(ChatConversation::class.java)?.copy(id = convId)
                    ?: ChatConversation(id = convId, participants = listOf(friendUser, currentProfile))
                return Result.success(conv)
            }

            val conv = ChatConversation(
                id = convId,
                isGroupChat = false,
                participants = listOf(friendUser, currentProfile),
                updatedAt = timestamp,
                createdAt = timestamp
            )

            val convData = mapOf(
                "_id" to convId,
                "id" to convId,
                "isGroupChat" to false,
                "name" to "Direct Message",
                "participants" to listOf(friendUser, currentProfile),
                "participantIds" to listOf(friendUser.id, currentProfile.id),
                "unreadCount" to 0,
                "isLocked" to false,
                "autoDeleteMode" to "midnight",
                "clearedBy" to emptyList<String>(),
                "clearedTimestamps" to emptyMap<String, String>(),
                "updatedAt" to timestamp,
                "createdAt" to timestamp
            )

            firestore.collection("conversations").document(convId).set(convData).await()
            Result.success(conv)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getOrCreateDirectConversation(friendUser: User): Result<ChatConversation> {
        val uid = currentUserId ?: return Result.failure(Exception("Not logged in"))
        return try {
            val currentProfile = getCurrentUserProfile() ?: User(id = uid)
            val convId = getSandboxedConversationId(uid, friendUser.id)
            val timestamp = System.currentTimeMillis().toString()

            val convDoc = firestore.collection("conversations").document(convId).get().await()

            if (convDoc.exists()) {
                // Un-clear for current user so chat card becomes visible again
                firestore.collection("conversations").document(convId)
                    .update("clearedBy", FieldValue.arrayRemove(uid))
                    .await()

                val conv = convDoc.toObject(ChatConversation::class.java)?.copy(id = convId)
                    ?: ChatConversation(id = convId, participants = listOf(friendUser, currentProfile))
                return Result.success(conv)
            }

            val conv = ChatConversation(
                id = convId,
                isGroupChat = false,
                participants = listOf(friendUser, currentProfile),
                updatedAt = timestamp,
                createdAt = timestamp
            )

            val convData = mapOf(
                "_id" to convId,
                "id" to convId,
                "isGroupChat" to false,
                "name" to "Direct Message",
                "participants" to listOf(friendUser, currentProfile),
                "participantIds" to listOf(friendUser.id, currentProfile.id),
                "unreadCount" to 0,
                "isLocked" to false,
                "autoDeleteMode" to "midnight",
                "clearedBy" to emptyList<String>(),
                "clearedTimestamps" to emptyMap<String, String>(),
                "updatedAt" to timestamp,
                "createdAt" to timestamp
            )

            firestore.collection("conversations").document(convId).set(convData).await()
            Result.success(conv)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun rejectContactRequest(requestId: String): Result<Unit> {
        return try {
            firestore.collection("contactRequests").document(requestId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearUserChatHistory(conversationId: String): Result<Unit> {
        val uid = currentUserId ?: return Result.failure(Exception("Not logged in"))
        return try {
            val convRef = firestore.collection("conversations").document(conversationId)
            val msgDocs = convRef.collection("messages").get().await()

            if (msgDocs.documents.isNotEmpty()) {
                val chunks = msgDocs.documents.chunked(450)
                for (chunk in chunks) {
                    val batch = firestore.batch()
                    for (doc in chunk) {
                        val senderMap = doc.get("sender") as? Map<*, *>
                        val senderId = senderMap?.get("id")?.toString() ?: doc.getString("senderId")

                        if (senderId == uid) {
                            // Delete sent messages from the server completely
                            batch.delete(doc.reference)
                        } else {
                            // Delete received messages from opponent for current user only
                            batch.update(doc.reference, "deletedFor", FieldValue.arrayUnion(uid))
                        }
                    }
                    batch.commit().await()
                }
            }

            // Update conversation document
            val timestamp = System.currentTimeMillis().toString()
            convRef.update(
                mapOf(
                    "lastMessage" to null,
                    "clearedBy" to FieldValue.arrayUnion(uid),
                    "clearedTimestamps.$uid" to timestamp
                )
            ).await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Delete message ONLY for current user (Local deletion)
    suspend fun deleteMessageForMe(messageId: String, conversationId: String): Result<Unit> {
        val uid = currentUserId ?: return Result.failure(Exception("Not logged in"))
        return try {
            firestore.collection("conversations")
                .document(conversationId)
                .collection("messages")
                .document(messageId)
                .update("deletedFor", FieldValue.arrayUnion(uid))
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Delete message FOR EVERYONE (Deletes from server for all participants)
    suspend fun deleteMessageForEveryone(messageId: String, conversationId: String): Result<Unit> {
        return try {
            firestore.collection("conversations")
                .document(conversationId)
                .collection("messages")
                .document(messageId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- WEBRTC CALL SIGNALING (FIREBASE) ---
    fun listenIncomingCalls(): Flow<Map<String, Any>> = callbackFlow {
        val uid = currentUserId ?: run {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }

        val listener = firestore.collection("calls")
            .whereEqualTo("targetUserId", uid)
            .whereEqualTo("status", "ringing")
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val doc = snapshot?.documents?.firstOrNull()
                if (doc != null) {
                    val data = doc.data ?: emptyMap<String, Any>()
                    trySend(data + ("callId" to doc.id))
                } else {
                    trySend(emptyMap())
                }
            }

        awaitClose { listener.remove() }
    }

    suspend fun createCallSignal(
        callId: String,
        targetUserId: String,
        callerName: String,
        callerAvatar: String?,
        callType: String,
        sdpOffer: String
    ) {
        val uid = currentUserId ?: return
        val callData = mapOf(
            "callId" to callId,
            "callerId" to uid,
            "callerName" to callerName,
            "callerAvatar" to (callerAvatar ?: ""),
            "targetUserId" to targetUserId,
            "callType" to callType,
            "status" to "ringing",
            "sdpOffer" to sdpOffer,
            "createdAt" to System.currentTimeMillis().toString()
        )
        firestore.collection("calls").document(callId).set(callData).await()
    }

    suspend fun answerCallSignal(callId: String, sdpAnswer: String) {
        firestore.collection("calls").document(callId).update(
            mapOf(
                "status" to "connected",
                "wasConnected" to true,
                "sdpAnswer" to sdpAnswer
            )
        ).await()
    }

    suspend fun updateCallStatus(callId: String, status: String) {
        try {
            firestore.collection("calls").document(callId).update("status", status).await()
        } catch (e: Exception) {
            // Ignore
        }
    }

    suspend fun addIceCandidateSignal(callId: String, candidateMap: Map<String, Any>) {
        try {
            firestore.collection("calls").document(callId)
                .collection("candidates").add(candidateMap).await()
        } catch (e: Exception) {
            // Ignore
        }
    }

    fun listenCallUpdates(callId: String): Flow<Map<String, Any>> = callbackFlow {
        if (callId.isBlank()) {
            trySend(emptyMap())
            close()
            return@callbackFlow
        }

        val listener = firestore.collection("calls").document(callId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
                trySend(snapshot.data ?: emptyMap())
            }

        awaitClose { listener.remove() }
    }

    fun listenCallCandidates(callId: String): Flow<List<Map<String, Any>>> = callbackFlow {
        if (callId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val listener = firestore.collection("calls").document(callId)
            .collection("candidates")
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val list = snapshot?.documents?.mapNotNull { it.data } ?: emptyList()
                trySend(list)
            }

        awaitClose { listener.remove() }
    }

    fun listenCallHistory(): Flow<List<CallRecord>> = callbackFlow {
        val uid = currentUserId ?: run {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val listener = firestore.collection("calls")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }

                val calendar = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                val todayMidnightMs = calendar.timeInMillis
                val recordsToDelete = mutableListOf<String>()

                val records = snapshot.documents.mapNotNull { doc ->
                    val callerId = doc.getString("callerId") ?: ""
                    val targetUserId = doc.getString("targetUserId") ?: ""
                    val callerName = doc.getString("callerName") ?: "Cipher User"
                    val callerAvatar = doc.getString("callerAvatar")
                    val callType = doc.getString("callType") ?: "audio"
                    val statusStr = doc.getString("status") ?: "ended"
                    val wasConnected = doc.getBoolean("wasConnected") ?: (statusStr == "connected")
                    val createdAt = doc.getString("createdAt") ?: ""

                    if (callerId != uid && targetUserId != uid) return@mapNotNull null

                    val isOutgoing = callerId == uid
                    val finalStatus = when {
                        isOutgoing -> "outgoing"
                        wasConnected -> "incoming"
                        else -> "missed"
                    }

                    val formattedTime = if (createdAt.isNotBlank()) {
                        try {
                            val timeMs = createdAt.toLong()
                            java.text.SimpleDateFormat("MMM dd, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(timeMs))
                        } catch (e: Exception) {
                            createdAt
                        }
                    } else "Just now"

                    val otherUserId = if (isOutgoing) targetUserId else callerId
                    val otherUserName = if (isOutgoing) callerName else callerName
                    val otherUserAvatar = callerAvatar

                    val displayUser = User(
                        id = otherUserId,
                        displayName = otherUserName,
                        avatar = otherUserAvatar
                    )

                    // Auto-Delete logic for Calls
                    val timeMs = createdAt.toLongOrNull() ?: 0L
                    if (timeMs > 0L && timeMs < todayMidnightMs) {
                        recordsToDelete.add(doc.id)
                        return@mapNotNull null
                    }

                    CallRecord(
                        id = doc.id,
                        caller = if (isOutgoing) User(id = uid, displayName = "You") else displayUser,
                        recipient = displayUser,
                        type = callType,
                        status = finalStatus,
                        duration = if (wasConnected) "Call" else "Missed",
                        timestamp = formattedTime
                    )
                }.sortedByDescending { it.timestamp }

                // Fire-and-forget deletion from Firestore Server
                if (recordsToDelete.isNotEmpty()) {
                    kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) {
                        for (callId in recordsToDelete) {
                            try {
                                firestore.collection("calls").document(callId).delete().await()
                            } catch (e: Exception) {
                                // Ignore failure
                            }
                        }
                    }
                }

                trySend(records)
            }

        awaitClose { listener.remove() }
    }

    // --- CONVERSATIONS & MESSAGES (REAL-TIME FIRESTORE LISTENERS) ---
    fun listenConversations(): Flow<List<ChatConversation>> = callbackFlow {
        val uid = currentUserId ?: run {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        var liveUsersMap = emptyMap<String, User>()

        val userListener = firestore.collection("users")
            .addSnapshotListener { userSnap, _ ->
                if (userSnap != null) {
                    liveUsersMap = userSnap.documents.mapNotNull { uDoc ->
                        val u = uDoc.toObject(User::class.java)?.copy(id = uDoc.id)
                        if (u != null) u.id to u else null
                    }.toMap()
                }
            }

        val listener = firestore.collection("conversations")
            .whereArrayContains("participantIds", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }

                val calendar = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                val todayMidnightMs = calendar.timeInMillis

                val list = snapshot?.documents?.mapNotNull { doc ->
                    var conv = doc.toObject(ChatConversation::class.java)?.copy(id = doc.id)
                    if (conv != null && !conv.clearedBy.contains(uid)) {
                        if (conv.participants.isNotEmpty()) {
                            val updatedParticipants = conv.participants.map { p ->
                                val live = liveUsersMap[p.id]
                                if (live != null && !live.avatar.isNullOrBlank()) {
                                    p.copy(avatar = live.avatar, displayName = live.displayName)
                                } else p
                            }
                            conv = conv.copy(participants = updatedParticipants)
                        }

                        val lastMsg = conv.lastMessage
                        if (lastMsg != null) {
                            val msgTime = lastMsg.createdAt.toLongOrNull() ?: 0L
                            val isDeletedForMe = lastMsg.deletedFor.contains(uid)
                            if (isDeletedForMe || (msgTime > 0L && msgTime < todayMidnightMs)) {
                                conv = conv.copy(lastMessage = null)
                            }
                        }

                        val finalLastMsg = conv.lastMessage
                        
                        // Check Read Receipts array OR local TokenManager fallback for unread badge calculation
                        var isUnread = false
                        if (finalLastMsg != null && finalLastMsg.sender.id != uid) {
                            val readInDb = finalLastMsg.readBy.any { it.user == uid }
                            val msgTimestamp = finalLastMsg.createdAt.toLongOrNull() ?: 0L
                            
                            // To prevent unread badge from getting stuck when Privacy -> Read Receipts is OFF
                            // We check the local device's "last read" timestamp for this conversation
                            val localLastRead = com.example.cipherchat.data.local.TokenManager.getInstance(com.google.firebase.FirebaseApp.getInstance().applicationContext).getLastReadTimestamp(conv.id)
                            val readLocally = msgTimestamp <= localLastRead
                            
                            isUnread = !readInDb && !readLocally
                        }
                        
                        if (isUnread) {
                            conv = conv.copy(unreadCount = 1)
                        } else {
                            conv = conv.copy(unreadCount = 0)
                        }
                        conv
                    } else null
                }?.sortedByDescending { it.updatedAt } ?: emptyList()

                trySend(list)
            }

        awaitClose {
            userListener.remove()
            listener.remove()
        }
    }

    fun listenApprovedContacts(): Flow<List<User>> = callbackFlow {
        val uid = currentUserId ?: run {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        var liveUsersMap = emptyMap<String, User>()

        val userListener = firestore.collection("users")
            .addSnapshotListener { userSnap, _ ->
                if (userSnap != null) {
                    liveUsersMap = userSnap.documents.mapNotNull { uDoc ->
                        val u = uDoc.toObject(User::class.java)?.copy(id = uDoc.id)
                        if (u != null) u.id to u else null
                    }.toMap()
                }
            }

        val listener = firestore.collection("contactRequests")
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener

                val friends = snapshot?.documents?.mapNotNull { doc ->
                    val status = doc.getString("status") ?: ""
                    if (status != "accepted") return@mapNotNull null

                    val req = doc.toObject(ContactRequestItem::class.java) ?: return@mapNotNull null
                    val senderId = doc.getString("sender.id") ?: req.sender.id
                    val recipientId = doc.getString("recipientId") ?: req.recipient.id

                    val friend = if (senderId == uid) {
                        req.recipient
                    } else if (recipientId == uid) {
                        req.sender
                    } else null

                    friend?.let { f ->
                        val fallbackId = if (f.id.isNotBlank()) f.id else (if (senderId != uid) senderId else recipientId)
                        liveUsersMap[fallbackId] ?: f.copy(id = fallbackId)
                    }
                }?.filter { friend ->
                    friend.id != uid && friend.username.isNotBlank()
                }?.distinctBy { friend ->
                    if (friend.id.isNotBlank()) friend.id else friend.username.lowercase()
                } ?: emptyList()

                trySend(friends)
            }

        awaitClose {
            userListener.remove()
            listener.remove()
        }
    }

    fun listenMessages(conversationId: String): Flow<List<Message>> = callbackFlow {
        val uid = currentUserId ?: run {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        if (conversationId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        var liveUsersMap = emptyMap<String, User>()

        val userListener = firestore.collection("users")
            .addSnapshotListener { userSnap, _ ->
                if (userSnap != null) {
                    liveUsersMap = userSnap.documents.mapNotNull { uDoc ->
                        val u = uDoc.toObject(User::class.java)?.copy(id = uDoc.id)
                        if (u != null) u.id to u else null
                    }.toMap()
                }
            }

        val calendar = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val todayMidnightMs = calendar.timeInMillis

        val listener = firestore.collection("conversations")
            .document(conversationId)
            .collection("messages")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }

                val list = snapshot?.documents?.mapNotNull { doc ->
                    var msg = doc.toObject(Message::class.java)?.copy(id = doc.id) ?: return@mapNotNull null
                    val msgTime = msg.createdAt.toLongOrNull() ?: 0L

                    if (msgTime > 0L && msgTime < todayMidnightMs) {
                        doc.reference.delete()
                        return@mapNotNull null
                    }

                    if (!msg.deletedFor.contains(uid)) {
                        val liveSender = liveUsersMap[msg.sender.id]
                        if (liveSender != null && !liveSender.avatar.isNullOrBlank()) {
                            msg = msg.copy(sender = msg.sender.copy(avatar = liveSender.avatar, displayName = liveSender.displayName))
                        }
                        msg
                    } else null
                }?.sortedBy { it.createdAt } ?: emptyList()

                trySend(list)
            }

        awaitClose {
            userListener.remove()
            listener.remove()
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        content: String,
        type: String = "text",
        customMessageId: String? = null,
        senderUser: User? = null
    ) {
        val uid = currentUserId ?: return
        val userProfile = senderUser ?: cachedUserProfile ?: getCurrentUserProfile() ?: User(id = uid)

        val messageId = customMessageId ?: UUID.randomUUID().toString()
        val timestamp = System.currentTimeMillis().toString()

        val msg = Message(
            id = messageId,
            conversationId = conversationId,
            sender = userProfile,
            type = type,
            content = content,
            createdAt = timestamp
        )

        val batch = firestore.batch()

        val msgRef = firestore.collection("conversations")
            .document(conversationId)
            .collection("messages")
            .document(messageId)

        batch.set(msgRef, msg)

        // Un-clear conversation for all participants when a new message is sent
        val convRef = firestore.collection("conversations").document(conversationId)
        batch.update(convRef, mapOf(
            "lastMessage" to msg,
            "updatedAt" to timestamp,
            "clearedBy" to emptyList<String>()
        ))

        batch.commit().await()
    }

    suspend fun updatePresence(isOnline: Boolean) {
        val uid = currentUserId ?: return
        try {
            val userDoc = firestore.collection("users").document(uid).get().await()
            val user = userDoc.toObject(User::class.java)
            val hideActive = user?.settings?.privacy?.hideActiveStatus ?: false

            val effectiveOnline = if (hideActive) false else isOnline
            val lastSeen = if (!effectiveOnline && !hideActive) {
                java.text.SimpleDateFormat("MMM dd, HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
            } else null

            val data = hashMapOf<String, Any>(
                "isOnline" to effectiveOnline,
                "lastActive" to System.currentTimeMillis()
            )
            if (lastSeen != null) {
                data["lastSeen"] = lastSeen
            } else if (hideActive) {
                data["lastSeen"] = ""
            }
            firestore.collection("users").document(uid).set(data, SetOptions.merge()).await()
        } catch (e: Exception) {
            Log.e("FirebaseRepository", "Error updating presence", e)
        }
    }

    fun listenOnlineUsers(): Flow<Map<String, Boolean>> = callbackFlow {
        val listener = firestore.collection("users")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val now = System.currentTimeMillis()
                val map = snapshot.documents.mapNotNull { doc ->
                    val id = doc.id
                    val isOnline = doc.getBoolean("isOnline") ?: false
                    val lastActive = doc.getLong("lastActive") ?: 0L
                    val activeRecently = (now - lastActive) < 300_000L
                    id to (isOnline && (lastActive > 0L && activeRecently))
                }.toMap()
                trySend(map)
            }
        awaitClose { listener.remove() }
    }

    suspend fun setTypingStatus(conversationId: String, isTyping: Boolean) {
        val uid = currentUserId ?: return
        if (conversationId.isBlank()) return
        try {
            val data = if (isTyping) {
                mapOf("typingUsers" to FieldValue.arrayUnion(uid))
            } else {
                mapOf("typingUsers" to FieldValue.arrayRemove(uid))
            }
            firestore.collection("conversations").document(conversationId).set(data, SetOptions.merge()).await()
        } catch (e: Exception) {
            Log.e("FirebaseRepository", "Error setting typing status", e)
        }
    }

    suspend fun updateAutoDeleteMode(conversationId: String, mode: String) {
        if (conversationId.isBlank()) return
        try {
            val validMode = if (mode == "after_view") "after_view" else "midnight"
            firestore.collection("conversations")
                .document(conversationId)
                .update("autoDeleteMode", validMode)
                .await()
        } catch (e: Exception) {
            Log.e("FirebaseRepository", "Error updating autoDeleteMode", e)
        }
    }

    suspend fun markMessagesAsRead(conversationId: String, messages: List<Message> = emptyList()) {
        val uid = currentUserId ?: return
        if (conversationId.isBlank()) return
        
        // Check if the current user has explicitly disabled Read Receipts
        val userDoc = firestore.collection("users").document(uid).get().await()
        val userObj = userDoc.toObject(User::class.java)
        val readReceiptsEnabled = userObj?.settings?.privacy?.readReceipts ?: true
        
        if (!readReceiptsEnabled) {
            return
        }

        val batch = firestore.batch()
        var updated = false

        val readReceiptMap = hashMapOf<String, Any>(
            "user" to uid,
            "readAt" to System.currentTimeMillis().toString()
        )

        for (msg in messages) {
            val senderId = msg.sender.id.ifBlank { msg.sender.username }
            if (senderId != uid && !msg.readBy.any { it.user == uid }) {
                val msgRef = firestore.collection("conversations")
                    .document(conversationId)
                    .collection("messages")
                    .document(msg.id)
                batch.update(msgRef, "readBy", FieldValue.arrayUnion(readReceiptMap))
                updated = true
            }
        }

        try {
            val convRef = firestore.collection("conversations").document(conversationId)
            val convDoc = convRef.get().await()
            if (convDoc.exists()) {
                val lastMsgMap = convDoc.get("lastMessage") as? Map<*, *>
                if (lastMsgMap != null) {
                    val senderMap = lastMsgMap["sender"] as? Map<*, *>
                    val senderId = senderMap?.get("_id")?.toString()
                        ?: senderMap?.get("id")?.toString()
                        ?: senderMap?.get("username")?.toString() ?: ""

                    val readByList = lastMsgMap["readBy"] as? List<*> ?: emptyList<Any>()
                    val alreadyRead = readByList.any { item ->
                        (item as? Map<*, *>)?.get("user")?.toString() == uid
                    }

                    if (senderId != uid && !alreadyRead) {
                        batch.update(convRef, "lastMessage.readBy", FieldValue.arrayUnion(readReceiptMap))
                        updated = true
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepository", "Error fetching conversation for read receipt", e)
        }

        if (updated) {
            try {
                batch.commit().await()
            } catch (e: Exception) {
                Log.e("FirebaseRepository", "Error committing read receipts", e)
            }
        }
    }

    val storage get() = com.google.firebase.storage.FirebaseStorage.getInstance()

    suspend fun uploadProfileImage(context: Context, uri: Uri, uid: String): String = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri) ?: return@withContext ""
            val originalBitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
            inputStream.close()
            if (originalBitmap == null) return@withContext ""

            val maxDim = 400
            val width = originalBitmap.width
            val height = originalBitmap.height
            val scale = if (width > height) maxDim.toFloat() / width else maxDim.toFloat() / height
            val scaledWidth = (width * scale).toInt().coerceAtLeast(1)
            val scaledHeight = (height * scale).toInt().coerceAtLeast(1)

            val scaledBitmap = android.graphics.Bitmap.createScaledBitmap(originalBitmap, scaledWidth, scaledHeight, true)
            val outputStream = java.io.ByteArrayOutputStream()
            scaledBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, outputStream)
            val bytes = outputStream.toByteArray()

            val timestamp = System.currentTimeMillis()
            try {
                val ref = storage.reference.child("avatars/${uid}_${timestamp}.jpg")
                ref.putBytes(bytes).await()
                val downloadUrl = ref.downloadUrl.await().toString()
                if (downloadUrl.isNotBlank()) {
                    return@withContext downloadUrl
                }
            } catch (e: Exception) {
                Log.w("FirebaseRepository", "Firebase Storage upload fallback: ${e.localizedMessage}")
            }

            val base64Str = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
            "data:image/jpeg;base64,$base64Str"
        } catch (e: Exception) {
            Log.e("FirebaseRepository", "Error processing profile image", e)
            ""
        }
    }

    suspend fun uploadMediaCloudinary(context: Context, uri: Uri): String {
        val uid = currentUserId ?: "guest_${System.currentTimeMillis()}"
        return uploadProfileImage(context, uri, uid)
    }

    // --- COMMUNITIES & GROUPS ---
    suspend fun removeAllPreviousCommunities() {
        try {
            // Delete all documents in "groups" collection
            val groupDocs = firestore.collection("groups").get().await()
            for (doc in groupDocs.documents) {
                doc.reference.delete().await()
            }

            // Delete all group/community conversations and their messages
            val convDocs = firestore.collection("conversations")
                .whereEqualTo("isGroupChat", true)
                .get()
                .await()

            for (doc in convDocs.documents) {
                val msgs = doc.reference.collection("messages").get().await()
                for (msg in msgs.documents) {
                    msg.reference.delete().await()
                }
                doc.reference.delete().await()
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepository", "Error removing previous communities", e)
        }
    }

    fun listenExploreGroups(): Flow<List<Group>> = callbackFlow {
        val uid = currentUserId ?: ""
        val listener = firestore.collection("groups")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }

                val list = snapshot?.documents?.mapNotNull { doc ->
                    val g = doc.toObject(Group::class.java)?.copy(id = doc.id)
                    if (g != null) {
                        val isJoined = g.members.contains(uid) || g.createdBy == uid
                        g.copy(isJoined = isJoined)
                    } else null
                } ?: emptyList()

                trySend(list)
            }

        awaitClose { listener.remove() }
    }

    suspend fun createGroup(
        name: String,
        description: String,
        category: String,
        avatar: String? = null,
        isAdminOnlyMessaging: Boolean = false,
        isAdminApprovalRequired: Boolean = false
    ): Group {
        val groupId = UUID.randomUUID().toString()
        val uid = currentUserId ?: ""

        val group = Group(
            id = groupId,
            name = name,
            description = description,
            category = category,
            avatar = avatar,
            createdBy = uid,
            membersCount = 1,
            members = listOf(uid),
            isAdminOnlyMessaging = isAdminOnlyMessaging,
            isAdminApprovalRequired = isAdminApprovalRequired,
            isJoined = true
        )

        firestore.collection("groups").document(groupId).set(group).await()

        val conv = ChatConversation(
            id = groupId,
            isGroupChat = true,
            name = name,
            avatar = avatar,
            participantIds = listOf(uid),
            createdBy = uid,
            isAdminOnlyMessaging = isAdminOnlyMessaging,
            updatedAt = System.currentTimeMillis().toString()
        )
        firestore.collection("conversations").document(groupId).set(conv).await()

        return group
    }

    suspend fun joinGroup(groupId: String) {
        val uid = currentUserId ?: return
        firestore.collection("groups").document(groupId).update(
            mapOf(
                "membersCount" to FieldValue.increment(1),
                "members" to FieldValue.arrayUnion(uid)
            )
        ).await()

        firestore.collection("conversations").document(groupId).update(
            mapOf(
                "participantIds" to FieldValue.arrayUnion(uid)
            )
        ).await()
    }

    suspend fun removeMemberFromGroup(groupId: String, memberId: String) {
        if (groupId.isBlank() || memberId.isBlank()) return
        val batch = firestore.batch()
        val groupRef = firestore.collection("groups").document(groupId)
        val convRef = firestore.collection("conversations").document(groupId)

        batch.update(groupRef, mapOf(
            "membersCount" to FieldValue.increment(-1),
            "members" to FieldValue.arrayRemove(memberId)
        ))

        batch.update(convRef, mapOf(
            "participantIds" to FieldValue.arrayRemove(memberId)
        ))

        batch.commit().await()
    }

    fun logout() {
        auth.signOut()
    }
}
