package com.example.cipherchat.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.cipherchat.data.webrtc.CallState
import com.example.cipherchat.ui.theme.*
import com.example.cipherchat.ui.viewmodel.CallOverlayViewModel
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@Composable
fun CallOverlay(viewModel: CallOverlayViewModel) {
    val callState by viewModel.callState.collectAsState()
    val isMuted by viewModel.isMuted.collectAsState()
    val isCameraOff by viewModel.isCameraOff.collectAsState()
    val isSpeakerOn by viewModel.isSpeakerOn.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val audioGranted = permissions[Manifest.permission.RECORD_AUDIO] ?: true
        if (audioGranted) {
            viewModel.acceptCall()
        }
    }

    if (callState is CallState.Idle) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when (val state = callState) {
            is CallState.RingingIncoming -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(modifier = Modifier.height(60.dp))
                        AvatarView(state.callerAvatar, state.callerName)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(state.callerName, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
                        Text("Incoming ${state.callType.uppercase()} Call...", fontSize = 14.sp, color = SecondaryFixed)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        // Reject Button
                        IconButton(
                            onClick = { viewModel.rejectCall() },
                            modifier = Modifier.size(64.dp).clip(CircleShape).background(DangerErrorRed)
                        ) {
                            Icon(Icons.Default.CallEnd, contentDescription = "Reject", tint = SurfaceWhite, modifier = Modifier.size(32.dp))
                        }

                        // Accept Button
                        val context = androidx.compose.ui.platform.LocalContext.current
                        IconButton(
                            onClick = {
                                val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                if (hasAudio && hasCam) {
                                    viewModel.acceptCall()
                                } else {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.RECORD_AUDIO,
                                            Manifest.permission.CAMERA
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.size(64.dp).clip(CircleShape).background(OnlineGreen)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = "Accept", tint = SurfaceWhite, modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }
            is CallState.CallingOutgoing -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(modifier = Modifier.height(60.dp))
                        AvatarView(state.targetAvatar, state.targetName)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(state.targetName, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
                        Text("Calling...", fontSize = 14.sp, color = SecondaryFixed)
                    }

                    IconButton(
                        onClick = { viewModel.endCall() },
                        modifier = Modifier.size(64.dp).clip(CircleShape).background(DangerErrorRed)
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "End Call", tint = SurfaceWhite, modifier = Modifier.size(32.dp))
                    }
                }
            }
            is CallState.Connected -> {
                // Video / Active Call Layout
                var localRenderer: SurfaceViewRenderer? by remember { mutableStateOf(null) }
                var remoteRenderer: SurfaceViewRenderer? by remember { mutableStateOf(null) }

                LaunchedEffect(localRenderer, remoteRenderer) {
                    if (localRenderer != null && remoteRenderer != null) {
                        viewModel.initSurfaceViews(localRenderer!!, remoteRenderer!!)
                    }
                }

                if (state.callType == "video") {
                    // Remote Full Screen Video
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                remoteRenderer = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Local PiP Video in Top Right
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 40.dp, end = 16.dp)
                            .size(width = 110.dp, height = 160.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.DarkGray)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                SurfaceViewRenderer(ctx).apply {
                                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                    localRenderer = this
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    // Audio Call Connected View
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 100.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AvatarView(state.targetAvatar, state.targetName)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(state.targetName, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
                        Text("Call Connected", fontSize = 14.sp, color = OnlineGreen)
                    }
                }

                // Bottom In-Call Control Bar
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(24.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Black.copy(alpha = 0.75f)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Mute Button
                        IconButton(
                            onClick = { viewModel.toggleMute() },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isMuted) DangerErrorRed else SurfaceWhite.copy(alpha = 0.2f))
                        ) {
                            Icon(if (isMuted) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = "Mute", tint = SurfaceWhite)
                        }

                        // Toggle Camera
                        if (state.callType == "video") {
                            IconButton(
                                onClick = { viewModel.toggleCamera() },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isCameraOff) DangerErrorRed else SurfaceWhite.copy(alpha = 0.2f))
                            ) {
                                Icon(if (isCameraOff) Icons.Default.VideocamOff else Icons.Default.Videocam, contentDescription = "Camera", tint = SurfaceWhite)
                            }

                            // Switch Camera
                            IconButton(
                                onClick = { viewModel.switchCamera() },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(SurfaceWhite.copy(alpha = 0.2f))
                            ) {
                                Icon(Icons.Default.Cameraswitch, contentDescription = "Switch Camera", tint = SurfaceWhite)
                            }
                        }

                        // Speaker Button
                        IconButton(
                            onClick = { viewModel.toggleSpeaker() },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSpeakerOn) SecondaryIndigo else SurfaceWhite.copy(alpha = 0.2f))
                        ) {
                            Icon(if (isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff, contentDescription = "Speaker", tint = SurfaceWhite)
                        }

                        // Hang Up Button
                        IconButton(
                            onClick = { viewModel.endCall() },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(DangerErrorRed)
                        ) {
                            Icon(Icons.Default.CallEnd, contentDescription = "Hang Up", tint = SurfaceWhite)
                        }
                    }
                }
            }
            is CallState.Ended -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(state.reason, fontSize = 20.sp, color = SurfaceWhite, fontWeight = FontWeight.Bold)
                }
            }
            else -> {}
        }
    }
}

@Composable
fun AvatarView(avatarUrl: String?, name: String) {
    Box(modifier = Modifier.size(100.dp)) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "Avatar",
                modifier = Modifier.fillMaxSize().clip(CircleShape),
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
                Text(name.take(1).uppercase(), fontSize = 36.sp, fontWeight = FontWeight.Bold, color = OnPrimaryFixed)
            }
        }
    }
}
