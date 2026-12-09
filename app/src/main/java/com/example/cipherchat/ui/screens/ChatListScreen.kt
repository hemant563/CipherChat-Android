package com.example.cipherchat.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.cipherchat.data.model.ChatConversation
import com.example.cipherchat.data.model.User
import com.example.cipherchat.data.model.parseAvatarModel
import com.example.cipherchat.data.socket.SocketManager
import com.example.cipherchat.ui.theme.*
import com.example.cipherchat.ui.viewmodel.*
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.example.cipherchat.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(
    homeViewModel: HomeViewModel,
    onChatClick: (ChatConversation) -> Unit,
    onNavigateDestination: (BottomNavDestination) -> Unit
) {
    val conversations by homeViewModel.conversations.collectAsState()
    val searchQuery by homeViewModel.searchQuery.collectAsState()
    val filteredContacts by homeViewModel.filteredContacts.collectAsState()
    val pendingRequests by homeViewModel.pendingRequests.collectAsState()
    val currentUser by homeViewModel.currentUser.collectAsState()
    val onlineUsers by homeViewModel.onlineUsers.collectAsState()

    val showAddContactModal by homeViewModel.showAddContactModal.collectAsState()
    val addContactUsername by homeViewModel.addContactUsername.collectAsState()
    val addContactError by homeViewModel.addContactError.collectAsState()
    val addContactSuccess by homeViewModel.addContactSuccess.collectAsState()

    val showPendingRequestsModal by homeViewModel.showPendingRequestsModal.collectAsState()

    val pinVerificationChatId by homeViewModel.pinVerificationChatId.collectAsState()
    val enteredPin by homeViewModel.enteredPin.collectAsState()
    val pinError by homeViewModel.pinError.collectAsState()
    val showPinSetupModal by homeViewModel.showPinSetupModal.collectAsState()
    val newPin by homeViewModel.newPin.collectAsState()
    val pinSetupError by homeViewModel.pinSetupError.collectAsState()

    // Context Menu Chat Target
    var contextMenuChat by remember { mutableStateOf<ChatConversation?>(null) }

    val approvedContacts by homeViewModel.contactsList.collectAsState()

    val currentUserId = currentUser?.id ?: ""

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val logoPainter = rememberAndroidDrawablePainter(R.mipmap.ic_launcher_round) ?: painterResource(id = R.drawable.ic_launcher_foreground)
                        Image(
                            painter = logoPainter,
                            contentDescription = "App Logo",
                            modifier = Modifier.size(36.dp).clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("CipherChat", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    "🔒 Encrypted",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { homeViewModel.openAddContactModal() }) {
                        Icon(Icons.Default.PersonAdd, contentDescription = "Add Contact", tint = MaterialTheme.colorScheme.primary)
                    }

                    Box {
                        IconButton(onClick = { homeViewModel.showPendingRequestsModal.value = true }) {
                            Icon(Icons.Default.Notifications, contentDescription = "Pending Requests", tint = MaterialTheme.colorScheme.primary)
                        }
                        if (pendingRequests.isNotEmpty()) {
                            Badge(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp),
                                containerColor = DangerErrorRed
                            ) {
                                Text("${pendingRequests.size}", color = SurfaceWhite, fontSize = 10.sp)
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            BottomNavigationBar(
                currentDestination = BottomNavDestination.CHATS,
                onNavigate = onNavigateDestination
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Translucent Search Bar
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    TextField(
                        value = searchQuery,
                        onValueChange = { homeViewModel.searchQuery.value = it },
                        placeholder = { Text("Search chats or messages...", fontSize = 14.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { homeViewModel.searchQuery.value = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = null)
                                }
                            }
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (conversations.isEmpty() && filteredContacts.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Forum, contentDescription = null, modifier = Modifier.size(64.dp), tint = TextSecondaryMuted)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(if (searchQuery.isNotBlank()) "No matching results" else "No active conversations", color = TextSecondaryMuted)
                            Text(if (searchQuery.isNotBlank()) "Try searching for a different username" else "Tap + to add a contact or start a chat", fontSize = 12.sp, color = TextSecondaryMuted)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 80.dp)
                    ) {
                        if (searchQuery.isNotBlank() && filteredContacts.isNotEmpty()) {
                            item {
                                Text(
                                    text = "FRIENDS & CONTACTS",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp)
                                )
                            }
                            items(filteredContacts, key = { "contact_${it.id}" }) { friend ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            homeViewModel.startDirectConversationWithFriend(friend) { conv ->
                                                onChatClick(conv)
                                            }
                                        },
                                    color = MaterialTheme.colorScheme.surface,
                                    shadowElevation = 1.dp
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier.size(48.dp)) {
                                            if (!friend.avatar.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = parseAvatarModel(friend.avatar),
                                                    contentDescription = "Avatar",
                                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier.fillMaxSize().clip(CircleShape).background(PrimaryFixed),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(friend.getEffectiveName().take(1).uppercase(), fontWeight = FontWeight.Bold, color = OnPrimaryFixed)
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(friend.getEffectiveName(), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                            Text("@${friend.username}", fontSize = 12.sp, color = TextSecondaryMuted)
                                        }
                                        Icon(Icons.Default.Chat, contentDescription = "Message", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                            if (conversations.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "ACTIVE CHATS",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp)
                                    )
                                }
                            }
                        }

                        items(conversations, key = { it.id }) { chat ->
                            val isLocked = chat.lockedBy.contains(currentUserId)
                            val friend = chat.getFriendUser(currentUserId)
                            val title = chat.getTitle(currentUserId)
                            val avatarUrl = chat.getAvatarUrl(currentUserId)
                            val isOnline = friend?.let { onlineUsers[it.id] == true } ?: false

                            ConversationCard(
                                conversation = chat,
                                title = title,
                                avatarUrl = avatarUrl,
                                isOnline = isOnline,
                                isLocked = isLocked,
                                friend = friend,
                                currentUserId = currentUserId,
                                onClick = {
                                    if (isLocked) {
                                        homeViewModel.pinVerificationChatId.value = chat.id
                                    } else {
                                        onChatClick(chat)
                                    }
                                },
                                onLongClick = {
                                    contextMenuChat = chat
                                }
                            )
                        }
                    }
                }
            }
        }

        // Add Contact Dialog Modal
        if (showAddContactModal) {
            AlertDialog(
                onDismissRequest = { homeViewModel.showAddContactModal.value = false },
                title = { Text("Add Contact") },
                text = {
                    Column {
                        Text("Enter the @username of the person you want to add:")
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = addContactUsername,
                            onValueChange = { homeViewModel.addContactUsername.value = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (addContactError != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(addContactError!!, color = DangerErrorRed, fontSize = 12.sp)
                        }

                        if (addContactSuccess != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(addContactSuccess!!, color = OnlineGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { homeViewModel.sendContactRequest() }) {
                        Text("Send Request")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { homeViewModel.showAddContactModal.value = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Pending Requests Modal
        if (showPendingRequestsModal) {
            AlertDialog(
                onDismissRequest = { homeViewModel.showPendingRequestsModal.value = false },
                title = { Text("Pending Contact Requests") },
                text = {
                    if (pendingRequests.isEmpty()) {
                        Text("No pending contact requests")
                    } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
                            items(pendingRequests) { req ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        req.sender.getEffectiveName(),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { homeViewModel.acceptContactRequest(req) }) {
                                        Icon(Icons.Default.Check, contentDescription = "Accept", tint = OnlineGreen)
                                    }
                                    IconButton(onClick = { homeViewModel.rejectContactRequest(req.id) }) {
                                        Icon(Icons.Default.Close, contentDescription = "Reject", tint = DangerErrorRed)
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { homeViewModel.showPendingRequestsModal.value = false }) {
                        Text("Close")
                    }
                }
            )
        }

        // PIN Verification Dialog
        if (pinVerificationChatId != null) {
            AlertDialog(
                onDismissRequest = { homeViewModel.pinVerificationChatId.value = null },
                title = { Text("🔒 Locked Conversation") },
                text = {
                    Column {
                        Text("This chat account is locked. Enter your 4-digit Master PIN to open:")
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = enteredPin,
                            onValueChange = { 
                                homeViewModel.enteredPin.value = it 
                                if (homeViewModel.pinError.value != null) {
                                    homeViewModel.pinError.value = null
                                }
                            },
                            label = { Text("4-Digit Master PIN") },
                            isError = pinError != null,
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (pinError != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = pinError!!,
                                color = DangerErrorRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val chatId = pinVerificationChatId ?: return@Button
                        val targetChat = conversations.firstOrNull { it.id == chatId } ?: return@Button
                        homeViewModel.verifyChatPin(chatId) {
                            onChatClick(targetChat)
                        }
                    }) {
                        Text("Unlock & Access")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { homeViewModel.pinVerificationChatId.value = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Set 4-Digit Master PIN Dialog
        if (showPinSetupModal) {
            AlertDialog(
                onDismissRequest = { homeViewModel.showPinSetupModal.value = false },
                title = { Text("🔑 Set 4-Digit Master PIN") },
                text = {
                    Column {
                        Text("Please set a 4-digit Master PIN first to lock and secure your conversations:")
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { 
                                if (it.length <= 4 && it.all { char -> char.isDigit() }) homeViewModel.newPin.value = it 
                                if (homeViewModel.pinSetupError.value != null) homeViewModel.pinSetupError.value = null
                            },
                            label = { Text("4-Digit PIN") },
                            isError = pinSetupError != null,
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (pinSetupError != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = pinSetupError!!,
                                color = DangerErrorRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        homeViewModel.setupMasterPinAndLock()
                    }) {
                        Text("Save PIN")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { homeViewModel.showPinSetupModal.value = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Context Menu Dropdown / Dialog
        if (contextMenuChat != null) {
            val target = contextMenuChat!!
            AlertDialog(
                onDismissRequest = { contextMenuChat = null },
                title = { Text(target.getTitle(currentUserId)) },
                text = {
                    Column {
                        ListItem(
                            headlineContent = { Text(if (target.lockedBy.contains(currentUserId)) "Unlock Chat" else "Lock Chat with PIN") },
                            leadingContent = { Icon(Icons.Default.Lock, contentDescription = null) },
                            modifier = Modifier.combinedClickable(onClick = {
                                homeViewModel.toggleChatLock(target.id)
                                contextMenuChat = null
                            })
                        )
                        ListItem(
                            headlineContent = { Text("Clear Chat History", color = DangerErrorRed) },
                            leadingContent = { Icon(Icons.Default.Delete, contentDescription = null, tint = DangerErrorRed) },
                            modifier = Modifier.combinedClickable(onClick = {
                                homeViewModel.clearChatHistory(target.id)
                                contextMenuChat = null
                            })
                        )
                        val friend = target.getFriendUser(currentUserId)
                        if (friend != null) {
                            ListItem(
                                headlineContent = { Text("Block User", color = DangerErrorRed) },
                                leadingContent = { Icon(Icons.Default.Block, contentDescription = null, tint = DangerErrorRed) },
                                modifier = Modifier.combinedClickable(onClick = {
                                    homeViewModel.blockUser(friend.id)
                                    contextMenuChat = null
                                })
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { contextMenuChat = null }) {
                        Text("Close")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationCard(
    conversation: ChatConversation,
    title: String,
    avatarUrl: String?,
    isOnline: Boolean,
    isLocked: Boolean,
    friend: User?,
    currentUserId: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar Container with 12.dp green dot indicator
            Box(modifier = Modifier.size(52.dp)) {
                if (!avatarUrl.isNull_or_empty()) {
                    AsyncImage(
                        model = parseAvatarModel(avatarUrl),
                        contentDescription = "Avatar",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(PrimaryFixed),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title.take(1).uppercase(),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = OnPrimaryFixed
                        )
                    }
                }

                if (isOnline) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(SurfaceWhite)
                            .padding(2.dp)
                            .align(Alignment.BottomEnd)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(OnlineGreen)
                        )
                    }
                }

                if (isLocked) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(SurfaceWhite)
                            .padding(2.dp)
                            .align(Alignment.TopEnd)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(SecondaryIndigo),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Locked",
                                tint = SurfaceWhite,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (friend?.isVerified == true) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Verified",
                            tint = if (friend.verifiedTier == "admin" || friend.verifiedTier == "yearly") VerifiedGoldAdmin else VerifiedBluePremium,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    if (conversation.lockedBy.contains(currentUserId)) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Locked",
                            tint = SecondaryIndigo,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                if (isLocked) {
                    Text(
                        text = "🔒 Locked Chat",
                        fontSize = 13.sp,
                        color = TextSecondaryMuted,
                        fontWeight = FontWeight.Medium
                    )
                } else {
                    val fallbackUsername = if (conversation.isGroupChat) "Group" else friend?.username?.let { "@$it" } ?: ""

                    Text(
                        text = fallbackUsername,
                        fontSize = 13.sp,
                        color = TextSecondaryMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                if (conversation.unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(PrimaryNavy)
                    )
                }
            }
        }
    }
}

@Composable
fun BottomNavigationBar(
    currentDestination: BottomNavDestination,
    onNavigate: (BottomNavDestination) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp
    ) {
        NavigationBarItem(
            selected = currentDestination == BottomNavDestination.CHATS,
            onClick = { onNavigate(BottomNavDestination.CHATS) },
            icon = { Icon(Icons.Default.Chat, contentDescription = "Chats") },
            label = { Text("Chats") }
        )

        NavigationBarItem(
            selected = currentDestination == BottomNavDestination.FRIENDS,
            onClick = { onNavigate(BottomNavDestination.FRIENDS) },
            icon = { Icon(Icons.Default.People, contentDescription = "Friends") },
            label = { Text("Friends") }
        )

        NavigationBarItem(
            selected = currentDestination == BottomNavDestination.CALLS,
            onClick = { onNavigate(BottomNavDestination.CALLS) },
            icon = { Icon(Icons.Default.Call, contentDescription = "Calls") },
            label = { Text("Calls") }
        )

        NavigationBarItem(
            selected = currentDestination == BottomNavDestination.SETTINGS,
            onClick = { onNavigate(BottomNavDestination.SETTINGS) },
            icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
            label = { Text("Settings") }
        )
    }
}

private fun String?.isNull_or_empty(): Boolean = this == null || this.isBlank()
