package com.example.cipherchat.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cipherchat.data.firebase.FirebaseRepository
import com.example.cipherchat.data.local.TokenManager
import com.example.cipherchat.data.model.ChatConversation
import com.example.cipherchat.data.model.Message
import com.example.cipherchat.data.model.SmartRepliesRequest
import com.example.cipherchat.data.model.User
import com.example.cipherchat.data.remote.RetrofitClient
import com.example.cipherchat.data.socket.SocketManager
import com.example.cipherchat.utils.NotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ChatDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val apiService = RetrofitClient.getApiService(application)
    private val tokenManager = TokenManager.getInstance(application)
    private val firebaseRepo = FirebaseRepository

    var conversationId: String = ""
        private set

    var recipientUser: User? = null
        private set

    var isGroupChat: Boolean = false
        private set

    val currentUser = tokenManager.currentUser

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    val messageText = MutableStateFlow("")

    // Typing and Presence
    val isRecipientTyping = MutableStateFlow(false)
    val isRecipientOnline = MutableStateFlow(false)
    val recipientLastSeen = MutableStateFlow<String?>(null)
    val isChatLocked = MutableStateFlow(false)

    // Community / Group Metadata
    val groupCreatedBy = MutableStateFlow("")
    val groupIsAdminOnlyMessaging = MutableStateFlow(false)
    val groupMembers = MutableStateFlow<List<User>>(emptyList())
    val showManageMembersModal = MutableStateFlow(false)

    private var typingDebounceJob: Job? = null

    // AI Smart Replies
    private val _smartReplies = MutableStateFlow<List<String>>(emptyList())
    val smartReplies: StateFlow<List<String>> = _smartReplies.asStateFlow()

    // Auto delete mode
    val autoDeleteMode = MutableStateFlow("midnight")

    // UI Loading & Error
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    fun initChat(chatId: String, recipient: User?, isGroup: Boolean = false, initialAutoDelete: String = "midnight") {
        this.conversationId = chatId
        this.recipientUser = recipient
        this.isGroupChat = isGroup
        this.autoDeleteMode.value = if (initialAutoDelete == "off" || initialAutoDelete.isBlank()) "midnight" else initialAutoDelete

        this.isRecipientOnline.value = false
        this.recipientLastSeen.value = null

        loadMessages()
        markAsRead()
        listenConversations()
    }

    fun loadMessages() {
        if (conversationId.isBlank()) return
        viewModelScope.launch {
            _isLoading.value = true
            // Real-time Firestore live messages listener
            firebaseRepo.listenMessages(conversationId).collect { list ->
                val myUid = firebaseRepo.currentUserId ?: ""

                // Preserve local optimistic messages that haven't landed in Firestore snapshot yet
                val existingIds = list.map { it.id }.toSet()
                val pendingOptimistic = _messages.value.filter { local ->
                    local.id !in existingIds && local.conversationId == conversationId && local.sender.id == myUid
                }

                val mergedList = if (list.isEmpty() && pendingOptimistic.isEmpty()) {
                    emptyList()
                } else {
                    (list + pendingOptimistic).distinctBy { it.id }.sortedBy {
                        it.createdAt.toLongOrNull() ?: 0L
                    }
                }

                if (mergedList.isNotEmpty()) {
                    val lastMsg = list.lastOrNull()
                    
                    // Only notify if it's a completely new message we haven't seen before
                    if (lastMsg != null && lastMsg.sender.id != myUid && !_messages.value.any { it.id == lastMsg.id }) {
                        NotificationHelper.notifyIncomingMessage(getApplication(), lastMsg.id, lastMsg.sender.getEffectiveName(), lastMsg.content)
                    }
                    
                    val processedList = processAutoDeletePolicies(mergedList)
                    _messages.value = processedList
                    markAsRead(processedList)
                    fetchSmartReplies(processedList)
                } else {
                    _messages.value = emptyList()
                    // Fallback to REST API if any
                    try {
                        val resp = apiService.getMessages(conversationId)
                        if (resp.isSuccessful && resp.body() != null) {
                            val processed = processAutoDeletePolicies(resp.body()!!)
                            _messages.value = processed
                            fetchSmartReplies(processed)
                        }
                    } catch (e: Exception) {
                        // Ignore
                    }
                }
                _isLoading.value = false
            }
        }
    }

    private fun listenConversations() {
        viewModelScope.launch {
            if (conversationId.isNotBlank()) {
                firebaseRepo.firestore.collection("conversations")
                    .document(conversationId)
                    .addSnapshotListener { snapshot, _ ->
                        if (snapshot != null && snapshot.exists()) {
                            val conv = snapshot.toObject(ChatConversation::class.java)
                            if (conv != null) {
                                val uid = currentUser.value?.id ?: firebaseRepo.currentUserId ?: ""
                                isRecipientTyping.value = conv.typingUsers.any { it != uid }
                                groupCreatedBy.value = conv.createdBy
                                groupIsAdminOnlyMessaging.value = conv.isAdminOnlyMessaging
                                isChatLocked.value = conv.lockedBy.contains(uid)
                                val dbMode = conv.autoDeleteMode
                                if (dbMode.isNotBlank()) {
                                    autoDeleteMode.value = if (dbMode == "after_view") "after_view" else "midnight"
                                    _messages.value = processAutoDeletePolicies(_messages.value)
                                }
                            }
                        }
                    }
            }
        }

        viewModelScope.launch {
            if (isGroupChat && conversationId.isNotBlank()) {
                firebaseRepo.firestore.collection("groups")
                    .document(conversationId)
                    .addSnapshotListener { snapshot, _ ->
                        if (snapshot != null && snapshot.exists()) {
                            val memberIds = snapshot.get("members") as? List<String> ?: emptyList()
                            if (memberIds.isNotEmpty()) {
                                firebaseRepo.firestore.collection("users")
                                    .whereIn("id", memberIds.take(10))
                                    .get()
                                    .addOnSuccessListener { userSnap ->
                                        val users = userSnap.documents.mapNotNull { uDoc ->
                                            uDoc.toObject(User::class.java)?.copy(id = uDoc.id)
                                        }
                                        groupMembers.value = users
                                    }
                            } else {
                                groupMembers.value = emptyList()
                            }
                        }
                    }
            }
        }
        
        // Save local "last read timestamp" to clear unread badge for ourselves instantly
        tokenManager.setLastReadTimestamp(conversationId, System.currentTimeMillis())
        
        viewModelScope.launch {
            val recipientId = recipientUser?.id
            if (!recipientId.isNullOrBlank()) {
                launch {
                    SocketManager.onlineUsers.collect { onlineMap ->
                        if (onlineMap.containsKey(recipientId)) {
                            val socketOnline = onlineMap[recipientId] == true
                            if (socketOnline) {
                                isRecipientOnline.value = true
                                recipientLastSeen.value = null
                            }
                        }
                    }
                }

                launch {
                    SocketManager.presenceEvents.collect { event ->
                        if (event.userId == recipientId) {
                            isRecipientOnline.value = event.isOnline
                            if (event.isOnline) {
                                recipientLastSeen.value = null
                            } else if (!event.lastSeen.isNullOrBlank()) {
                                recipientLastSeen.value = event.lastSeen
                            }
                        }
                    }
                }

                launch {
                    firebaseRepo.firestore.collection("users").document(recipientId)
                        .addSnapshotListener { snapshot, _ ->
                            val data = snapshot?.data
                            if (data != null) {
                                val rawOnline = data["isOnline"] as? Boolean ?: false
                                val lastActive = (data["lastActive"] as? Number)?.toLong() ?: 0L
                                val now = System.currentTimeMillis()
                                val isRecentlyActive = (now - lastActive) < (5 * 60 * 1000L)
                                val isSocketOnline = SocketManager.onlineUsers.value[recipientId] == true

                                val newAvatar = data["avatar"] as? String
                                if (!newAvatar.isNullOrBlank() && newAvatar != recipientUser?.avatar) {
                                    recipientUser = recipientUser?.copy(avatar = newAvatar)
                                }

                                val online = isSocketOnline || (rawOnline && (lastActive > 0L && isRecentlyActive))
                                isRecipientOnline.value = online
                                if (online) {
                                    recipientLastSeen.value = null
                                } else {
                                    val ls = data["lastSeen"] as? String
                                    recipientLastSeen.value = if (!ls.isNullOrBlank()) ls else null
                                }
                            } else {
                                isRecipientOnline.value = false
                                recipientLastSeen.value = null
                            }
                        }
                }
            } else {
                isRecipientOnline.value = false
                recipientLastSeen.value = null
            }
        }
    }

    fun removeMember(memberId: String) {
        if (conversationId.isBlank() || memberId.isBlank()) return
        viewModelScope.launch {
            try {
                firebaseRepo.removeMemberFromGroup(conversationId, memberId)
                groupMembers.value = groupMembers.value.filter { it.id != memberId }
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun onMessageTextChanged(text: String) {
        messageText.value = text

        if (conversationId.isBlank()) return

        if (text.isNotBlank()) {
            viewModelScope.launch {
                firebaseRepo.setTypingStatus(conversationId, true)
            }
            typingDebounceJob?.cancel()
            typingDebounceJob = viewModelScope.launch {
                delay(2000)
                firebaseRepo.setTypingStatus(conversationId, false)
            }
        } else {
            typingDebounceJob?.cancel()
            viewModelScope.launch {
                firebaseRepo.setTypingStatus(conversationId, false)
            }
        }
    }

    fun sendMessage(contentOverride: String? = null) {
        val textToSend = contentOverride ?: messageText.value.trim()
        if (textToSend.isBlank() || conversationId.isBlank()) return

        val userId = currentUser.value?.id ?: firebaseRepo.currentUserId ?: ""

        // Block non-admins from sending messages in admin-restricted communities
        if (isGroupChat && groupIsAdminOnlyMessaging.value && (groupCreatedBy.value.isNotBlank() && groupCreatedBy.value != userId)) {
            return
        }

        val msgType = if (textToSend.startsWith("![Image](")) "image" else "text"

        val messageId = java.util.UUID.randomUUID().toString()
        val timestamp = System.currentTimeMillis().toString()
        val sender = currentUser.value ?: User(id = userId)

        val optimisticMsg = Message(
            id = messageId,
            conversationId = conversationId,
            sender = sender,
            type = msgType,
            content = textToSend,
            createdAt = timestamp
        )

        // Optimistically insert message into UI state immediately (0ms latency)
        _messages.value = (_messages.value + optimisticMsg).distinctBy { it.id }

        if (contentOverride == null) {
            messageText.value = ""
        }

        viewModelScope.launch {
            try {
                // Send directly to Firebase Firestore
                firebaseRepo.sendMessage(conversationId, textToSend, msgType, messageId, sender)
            } catch (e: Exception) {
                // Ignore
            }
        }

        viewModelScope.launch {
            try {
                val recipientId = recipientUser?.id
                val groupId = if (isGroupChat) conversationId else null
                SocketManager.sendMessage(
                    conversationId = conversationId,
                    recipientId = recipientId,
                    groupId = groupId,
                    type = msgType,
                    content = textToSend
                )
            } catch (e: Exception) {
                // Ignore
            }
        }

        viewModelScope.launch {
            firebaseRepo.setTypingStatus(conversationId, false)
        }
    }

    fun uploadAndSendImage(uri: Uri) {
        val context = getApplication<Application>()
        val uid = currentUser.value?.id ?: firebaseRepo.currentUserId ?: "user"
        viewModelScope.launch {
            _isUploading.value = true
            try {
                val imageUrl = firebaseRepo.uploadProfileImage(context, uri, uid)
                if (imageUrl.isNotBlank()) {
                    sendMessage("![Image]($imageUrl)")
                }
            } catch (e: Exception) {
                // Ignore upload error
            } finally {
                _isUploading.value = false
            }
        }
    }

    fun deleteMessageForMe(messageId: String) {
        viewModelScope.launch {
            try {
                firebaseRepo.deleteMessageForMe(messageId, conversationId)
                _messages.value = _messages.value.filter { it.id != messageId }
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun deleteMessageForEveryone(messageId: String) {
        viewModelScope.launch {
            try {
                firebaseRepo.deleteMessageForEveryone(messageId, conversationId)
                _messages.value = _messages.value.filter { it.id != messageId }
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun clearChatHistory() {
        if (conversationId.isBlank()) return
        viewModelScope.launch {
            try {
                firebaseRepo.clearUserChatHistory(conversationId)
                _messages.value = emptyList()
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun setAutoDeleteMode(mode: String) {
        val validMode = if (mode == "after_view") "after_view" else "midnight"
        autoDeleteMode.value = validMode
        viewModelScope.launch {
            firebaseRepo.updateAutoDeleteMode(conversationId, validMode)
        }
        _messages.value = processAutoDeletePolicies(_messages.value)
    }

    private fun getTodayMidnightTimestamp(): Long {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun processAutoDeletePolicies(rawList: List<Message>): List<Message> {
        if (rawList.isEmpty() || conversationId.isBlank()) return rawList
        val myUid = firebaseRepo.currentUserId ?: ""
        val mode = autoDeleteMode.value

        var filtered = rawList

        when (mode) {
            "midnight" -> {
                val midnightMs = getTodayMidnightTimestamp()
                val (valid, expired) = filtered.partition { msg ->
                    val time = msg.createdAt.toLongOrNull() ?: 0L
                    time == 0L || time >= midnightMs
                }
                filtered = valid

                if (expired.isNotEmpty()) {
                    viewModelScope.launch {
                        for (msg in expired) {
                            firebaseRepo.deleteMessageForEveryone(msg.id, conversationId)
                        }
                    }
                }
            }

            "after_view" -> {
                // Record all messages viewed in this session (deleted for ME only when leaving chat)
                val viewedIncoming = filtered.filter { msg ->
                    msg.sender.id != myUid && !msg.deletedFor.contains(myUid)
                }

                for (msg in viewedIncoming) {
                    viewedInSession.add(msg.id)
                }
            }
        }

        return filtered
    }

    private val viewedInSession = mutableSetOf<String>()

    fun onLeaveChat() {
        if (conversationId.isBlank()) return

        if (autoDeleteMode.value == "after_view" && viewedInSession.isNotEmpty()) {
            val idsToDelete = viewedInSession.toList()
            viewedInSession.clear()
            viewModelScope.launch {
                for (msgId in idsToDelete) {
                    firebaseRepo.deleteMessageForMe(msgId, conversationId)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        onLeaveChat()
    }

    private fun markAsRead(list: List<Message> = _messages.value) {
        if (conversationId.isBlank()) return
        viewModelScope.launch {
            firebaseRepo.markMessagesAsRead(conversationId, list)
            if (autoDeleteMode.value == "after_view") {
                processAutoDeletePolicies(list)
            }
        }
    }

    private fun fetchSmartReplies(messageList: List<Message>) {
        if (messageList.isEmpty()) return
        val recentText = messageList.takeLast(5).map { it.content }
        viewModelScope.launch {
            try {
                val resp = apiService.getSmartReplies(SmartRepliesRequest(recentText))
                if (resp.isSuccessful && resp.body() != null) {
                    _smartReplies.value = resp.body()!!.suggestions
                }
            } catch (e: Exception) {
                // Fallback local smart replies
                _smartReplies.value = listOf("Sounds good!", "I'll check it out", "Got it, thanks!")
            }
        }
    }
}
