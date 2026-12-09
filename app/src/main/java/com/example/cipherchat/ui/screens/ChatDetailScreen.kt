package com.example.cipherchat.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.content.ContextCompat
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.cipherchat.data.model.Message
import com.example.cipherchat.data.model.parseAvatarModel
import com.example.cipherchat.ui.theme.*
import com.example.cipherchat.ui.viewmodel.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    viewModel: ChatDetailViewModel,
    callViewModel: CallOverlayViewModel,
    onBack: () -> Unit
) {
    val messages by viewModel.messages.collectAsState()
    val messageText by viewModel.messageText.collectAsState()

    val isRecipientTyping by viewModel.isRecipientTyping.collectAsState()
    val isRecipientOnline by viewModel.isRecipientOnline.collectAsState()
    val recipientLastSeen by viewModel.recipientLastSeen.collectAsState()
    val isChatLocked by viewModel.isChatLocked.collectAsState()

    val smartReplies by viewModel.smartReplies.collectAsState()
    val autoDeleteMode by viewModel.autoDeleteMode.collectAsState()

    val currentUser by viewModel.currentUser.collectAsState()
    val isUploading by viewModel.isUploading.collectAsState()

    val recipient = viewModel.recipientUser
    val isGroup = viewModel.isGroupChat
    val currentUserId = currentUser?.id ?: ""

    val groupCreatedBy by viewModel.groupCreatedBy.collectAsState()
    val groupIsAdminOnlyMessaging by viewModel.groupIsAdminOnlyMessaging.collectAsState()
    val canSendMessage = !isGroup || !groupIsAdminOnlyMessaging || (groupCreatedBy.isBlank() || groupCreatedBy == currentUserId)

    var showMenu by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var selectedPreviewImage by remember { mutableStateOf<String?>(null) }
    var contextMenuMessage by remember { mutableStateOf<Message?>(null) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let { viewModel.uploadAndSendImage(it) }
    }

    var pendingCallType by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        if (audioGranted && pendingCallType != null && recipient != null) {
            val isVideo = pendingCallType == "video"
            if (isVideo && permissions[Manifest.permission.CAMERA] != true) return@rememberLauncherForActivityResult
            
            callViewModel.initiateCall(
                targetUserId = recipient.id,
                targetName = recipient.getEffectiveName(),
                targetAvatar = recipient.avatar,
                callType = pendingCallType!!
            )
            pendingCallType = null
        }
    }

    fun launchCall(callType: String) {
        if (recipient == null) return
        val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

        if (hasAudio && (callType != "video" || hasCam)) {
            callViewModel.initiateCall(
                targetUserId = recipient.id,
                targetName = recipient.getEffectiveName(),
                targetAvatar = recipient.avatar,
                callType = callType
            )
        } else {
            pendingCallType = callType
            val perms = if (callType == "video") arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO)
            permissionLauncher.launch(perms)
        }
    }

    androidx.activity.compose.BackHandler {
        viewModel.onLeaveChat()
        onBack()
    }

    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        viewModel.onLeaveChat()
                        onBack()
                    }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(40.dp)) {
                            val avatarUrl = if (isGroup) null else recipient?.avatar
                            val title = if (isGroup) "Group Chat" else (recipient?.getEffectiveName() ?: "User")

                            if (!avatarUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = parseAvatarModel(avatarUrl),
                                    contentDescription = "Avatar",
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize().clip(CircleShape).background(PrimaryFixed),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        title.take(1).uppercase(),
                                        fontWeight = FontWeight.Bold,
                                        color = OnPrimaryFixed
                                    )
                                }
                            }

                            if (isRecipientOnline) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(SurfaceWhite)
                                        .padding(2.dp)
                                        .align(Alignment.BottomEnd)
                                ) {
                                    Box(modifier = Modifier.fillMaxSize().clip(CircleShape).background(OnlineGreen))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column {
                            val name = if (isGroup) "Group Chat" else (recipient?.getEffectiveName() ?: "User")
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                if (recipient?.isVerified == true) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Verified",
                                        tint = if (recipient.verifiedTier == "admin" || recipient.verifiedTier == "yearly") VerifiedGoldAdmin else VerifiedBluePremium,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                if (isChatLocked) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = "Locked Chat",
                                        tint = SecondaryIndigo,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }

                            val subtitle = when {
                                isRecipientTyping -> "Typing..."
                                isRecipientOnline -> "Online"
                                !recipientLastSeen.isNullOrBlank() -> "Last seen $recipientLastSeen"
                                else -> recipient?.username?.let { "@$it" } ?: ""
                            }

                            Text(
                                text = subtitle,
                                fontSize = 11.sp,
                                color = if (isRecipientTyping) SecondaryIndigo else TextSecondaryMuted,
                                fontWeight = if (isRecipientTyping) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { launchCall("video") }) {
                        Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = MaterialTheme.colorScheme.primary)
                    }

                    IconButton(onClick = { launchCall("audio") }) {
                        Icon(Icons.Default.Call, contentDescription = "Voice Call", tint = MaterialTheme.colorScheme.primary)
                    }

                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More", tint = MaterialTheme.colorScheme.primary)
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Auto-Delete: Midnight Clear") },
                                onClick = {
                                    viewModel.setAutoDeleteMode("midnight")
                                    showMenu = false
                                },
                                leadingIcon = {
                                    if (autoDeleteMode == "midnight") Icon(Icons.Default.Check, contentDescription = null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Auto-Delete: After View") },
                                onClick = {
                                    viewModel.setAutoDeleteMode("after_view")
                                    showMenu = false
                                },
                                leadingIcon = {
                                    if (autoDeleteMode == "after_view") Icon(Icons.Default.Check, contentDescription = null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Clear Chat History", color = DangerErrorRed) },
                                onClick = {
                                    viewModel.clearChatHistory()
                                    showMenu = false
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = DangerErrorRed)
                                }
                            )
                            if (isGroup && groupCreatedBy == currentUserId) {
                                DropdownMenuItem(
                                    text = { Text("Manage Members 👥") },
                                    onClick = {
                                        viewModel.showManageMembersModal.value = true
                                        showMenu = false
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Group, contentDescription = null)
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Messages Canvas
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 12.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    val isOutgoing = message.sender.id == currentUserId
                    MessageBubble(
                        message = message,
                        isOutgoing = isOutgoing,
                        onImageClick = { url -> selectedPreviewImage = url },
                        onLongClick = { contextMenuMessage = message }
                    )
                }
            }

            // AI Smart Replies Chips Bar
            if (smartReplies.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    smartReplies.take(3).forEach { reply ->
                        SuggestionChip(
                            onClick = { viewModel.sendMessage(reply) },
                            label = { Text(reply, fontSize = 12.sp) },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = SecondaryFixed,
                                labelColor = OnPrimaryFixed
                            )
                        )
                    }
                }
            }

            if (isUploading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = SecondaryIndigo)
            }

            // Message Input Dock or Admin-Only Lock Dock
            if (canSendMessage) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { showEmojiPicker = !showEmojiPicker }) {
                            Icon(
                                imageVector = if (showEmojiPicker) Icons.Default.Keyboard else Icons.Default.SentimentSatisfiedAlt,
                                contentDescription = "Emoji Picker",
                                tint = if (showEmojiPicker) MaterialTheme.colorScheme.primary else TextSecondaryMuted
                            )
                        }

                        IconButton(onClick = {
                            mediaPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) {
                            Icon(Icons.Default.AttachFile, contentDescription = "Attach File", tint = TextSecondaryMuted)
                        }

                        OutlinedTextField(
                            value = messageText,
                            onValueChange = { viewModel.onMessageTextChanged(it) },
                            placeholder = { Text("Message...", fontSize = 14.sp) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        IconButton(
                            onClick = { viewModel.sendMessage() },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = TextSecondaryMuted, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Only Admins Can Send Messages in this Community",
                            fontSize = 13.sp,
                            color = TextSecondaryMuted,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Interactive Emoji Picker Grid
            if (showEmojiPicker) {
                val emojis = listOf(
                    "😊", "😂", "🥰", "👍", "❤️", "🔥", "🙏", "😎", "🎉", "😍",
                    "🙌", "💯", "😴", "😮", "😭", "👏", "⚡", "✨", "🚀", "💡",
                    "🤝", "⭐", "🥳", "🤔", "😇", "💪", "👋", "💬", "🍀", "🎈"
                )

                Surface(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    color = SurfaceWhite,
                    shadowElevation = 4.dp
                ) {
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(6),
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(emojis.size) { idx ->
                            val emoji = emojis[idx]
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        viewModel.onMessageTextChanged(messageText + emoji)
                                    }
                                    .padding(8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(emoji, fontSize = 22.sp)
                            }
                        }
                    }
                }
            }
        }

        // Image Fullscreen Preview Modal
        if (selectedPreviewImage != null) {
            Dialog(
                onDismissRequest = { selectedPreviewImage = null },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.95f))
                        .clickable { selectedPreviewImage = null },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = parseAvatarModel(selectedPreviewImage),
                        contentDescription = "Full Preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentScale = ContentScale.Fit
                    )
                    IconButton(
                        onClick = { selectedPreviewImage = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(24.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = SurfaceWhite)
                    }
                }
            }
        }

        // Message Context Menu Dialog
        if (contextMenuMessage != null) {
            val msg = contextMenuMessage!!
            val isMyMessage = msg.sender.id == currentUserId

            AlertDialog(
                onDismissRequest = { contextMenuMessage = null },
                title = { Text("Message Options") },
                text = {
                    Column {
                        Text(msg.content, fontSize = 14.sp, color = TextSecondaryMuted)
                        Spacer(modifier = Modifier.height(16.dp))

                        if (isMyMessage) {
                            Button(
                                onClick = {
                                    viewModel.deleteMessageForEveryone(msg.id)
                                    contextMenuMessage = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = DangerErrorRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("🗑️ Delete For Everyone", color = SurfaceWhite)
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        OutlinedButton(
                            onClick = {
                                viewModel.deleteMessageForMe(msg.id)
                                contextMenuMessage = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("🗑️ Delete For Me", color = TextPrimaryDark)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { contextMenuMessage = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Manage Community Members Dialog (Admin)
        val showManageMembersModal by viewModel.showManageMembersModal.collectAsState()
        val groupMembers by viewModel.groupMembers.collectAsState()

        if (showManageMembersModal) {
            AlertDialog(
                onDismissRequest = { viewModel.showManageMembersModal.value = false },
                title = { Text("Manage Community Members 👥", fontWeight = FontWeight.Bold) },
                text = {
                    if (groupMembers.isEmpty()) {
                        Text("No members found.", fontSize = 13.sp, color = TextSecondaryMuted)
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                            items(groupMembers) { member ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Box(modifier = Modifier.size(36.dp)) {
                                            if (!member.avatar.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = parseAvatarModel(member.avatar),
                                                    contentDescription = "Avatar",
                                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier.fillMaxSize().clip(CircleShape).background(PrimaryFixed),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(member.getEffectiveName().take(1).uppercase(), fontWeight = FontWeight.Bold, color = OnPrimaryFixed)
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(member.getEffectiveName(), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                            Text("@${member.username}", fontSize = 11.sp, color = TextSecondaryMuted)
                                        }
                                    }

                                    if (member.id != currentUserId) {
                                        IconButton(onClick = { viewModel.removeMember(member.id) }) {
                                            Icon(Icons.Default.PersonRemove, contentDescription = "Remove Member", tint = DangerErrorRed)
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.showManageMembersModal.value = false }) {
                        Text("Close")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(
    message: Message,
    isOutgoing: Boolean,
    onImageClick: (String) -> Unit,
    onLongClick: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isOutgoing) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isOutgoing) 16.dp else 4.dp,
                        bottomEnd = if (isOutgoing) 4.dp else 16.dp
                    )
                )
                .combinedClickable(
                    onClick = {
                        val imageUrl = message.getImageUrl()
                        if (imageUrl != null) {
                            onImageClick(imageUrl)
                        }
                    },
                    onLongClick = onLongClick
                ),
            color = if (isOutgoing) PrimaryNavy else MaterialTheme.colorScheme.surface,
            border = if (!isOutgoing) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (!isOutgoing && message.sender.getEffectiveName().isNotBlank()) {
                    Text(
                        text = message.sender.getEffectiveName(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = SecondaryIndigo
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                val imageUrl = message.getImageUrl()
                if (imageUrl != null) {
                    AsyncImage(
                        model = parseAvatarModel(imageUrl),
                        contentDescription = "Message Image",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onImageClick(imageUrl) },
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(
                        text = message.content,
                        fontSize = 14.sp,
                        color = if (isOutgoing) SurfaceWhite else MaterialTheme.colorScheme.onSurface
                    )
                }

                val formattedTime = formatMessageTime(message.createdAt)
                if (formattedTime.isNotBlank() || isOutgoing) {
                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (formattedTime.isNotBlank()) {
                            Text(
                                text = formattedTime,
                                fontSize = 10.sp,
                                color = if (isOutgoing) SurfaceWhite.copy(alpha = 0.7f) else TextSecondaryMuted
                            )
                        }

                        if (isOutgoing) {
                            Spacer(modifier = Modifier.width(4.dp))
                            val isRead = message.readBy.isNotEmpty()
                            Icon(
                                imageVector = if (isRead) Icons.Default.DoneAll else Icons.Default.Check,
                                contentDescription = "Read Receipt",
                                tint = if (isRead) Color(0xFF4CAF50) else SurfaceWhite.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatMessageTime(rawTimestamp: String): String {
    val timeMs = rawTimestamp.toLongOrNull() ?: return ""
    return try {
        val sdf = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.getDefault())
        sdf.format(java.util.Date(timeMs))
    } catch (e: Exception) {
        ""
    }
}
