package com.example.cipherchat.data.socket

import android.util.Log
import com.example.cipherchat.data.model.Message
import com.example.cipherchat.data.remote.ServerConfig
import com.google.gson.Gson
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.engineio.client.transports.WebSocket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

data class TypingEvent(
    val conversationId: String,
    val userId: String,
    val username: String? = null,
    val isTyping: Boolean
)

data class PresenceEvent(
    val userId: String,
    val isOnline: Boolean,
    val lastSeen: String? = null
)

data class ReadReceiptEvent(
    val conversationId: String,
    val readByUserId: String,
    val readAt: String
)

data class MessageDeletedEvent(
    val messageId: String,
    val conversationId: String
)

data class WebRtcSignalEvent(
    val eventType: String,
    val payload: JSONObject
)

object SocketManager {

    private const val TAG = "SocketManager"
    private fun getSocketUrl(): String = ServerConfig.getSocketUrl()

    private var socket: Socket? = null
    private val gson = Gson()
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _incomingMessages = MutableSharedFlow<Message>()
    val incomingMessages: SharedFlow<Message> = _incomingMessages.asSharedFlow()

    private val _typingEvents = MutableSharedFlow<TypingEvent>()
    val typingEvents: SharedFlow<TypingEvent> = _typingEvents.asSharedFlow()

    private val _presenceEvents = MutableSharedFlow<PresenceEvent>()
    val presenceEvents: SharedFlow<PresenceEvent> = _presenceEvents.asSharedFlow()

    private val _readReceiptEvents = MutableSharedFlow<ReadReceiptEvent>()
    val readReceiptEvents: SharedFlow<ReadReceiptEvent> = _readReceiptEvents.asSharedFlow()

    private val _messageDeletedEvents = MutableSharedFlow<MessageDeletedEvent>()
    val messageDeletedEvents: SharedFlow<MessageDeletedEvent> = _messageDeletedEvents.asSharedFlow()

    private val _webRtcSignalEvents = MutableSharedFlow<WebRtcSignalEvent>()
    val webRtcSignalEvents: SharedFlow<WebRtcSignalEvent> = _webRtcSignalEvents.asSharedFlow()

    // Map tracking current online status of known users
    private val _onlineUsers = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val onlineUsers: StateFlow<Map<String, Boolean>> = _onlineUsers.asStateFlow()

    fun connect(accessToken: String) {
        if (socket?.connected() == true) return

        try {
            val opts = IO.Options().apply {
                transports = arrayOf(WebSocket.NAME)
                auth = mapOf("token" to accessToken)
                reconnection = true
                reconnectionAttempts = 10
                reconnectionDelay = 1000
            }

            socket = IO.socket(getSocketUrl(), opts)
            setupListeners()
            socket?.connect()
            Log.d(TAG, "Connecting socket to ${getSocketUrl()}")
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing socket connection", e)
        }
    }

    fun disconnect() {
        socket?.disconnect()
        socket?.off()
        socket = null
        _isConnected.value = false
        Log.d(TAG, "Socket disconnected")
    }

    private fun setupListeners() {
        socket?.on(Socket.EVENT_CONNECT) {
            _isConnected.value = true
            Log.d(TAG, "Socket connected successfully")
        }

        socket?.on(Socket.EVENT_DISCONNECT) {
            _isConnected.value = false
            Log.d(TAG, "Socket disconnected event")
        }

        socket?.on(Socket.EVENT_CONNECT_ERROR) { args ->
            _isConnected.value = false
            Log.e(TAG, "Socket connect error: ${args.firstOrNull()}")
        }

        // Receive Message
        socket?.on("message_received") { args ->
            val data = args.firstOrNull() ?: return@on
            try {
                val jsonString = data.toString()
                val message = gson.fromJson(jsonString, Message::class.java)
                scope.launch {
                    _incomingMessages.emit(message)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing message_received", e)
            }
        }

        // Message Deleted
        socket?.on("message_deleted") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            val messageId = data.optString("messageId")
            val conversationId = data.optString("conversationId")
            scope.launch {
                _messageDeletedEvents.emit(MessageDeletedEvent(messageId, conversationId))
            }
        }

        // Typing Indicators
        socket?.on("typing_start") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            val conversationId = data.optString("conversationId")
            val userId = data.optString("userId")
            val username = data.optString("username")
            scope.launch {
                _typingEvents.emit(TypingEvent(conversationId, userId, username, true))
            }
        }

