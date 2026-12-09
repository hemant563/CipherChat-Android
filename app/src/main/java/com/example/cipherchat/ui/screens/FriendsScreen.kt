package com.example.cipherchat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.cipherchat.data.model.ChatConversation
import com.example.cipherchat.data.model.User
import com.example.cipherchat.data.model.parseAvatarModel
import com.example.cipherchat.ui.theme.*
import com.example.cipherchat.ui.viewmodel.BottomNavDestination
import com.example.cipherchat.ui.viewmodel.CallOverlayViewModel
import com.example.cipherchat.ui.viewmodel.HomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(
    homeViewModel: HomeViewModel,
    callOverlayViewModel: CallOverlayViewModel,
    onOpenChat: (ChatConversation, User) -> Unit,
    onNavigateDestination: (BottomNavDestination) -> Unit
) {
    val friends by homeViewModel.contactsList.collectAsState()
    val onlineUsers by homeViewModel.onlineUsers.collectAsState()
    val pendingRequests by homeViewModel.pendingRequests.collectAsState()
    val pinVerificationChatId by homeViewModel.pinVerificationChatId.collectAsState()
    val enteredPin by homeViewModel.enteredPin.collectAsState()
    val pinError by homeViewModel.pinError.collectAsState()
    val showPinSetupModal by homeViewModel.showPinSetupModal.collectAsState()
    val newPin by homeViewModel.newPin.collectAsState()
    val pinSetupError by homeViewModel.pinSetupError.collectAsState()
    val conversations by homeViewModel.conversations.collectAsState()
    val currentUser by homeViewModel.currentUser.collectAsState()
    val currentUserId = currentUser?.id ?: ""

    var searchQuery by remember { mutableStateOf("") }

    val filteredFriends = remember(friends, searchQuery) {
        if (searchQuery.isBlank()) {
            friends
        } else {
            val q = searchQuery.trim().removePrefix("@")
            friends.filter { friend ->
                friend.username.contains(q, ignoreCase = true) ||
                friend.getEffectiveName().contains(q, ignoreCase = true)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Friends",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "${friends.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { homeViewModel.openAddContactModal() }) {
                        Icon(
                            Icons.Default.PersonAdd,
                            contentDescription = "Add Friend",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    Box {
                        IconButton(onClick = { homeViewModel.showPendingRequestsModal.value = true }) {
                            Icon(
                                Icons.Default.Notifications,
                                contentDescription = "Pending Requests",
                                tint = MaterialTheme.colorScheme.primary
                            )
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
                currentDestination = BottomNavDestination.FRIENDS,
                onNavigate = onNavigateDestination
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Search Field
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                TextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search friends...", fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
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

            if (filteredFriends.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PeopleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = TextSecondaryMuted
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (searchQuery.isNotBlank()) "No friends match your search" else "No friends added yet",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Add friends by username to start encrypted messaging & calls",
                            fontSize = 12.sp,
                            color = TextSecondaryMuted,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { homeViewModel.openAddContactModal() },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Friend")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    items(filteredFriends, key = { it.id }) { friend ->
                        val isOnline = onlineUsers[friend.id] == true
                        val isLocked = conversations.any { conv -> conv.getFriendUser(currentUserId)?.id == friend.id && conv.lockedBy.contains(currentUserId) }
                        FriendCard(
                            friend = friend,
                            isOnline = isOnline,
                            isLocked = isLocked,
                            onMessageClick = {
                                homeViewModel.startDirectConversationWithFriend(friend) { conv ->
                                    val isLocked = conv.lockedBy.contains(currentUserId)
                                    if (isLocked) {
                                        homeViewModel.pinVerificationChatId.value = conv.id
                                    } else {
                                        onOpenChat(conv, friend)
                                    }
                                }
                            },
                            onCallClick = { type ->
                                callOverlayViewModel.initiateCall(
                                    targetUserId = friend.id,
                                    targetName = friend.getEffectiveName(),
                                    targetAvatar = friend.avatar,
                                    callType = type
                                )
                            }
                        )
                    }
                }
            }
        }

        // PIN Verification Dialog for Friends Screen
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
                        homeViewModel.verifyChatPin(chatId) {
                            val targetConv = conversations.firstOrNull { it.id == chatId }
                            if (targetConv != null) {
                                val friendUser = targetConv.getFriendUser(currentUserId)
                                if (friendUser != null) {
                                    onOpenChat(targetConv, friendUser)
                                }
                            }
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

        // Set 4-Digit Master PIN Dialog for Friends Screen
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
    }
}

@Composable
fun FriendCard(
    friend: User,
    isOnline: Boolean,
    isLocked: Boolean = false,
    onMessageClick: () -> Unit,
    onCallClick: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable { onMessageClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(52.dp)) {
                if (!friend.avatar.isNullOrBlank()) {
                    AsyncImage(
                        model = parseAvatarModel(friend.avatar),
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
                            friend.getEffectiveName().take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            color = OnPrimaryFixed,
                            fontSize = 18.sp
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
                                contentDescription = "Locked Chat",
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
                        text = friend.getEffectiveName(),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (friend.isVerified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Verified",
                            tint = if (friend.verifiedTier == "admin" || friend.verifiedTier == "yearly") VerifiedGoldAdmin else VerifiedBluePremium,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (isLocked) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Locked Chat",
                            tint = SecondaryIndigo,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = "@${friend.username}",
                    fontSize = 12.sp,
                    color = TextSecondaryMuted
                )
                val bio = friend.bio
                if (!bio.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = bio,
                        fontSize = 11.sp,
                        color = TextSecondaryMuted,
                        maxLines = 1
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onCallClick("audio") }) {
                    Icon(Icons.Default.Call, contentDescription = "Voice Call", tint = MaterialTheme.colorScheme.primary)
                }

                IconButton(onClick = { onCallClick("video") }) {
                    Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = MaterialTheme.colorScheme.primary)
                }

                IconButton(
                    onClick = onMessageClick,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Chat,
                        contentDescription = "Message",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
