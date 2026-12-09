package com.example.cipherchat.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cipherchat.data.firebase.FirebaseRepository
import com.example.cipherchat.data.local.TokenManager
import com.example.cipherchat.data.model.*
import com.example.cipherchat.data.remote.RetrofitClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class BottomNavDestination { CHATS, FRIENDS, CALLS, SETTINGS }

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val apiService = RetrofitClient.getApiService(application)
    private val tokenManager = TokenManager.getInstance(application)
    private val firebaseRepo = FirebaseRepository

    val currentNavDestination = MutableStateFlow(BottomNavDestination.CHATS)
    val searchQuery = MutableStateFlow("")

    val currentUser = tokenManager.currentUser

    // Conversations & Search Filter (Deduplicated by Friend / Group ID)
    private val _conversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    val conversations: StateFlow<List<ChatConversation>> = combine(_conversations, searchQuery, currentUser) { list, query, user ->
        val userId = user?.id ?: ""
        val deduplicated = list.distinctBy { if (it.isGroupChat) it.id else (it.getFriendUser(userId)?.id ?: it.id) }
        if (query.isBlank()) {
            deduplicated
        } else {
            val q = query.trim().removePrefix("@")
            deduplicated.filter { chat ->
                val title = chat.getTitle(userId)
                val friend = chat.getFriendUser(userId)
                val friendUsername = friend?.username ?: ""
                val lastMsg = chat.lastMessage?.content ?: ""
                title.contains(q, ignoreCase = true) ||
                friendUsername.contains(q, ignoreCase = true) ||
                lastMsg.contains(q, ignoreCase = true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    // Pending Contact Requests
    private val _pendingRequests = MutableStateFlow<List<ContactRequestItem>>(emptyList())
    val pendingRequests: StateFlow<List<ContactRequestItem>> = _pendingRequests.asStateFlow()

    // Unlocked Session Chats
    private val _unlockedSessionChats = MutableStateFlow<Set<String>>(emptySet())
    val unlockedSessionChats: StateFlow<Set<String>> = _unlockedSessionChats.asStateFlow()

    // Online Users Presence Map
    private val _onlineUsers = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val onlineUsers: StateFlow<Map<String, Boolean>> = _onlineUsers.asStateFlow()

    // PIN Verification & Setup Dialog State
    val pinVerificationChatId = MutableStateFlow<String?>(null)
    val enteredPin = MutableStateFlow("")
    val pinError = MutableStateFlow<String?>(null)

    val showPinSetupModal = MutableStateFlow(false)
    val newPin = MutableStateFlow("")
    val pinSetupError = MutableStateFlow<String?>(null)
    private var pendingLockChatId: String? = null

    // Add Contact Dialog
    val showAddContactModal = MutableStateFlow(false)
    val addContactUsername = MutableStateFlow("")
    val addContactError = MutableStateFlow<String?>(null)
    val addContactSuccess = MutableStateFlow<String?>(null)

    // Pending Requests Modal
    val showPendingRequestsModal = MutableStateFlow(false)

    // Start Conversation Dialog & Contacts Search
    val contactsList = MutableStateFlow<List<User>>(emptyList())
    val filteredContacts: StateFlow<List<User>> = combine(contactsList, searchQuery) { list, query ->
        if (query.isBlank()) {
            emptyList()
        } else {
            val q = query.trim().removePrefix("@")
            list.filter { friend ->
                friend.username.contains(q, ignoreCase = true) ||
                friend.getEffectiveName().contains(q, ignoreCase = true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private var conversationsJob: Job? = null
    private var pendingRequestsJob: Job? = null
    private var contactsJob: Job? = null
    private var onlineUsersJob: Job? = null
    private var heartbeatJob: Job? = null

    init {
        refreshDataForCurrentUser()
    }

    fun refreshDataForCurrentUser() {
        viewModelScope.launch {
            firebaseRepo.removeAllPreviousCommunities()
        }
        startPresenceHeartbeat()
        loadConversations()
        listenPendingRequests()
        listenApprovedContacts()
        listenOnlineUsers()
    }

    private fun startPresenceHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = viewModelScope.launch {
            while (isActive) {
                firebaseRepo.updatePresence(true)
                delay(45_000L)
            }
        }
    }

    private fun listenOnlineUsers() {
        onlineUsersJob?.cancel()
        onlineUsersJob = viewModelScope.launch {
            firebaseRepo.listenOnlineUsers().collect { map ->
                _onlineUsers.value = map
            }
        }
    }

    fun loadConversations() {
        conversationsJob?.cancel()
        conversationsJob = viewModelScope.launch {
            _isLoading.value = true
            firebaseRepo.listenConversations().collect { list ->
                _conversations.value = list
                _isLoading.value = false
            }
        }
    }

    private fun listenPendingRequests() {
        pendingRequestsJob?.cancel()
        pendingRequestsJob = viewModelScope.launch {
            firebaseRepo.listenPendingContactRequests().collect { list ->
                _pendingRequests.value = list
            }
        }
    }

    private fun listenApprovedContacts() {
        contactsJob?.cancel()
        contactsJob = viewModelScope.launch {
            firebaseRepo.listenApprovedContacts().collect { list ->
                val userId = currentUser.value?.id ?: ""
                val currentUsername = currentUser.value?.username ?: ""
                val uniqueList = list
                    .filter { it.id != userId && it.username.isNotBlank() && !it.username.equals(currentUsername, ignoreCase = true) }
                    .distinctBy { if (it.id.isNotBlank()) it.id else it.username.lowercase() }
                contactsList.value = uniqueList
            }
        }
    }

    fun openAddContactModal() {
        addContactUsername.value = ""
        addContactError.value = null
        addContactSuccess.value = null
        showAddContactModal.value = true
    }

    fun sendContactRequest() {
        val targetUsername = addContactUsername.value.trim()
        if (targetUsername.isBlank()) {
            addContactError.value = "Please enter a username"
            return
        }

        viewModelScope.launch {
            addContactError.value = null
            addContactSuccess.value = null
            val result = firebaseRepo.sendContactRequest(targetUsername)
            result.onSuccess {
                addContactSuccess.value = "Contact request sent to @$targetUsername!"
                delay(1200)
                showAddContactModal.value = false
                addContactUsername.value = ""
                addContactSuccess.value = null
            }.onFailure { err ->
                addContactError.value = err.localizedMessage ?: "No account found with username @$targetUsername"
            }
        }
    }

    fun acceptContactRequest(request: ContactRequestItem) {
        viewModelScope.launch {
            val result = firebaseRepo.acceptContactRequest(request)
            result.onSuccess {
                if (_pendingRequests.value.size <= 1) {
                    showPendingRequestsModal.value = false
                }
                loadConversations()
            }
        }
    }

    fun rejectContactRequest(requestId: String) {
        viewModelScope.launch {
            firebaseRepo.rejectContactRequest(requestId)
            if (_pendingRequests.value.size <= 1) {
                showPendingRequestsModal.value = false
            }
        }
    }

    fun startDirectConversationWithFriend(friendUser: User, onConversationReady: (ChatConversation) -> Unit) {
        viewModelScope.launch {
            val result = firebaseRepo.getOrCreateDirectConversation(friendUser)
            result.onSuccess { conv ->
                onConversationReady(conv)
            }
        }
    }

    fun verifyChatPin(chatId: String, onSuccess: () -> Unit) {
        val input = enteredPin.value.trim()
        val user = tokenManager.currentUser.value
        val customPin = user?.chatPin

        // If user has not set a 4-digit PIN yet, prompt them to set one first!
        if (customPin.isNullOrBlank()) {
            pinVerificationChatId.value = null
            pendingLockChatId = chatId
            newPin.value = ""
            pinSetupError.value = null
            showPinSetupModal.value = true
            return
        }

        if (input.isEmpty()) {
            pinError.value = "⚠️ Please enter your 4-digit Master PIN"
            return
        }

        viewModelScope.launch {
            pinError.value = null
            try {
                if (input == customPin) {
                    _unlockedSessionChats.value = _unlockedSessionChats.value + chatId
                    pinVerificationChatId.value = null
                    enteredPin.value = ""
                    pinError.value = null
                    onSuccess()
                    return@launch
                }

                val resp = apiService.verifyChatPin(ChatPinVerifyRequest(input))
                if (resp.isSuccessful && resp.body()?.success == true) {
                    _unlockedSessionChats.value = _unlockedSessionChats.value + chatId
                    pinVerificationChatId.value = null
                    enteredPin.value = ""
                    pinError.value = null
                    onSuccess()
                } else {
                    pinError.value = "❌ Incorrect 4-digit PIN entered! Try again."
                }
            } catch (e: Exception) {
                pinError.value = "❌ Incorrect 4-digit PIN entered! Try again."
            }
        }
    }

    fun setupMasterPinAndLock(onComplete: () -> Unit = {}) {
        val pin = newPin.value.trim()
        if (pin.length != 4 || !pin.all { it.isDigit() }) {
            pinSetupError.value = "PIN must be exactly 4 numeric digits"
            return
        }

        val uid = firebaseRepo.currentUserId ?: return
        viewModelScope.launch {
            try {
                // Save PIN in Firestore and local TokenManager
                firebaseRepo.firestore.collection("users").document(uid)
                    .update("chatPin", pin)
                
                val current = tokenManager.currentUser.value
                if (current != null) {
                    tokenManager.saveUser(current.copy(chatPin = pin))
                }

                showPinSetupModal.value = false
                pinSetupError.value = null
                newPin.value = ""

                // If locking a pending chat, lock it now!
                val chatIdToLock = pendingLockChatId
                if (!chatIdToLock.isNullOrBlank()) {
                    firebaseRepo.firestore.collection("conversations")
                        .document(chatIdToLock)
                        .update("lockedBy", com.google.firebase.firestore.FieldValue.arrayUnion(uid))
                    pendingLockChatId = null
                }

                onComplete()
            } catch (e: Exception) {
                pinSetupError.value = "Failed to save PIN: ${e.localizedMessage}"
            }
        }
    }

    fun toggleChatLock(conversationId: String) {
        val uid = firebaseRepo.currentUserId ?: return
        val user = tokenManager.currentUser.value
        val hasPin = !user?.chatPin.isNullOrBlank()

        val target = _conversations.value.firstOrNull { it.id == conversationId } ?: return
        val isCurrentlyLocked = target.lockedBy.contains(uid)

        // If trying to lock a chat when no 4-digit PIN is set yet, prompt user to set PIN first!
        if (!isCurrentlyLocked && !hasPin) {
            pendingLockChatId = conversationId
            newPin.value = ""
            pinSetupError.value = null
            showPinSetupModal.value = true
            return
        }

        viewModelScope.launch {
            try {
                if (isCurrentlyLocked) {
                    firebaseRepo.firestore.collection("conversations")
                        .document(conversationId)
                        .update("lockedBy", com.google.firebase.firestore.FieldValue.arrayRemove(uid))
                } else {
                    firebaseRepo.firestore.collection("conversations")
                        .document(conversationId)
                        .update("lockedBy", com.google.firebase.firestore.FieldValue.arrayUnion(uid))
                }
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun clearChatHistory(conversationId: String) {
        viewModelScope.launch {
            try {
                firebaseRepo.clearUserChatHistory(conversationId)
                _conversations.value = _conversations.value.map {
                    if (it.id == conversationId) it.copy(lastMessage = null) else it
                }
                loadConversations()
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun blockUser(userId: String) {
        viewModelScope.launch {
            try {
                apiService.blockUser(userId)
            } catch (e: Exception) {
                // Ignore
            }
        }
    }
}