        socket?.on("typing_stop") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            val conversationId = data.optString("conversationId")
            val userId = data.optString("userId")
            scope.launch {
                _typingEvents.emit(TypingEvent(conversationId, userId, isTyping = false))
            }
        }

        // Presence Status
        socket?.on("user_online") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            val userId = data.optString("userId")
            _onlineUsers.value = _onlineUsers.value + (userId to true)
            scope.launch {
                _presenceEvents.emit(PresenceEvent(userId, true))
            }
        }

        socket?.on("user_offline") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            val userId = data.optString("userId")
            val lastSeen = data.optString("lastSeen")
            _onlineUsers.value = _onlineUsers.value + (userId to false)
            scope.launch {
                _presenceEvents.emit(PresenceEvent(userId, false, lastSeen))
            }
        }

        // Messages Read
        socket?.on("messages_read") { args ->
            val data = args.firstOrNull() as? JSONObject ?: return@on
            val conversationId = data.optString("conversationId")
            val readByUserId = data.optString("readByUserId")
            val readAt = data.optString("readAt")
            scope.launch {
                _readReceiptEvents.emit(ReadReceiptEvent(conversationId, readByUserId, readAt))
            }
        }

        // WebRTC Signaling Events
        val rtcEvents = listOf("call_ringing", "call_answer", "call_reject", "call_end", "ice_candidate")
        for (event in rtcEvents) {
            socket?.on(event) { args ->
                val data = args.firstOrNull() as? JSONObject ?: return@on
                scope.launch {
                    _webRtcSignalEvents.emit(WebRtcSignalEvent(event, data))
                }
            }
        }
    }

    // --- EMITTERS ---

    fun sendMessage(
        conversationId: String,
        recipientId: String?,
        groupId: String?,
        type: String = "text",
        content: String,
        iv: String? = null,
        encryptedKeys: Map<String, String>? = null
    ) {
        val obj = JSONObject().apply {
            put("conversationId", conversationId)
            put("type", type)
            put("content", content)
            recipientId?.let { put("recipientId", it) }
            groupId?.let { put("groupId", it) }
            iv?.let { put("iv", it) }
            encryptedKeys?.let { put("encryptedKeys", JSONObject(it)) }
        }
        socket?.emit("send_message", obj)
    }

    fun emitTypingStart(conversationId: String, userId: String, username: String) {
        val obj = JSONObject().apply {
            put("conversationId", conversationId)
            put("userId", userId)
            put("username", username)
        }
        socket?.emit("typing_start", obj)
    }

    fun emitTypingStop(conversationId: String, userId: String) {
        val obj = JSONObject().apply {
            put("conversationId", conversationId)
            put("userId", userId)
        }
        socket?.emit("typing_stop", obj)
    }

    fun markMessagesRead(conversationId: String, recipientId: String?) {
        val obj = JSONObject().apply {
            put("conversationId", conversationId)
            recipientId?.let { put("recipientId", it) }
        }
        socket?.emit("mark_messages_read", obj)
    }

    fun deleteMessage(messageId: String, conversationId: String) {
        val obj = JSONObject().apply {
            put("messageId", messageId)
            put("conversationId", conversationId)
        }
        socket?.emit("delete_message", obj)
    }

    fun updatePresenceSettings(isOnlineHidden: Boolean) {
        val obj = JSONObject().apply {
            put("isOnlineHidden", isOnlineHidden)
        }
        socket?.emit("update_presence_settings", obj)
    }

    // --- WEBRTC EMITTERS ---

    fun emitCallInitiate(targetUserId: String, callType: String, sdpOffer: String, callId: String) {
        val obj = JSONObject().apply {
            put("targetUserId", targetUserId)
            put("callType", callType)
            put("sdp", sdpOffer)
            put("callId", callId)
        }
        socket?.emit("call_initiate", obj)
    }

    fun emitCallAnswer(targetUserId: String, sdpAnswer: String, callId: String) {
        val obj = JSONObject().apply {
            put("targetUserId", targetUserId)
            put("sdp", sdpAnswer)
            put("callId", callId)
        }
        socket?.emit("call_answer", obj)
    }

    fun emitCallReject(targetUserId: String, callId: String) {
        val obj = JSONObject().apply {
            put("targetUserId", targetUserId)
            put("callId", callId)
        }
        socket?.emit("call_reject", obj)
    }

    fun emitCallEnd(targetUserId: String, callId: String) {
        val obj = JSONObject().apply {
            put("targetUserId", targetUserId)
            put("callId", callId)
        }
        socket?.emit("call_end", obj)
    }

    fun emitIceCandidate(targetUserId: String, sdpMid: String, sdpMLineIndex: Int, candidate: String, callId: String) {
        val obj = JSONObject().apply {
            put("targetUserId", targetUserId)
            put("sdpMid", sdpMid)
            put("sdpMLineIndex", sdpMLineIndex)
            put("candidate", candidate)
            put("callId", callId)
        }
        socket?.emit("ice_candidate", obj)
    }
}
