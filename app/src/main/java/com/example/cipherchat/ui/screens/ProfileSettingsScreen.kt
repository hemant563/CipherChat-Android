package com.example.cipherchat.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.cipherchat.data.model.parseAvatarModel
import com.example.cipherchat.ui.theme.*
import com.example.cipherchat.ui.viewmodel.BottomNavDestination
import com.example.cipherchat.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSettingsScreen(
    viewModel: SettingsViewModel,
    onNavigatePremium: () -> Unit,
    onLoggedOut: () -> Unit,
    onNavigateDestination: (BottomNavDestination) -> Unit
) {
    val user by viewModel.currentUser.collectAsState()
    val currentTheme by viewModel.themeMode.collectAsState()

    val showEditProfileModal by viewModel.showEditProfileModal.collectAsState()
    val editDisplayName by viewModel.editDisplayName.collectAsState()
    val editBio by viewModel.editBio.collectAsState()

    val showPinSetupModal by viewModel.showPinSetupModal.collectAsState()
    val newPin by viewModel.newPin.collectAsState()
    val oldPin by viewModel.oldPin.collectAsState()
    val pinSetupError by viewModel.pinSetupError.collectAsState()

    val showLogoutModal by viewModel.showLogoutModal.collectAsState()
    val isUploading by viewModel.isUploading.collectAsState()

    var showThemeDropdown by remember { mutableStateOf(false) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let { viewModel.updateAvatar(it) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            BottomNavigationBar(
                currentDestination = BottomNavDestination.SETTINGS,
                onNavigate = onNavigateDestination
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            // Profile Header Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(modifier = Modifier.size(90.dp)) {
                            if (!user?.avatar.isNullOrBlank()) {
                                AsyncImage(
                                    model = parseAvatarModel(user?.avatar),
                                    contentDescription = "Profile Picture",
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
                                        text = user?.getEffectiveName()?.take(1)?.uppercase() ?: "U",
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = OnPrimaryFixed
                                    )
                                }
                            }

                            // Camera Edit Badge
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(PrimaryNavy)
                                    .clickable {
                                        avatarPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                    .align(Alignment.BottomEnd),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = "Edit Avatar", tint = SurfaceWhite, modifier = Modifier.size(16.dp))
                            }
                        }

                        if (isUploading) {
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(modifier = Modifier.width(100.dp), color = SecondaryIndigo)
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(user?.getEffectiveName() ?: "User", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            if (user?.isVerified == true) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Verified",
                                    tint = if (user?.verifiedTier == "admin" || user?.verifiedTier == "yearly") VerifiedGoldAdmin else VerifiedBluePremium,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Text("@${user?.username ?: ""}", fontSize = 13.sp, color = TextSecondaryMuted)

                        if (!user?.bio.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(user?.bio!!, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = {
                                viewModel.editDisplayName.value = user?.displayName ?: ""
                                viewModel.editBio.value = user?.bio ?: ""
                                viewModel.showEditProfileModal.value = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryFixed),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Edit Profile", color = OnPrimaryFixed)
                        }
                    }
                }
            }

            // Premium Plan Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable(onClick = onNavigatePremium),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = PrimaryNavy)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = VerifiedGoldAdmin, modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("CipherChat Premium", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
                            Text(
                                if (user?.isPremium == true) "You are a Premium Member! 🌟" else "Unlock AI Smart Replies, Badges & HD Media",
                                fontSize = 12.sp,
                                color = SecondaryFixed
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = SurfaceWhite)
                    }
                }
            }

            // Appearance & Theme Section
            item {
                SectionHeader("APPEARANCE & THEME")
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Box {
                        ListItem(
                            headlineContent = { Text("App Theme Mode") },
                            supportingContent = {
                                Text(
                                    when (currentTheme) {
                                        "light" -> "Light Theme ☀️"
                                        "dark" -> "Dark Theme 🌙"
                                        else -> "System Default 📱"
                                    }
                                )
                            },
                            leadingContent = { Icon(Icons.Default.Palette, contentDescription = null) },
                            modifier = Modifier.clickable { showThemeDropdown = true }
                        )

                        DropdownMenu(
                            expanded = showThemeDropdown,
                            onDismissRequest = { showThemeDropdown = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("System Default 📱") },
                                onClick = {
                                    viewModel.setThemeMode("system")
                                    showThemeDropdown = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Light Theme ☀️") },
                                onClick = {
                                    viewModel.setThemeMode("light")
                                    showThemeDropdown = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Dark Theme 🌙") },
                                onClick = {
                                    viewModel.setThemeMode("dark")
                                    showThemeDropdown = false
                                }
                            )
                        }
                    }
                }
            }

            // Privacy & Security Section
            item {
                SectionHeader("PRIVACY & SECURITY")
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column {
                        ListItem(
                            headlineContent = { Text("Hide Active Status") },
                            supportingContent = { Text("Hide green online dot from contacts") },
                            leadingContent = { Icon(Icons.Default.VisibilityOff, contentDescription = null) },
                            trailingContent = {
                                Switch(
                                    checked = user?.settings?.privacy?.hideActiveStatus == true,
                                    onCheckedChange = { viewModel.toggleHideActiveStatus(it) }
                                )
                            }
                        )
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.5f))
                        ListItem(
                            headlineContent = { Text("Read Receipts") },
                            supportingContent = { Text("Show double green checkmarks on read messages") },
                            leadingContent = { Icon(Icons.Default.DoneAll, contentDescription = null) },
                            trailingContent = {
                                Switch(
                                    checked = user?.settings?.privacy?.readReceipts == true,
                                    onCheckedChange = { viewModel.toggleReadReceipts(it) }
                                )
                            }
                        )
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.5f))
                        ListItem(
                            headlineContent = { Text("Chat Lock Master PIN") },
                            supportingContent = { Text(if (!user?.chatPin.isNullOrBlank()) "PIN Configured 🔒" else "Not set") },
                            leadingContent = { Icon(Icons.Default.Lock, contentDescription = null) },
                            modifier = Modifier.clickable { viewModel.showPinSetupModal.value = true }
                        )
                    }
                }
            }

            // Notification Preferences
            item {
                SectionHeader("NOTIFICATION PREFERENCES")
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column {
                        ListItem(
                            headlineContent = { Text("Vibrate / Haptic Feedback") },
                            leadingContent = { Icon(Icons.Default.Vibration, contentDescription = null) },
                            trailingContent = {
                                Switch(
                                    checked = user?.settings?.notifications?.vibrate == true,
                                    onCheckedChange = { viewModel.updateNotificationSettings(vibrate = it) }
                                )
                            }
                        )
                        HorizontalDivider(color = BorderSubtle.copy(alpha = 0.5f))
                        ListItem(
                            headlineContent = { Text("In-App Alerts") },
                            leadingContent = { Icon(Icons.Default.NotificationsActive, contentDescription = null) },
                            trailingContent = {
                                Switch(
                                    checked = user?.settings?.notifications?.inAppAlerts == true,
                                    onCheckedChange = { viewModel.updateNotificationSettings(inAppAlerts = it) }
                                )
                            }
                        )
                    }
                }
            }

            // Active Sessions / Devices
            item {
                SectionHeader("ACTIVE SESSIONS & DEVICES")
            }

            val devices = user?.trustedDevices ?: emptyList()
            if (devices.isEmpty()) {
                item {
                    Text(
                        "This device (Active Session)",
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 4.dp),
                        fontSize = 13.sp,
                        color = TextSecondaryMuted
                    )
                }
            } else {
                items(devices) { device ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        ListItem(
                            headlineContent = { Text(device.name, fontWeight = FontWeight.Bold) },
                            supportingContent = { Text("${device.location} • Last active ${device.lastActive}") },
                            leadingContent = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) }
                        )
                    }
                }
            }

            // Logout Button
            item {
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = { viewModel.showLogoutModal.value = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.ExitToApp, contentDescription = null, tint = SurfaceWhite)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Log Out", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
                }
            }

            // Delete Account Button
            item {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { viewModel.showDeleteAccountModal.value = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(50.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerErrorRed),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete Account", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }

        // Edit Profile Modal
        if (showEditProfileModal) {
            AlertDialog(
                onDismissRequest = { viewModel.showEditProfileModal.value = false },
                title = { Text("Edit Profile") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = editDisplayName,
                            onValueChange = { viewModel.editDisplayName.value = it },
                            label = { Text("Display Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = editBio,
                            onValueChange = { viewModel.editBio.value = it },
                            label = { Text("Bio") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = { viewModel.saveProfile() }) {
                        Text("Save Changes")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.showEditProfileModal.value = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // PIN Setup Modal
        if (showPinSetupModal) {
            AlertDialog(
                onDismissRequest = { viewModel.showPinSetupModal.value = false },
                title = { Text("Set Chat Master PIN") },
                text = {
                    Column {
                        if (!user?.chatPin.isNullOrBlank()) {
                            OutlinedTextField(
                                value = oldPin,
                                onValueChange = { viewModel.oldPin.value = it },
                                label = { Text("Current 4-Digit PIN") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { if (it.length <= 4) viewModel.newPin.value = it },
                            label = { Text("New 4-Digit PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (pinSetupError != null) {
                            Text(pinSetupError!!, color = DangerErrorRed, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { viewModel.setupMasterPin() }) {
                        Text("Save PIN")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.showPinSetupModal.value = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Logout Confirmation Modal
        if (showLogoutModal) {
            AlertDialog(
                onDismissRequest = { viewModel.showLogoutModal.value = false },
                title = { Text("Log Out") },
                text = { Text("Are you sure you want to log out of CipherChat?") },
                confirmButton = {
                    Button(
                        onClick = { viewModel.logout(onLoggedOut) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Log Out", color = SurfaceWhite)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.showLogoutModal.value = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        val showDeleteAccountModal by viewModel.showDeleteAccountModal.collectAsState()
        val deleteAccountPassword by viewModel.deleteAccountPassword.collectAsState()
        val deleteAccountError by viewModel.deleteAccountError.collectAsState()

        if (showDeleteAccountModal) {
            AlertDialog(
                onDismissRequest = { viewModel.showDeleteAccountModal.value = false },
                title = { Text("Delete Account", color = DangerErrorRed) },
                text = {
                    Column {
                        Text("This action is permanent and cannot be undone. To verify your identity, please enter your password.")
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = deleteAccountPassword,
                            onValueChange = { viewModel.deleteAccountPassword.value = it },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (deleteAccountError != null) {
                            Text(deleteAccountError!!, color = DangerErrorRed, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.deleteAccount(onLoggedOut) },
                        colors = ButtonDefaults.buttonColors(containerColor = DangerErrorRed)
                    ) {
                        Text("Delete", color = SurfaceWhite)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.showDeleteAccountModal.value = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = TextSecondaryMuted,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp)
    )
}
