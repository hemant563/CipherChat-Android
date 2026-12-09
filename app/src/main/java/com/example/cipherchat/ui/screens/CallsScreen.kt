package com.example.cipherchat.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.cipherchat.data.model.CallRecord
import com.example.cipherchat.data.model.parseAvatarModel
import com.example.cipherchat.ui.theme.*
import com.example.cipherchat.ui.viewmodel.BottomNavDestination
import com.example.cipherchat.ui.viewmodel.CallFilter
import com.example.cipherchat.ui.viewmodel.CallOverlayViewModel
import com.example.cipherchat.ui.viewmodel.CallsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsScreen(
    viewModel: CallsViewModel,
    callOverlayViewModel: CallOverlayViewModel,
    onNavigateDestination: (BottomNavDestination) -> Unit
) {
    val callHistory by viewModel.callHistory.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    
    var pendingRedialRecord by remember { mutableStateOf<CallRecord?>(null) }
    
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val record = pendingRedialRecord ?: return@rememberLauncherForActivityResult
        val audioGranted = permissions[android.Manifest.permission.RECORD_AUDIO] == true
        if (audioGranted) {
            val isVideo = record.type == "video"
            if (isVideo && permissions[android.Manifest.permission.CAMERA] != true) return@rememberLauncherForActivityResult
            
            callOverlayViewModel.initiateCall(
                targetUserId = record.recipient.id,
                targetName = record.recipient.getEffectiveName(),
                targetAvatar = record.recipient.avatar,
                callType = record.type
            )
            pendingRedialRecord = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Calls", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            BottomNavigationBar(
                currentDestination = BottomNavDestination.CALLS,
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
            // Segmented Filter Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BorderSubtle.copy(alpha = 0.5f))
                    .padding(4.dp)
            ) {
                TabButton(
                    title = "All Calls",
                    selected = selectedFilter == CallFilter.ALL,
                    modifier = Modifier.weight(1f)
                ) {
                    viewModel.selectedFilter.value = CallFilter.ALL
                }

                TabButton(
                    title = "Missed Calls",
                    selected = selectedFilter == CallFilter.MISSED,
                    modifier = Modifier.weight(1f)
                ) {
                    viewModel.selectedFilter.value = CallFilter.MISSED
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryNavy)
                }
            } else if (callHistory.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(64.dp), tint = TextSecondaryMuted)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No call records found", color = TextSecondaryMuted)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    items(callHistory, key = { it.id }) { record ->
                        CallRecordCard(
                            record = record,
                            onRedial = {
                                pendingRedialRecord = record
                                if (record.type == "video") {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            android.Manifest.permission.RECORD_AUDIO,
                                            android.Manifest.permission.CAMERA
                                        )
                                    )
                                } else {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            android.Manifest.permission.RECORD_AUDIO
                                        )
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CallRecordCard(
    record: CallRecord,
    onRedial: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp)) {
                if (!record.recipient.avatar.isNullOrBlank()) {
                    AsyncImage(
                        model = parseAvatarModel(record.recipient.avatar),
                        contentDescription = "Avatar",
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize().clip(CircleShape).background(PrimaryFixed),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(record.recipient.getEffectiveName().take(1).uppercase(), fontWeight = FontWeight.Bold, color = OnPrimaryFixed)
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(record.recipient.getEffectiveName(), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val icon = when (record.status) {
                        "incoming" -> Icons.Default.CallReceived
                        "outgoing" -> Icons.Default.CallMade
                        else -> Icons.Default.CallMissed
                    }
                    val tint = if (record.status == "missed") DangerErrorRed else OnlineGreen
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("${record.duration} • ${record.timestamp}", fontSize = 12.sp, color = TextSecondaryMuted)
                }
            }

            IconButton(onClick = onRedial) {
                Icon(
                    imageVector = if (record.type == "video") Icons.Default.Videocam else Icons.Default.Call,
                    contentDescription = "Redial",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
