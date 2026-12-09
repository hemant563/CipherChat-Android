package com.example.cipherchat.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.cipherchat.ui.theme.*
import com.example.cipherchat.ui.viewmodel.*
import kotlin.random.Random

@Composable
fun rememberAndroidDrawablePainter(@DrawableRes resId: Int): Painter? {
    val context = LocalContext.current
    return remember(resId, context) {
        try {
            val drawable = ContextCompat.getDrawable(context, resId) ?: return@remember null
            val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 108
            val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 108
            val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            BitmapPainter(bitmap.asImageBitmap())
        } catch (e: Exception) {
            null
        }
    }
}

@Composable
fun ParticleBackground(modifier: Modifier = Modifier) {
    val particles = remember {
        List(25) {
            Offset(Random.nextFloat(), Random.nextFloat())
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    val secondaryColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f)

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height

        for (i in particles.indices) {
            val p1 = Offset(particles[i].x * width, particles[i].y * height)
            drawCircle(
                color = primaryColor,
                radius = 6f,
                center = p1
            )
            for (j in i + 1 until particles.size) {
                val p2 = Offset(particles[j].x * width, particles[j].y * height)
                val distance = (p1 - p2).getDistance()
                if (distance < width * 0.35f) {
                    val alpha = (1f - distance / (width * 0.35f)) * 0.15f
                    drawLine(
                        color = secondaryColor.copy(alpha = alpha),
                        start = p1,
                        end = p2,
                        strokeWidth = 2f
                    )
                }
            }
        }
    }
}

@Composable
fun AuthScreen(
    viewModel: AuthViewModel,
    onAuthSuccess: () -> Unit
) {
    val authSuccess by viewModel.authSuccess.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val authMode by viewModel.authMode.collectAsState()

    val username by viewModel.username.collectAsState()
    val password by viewModel.password.collectAsState()
    val email by viewModel.email.collectAsState()
    val displayName by viewModel.displayName.collectAsState()
    val usernameAvailable by viewModel.usernameAvailable.collectAsState()
    val isCheckingUsername by viewModel.isCheckingUsername.collectAsState()

    val showForgotPasswordDialog by viewModel.showForgotPasswordDialog.collectAsState()
    val forgotUsername by viewModel.forgotUsername.collectAsState()
    val forgotError by viewModel.forgotError.collectAsState()
    val forgotSuccess by viewModel.forgotSuccess.collectAsState()

    var passwordVisible by remember { mutableStateOf(false) }

    LaunchedEffect(authSuccess) {
        if (authSuccess) {
            onAuthSuccess()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ParticleBackground(modifier = Modifier.fillMaxSize())

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Hero Header - Real App APK Logo
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                val appLogoPainter = rememberAndroidDrawablePainter(com.example.cipherchat.R.mipmap.ic_launcher_round)
                if (appLogoPainter != null) {
                    Image(
                        painter = appLogoPainter,
                        contentDescription = "CipherChat Logo",
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Image(
                        painter = painterResource(id = com.example.cipherchat.R.drawable.ic_launcher_foreground),
                        contentDescription = "CipherChat Logo",
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "CipherChat",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = "🔒 Zero-Knowledge Encrypted Messaging",
                fontSize = 14.sp,
                color = TextSecondaryMuted
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FeatureChip("End-to-End Encrypted")
                FeatureChip("Absolute Privacy")
                FeatureChip("Instant Delivery")
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Auth Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Sign In / Register Segmented Control
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            .padding(4.dp)
                    ) {
                        TabButton(
                            title = "Sign In",
                            selected = authMode == AuthMode.SIGN_IN,
                            modifier = Modifier.weight(1f)
                        ) {
                            viewModel.authMode.value = AuthMode.SIGN_IN
                        }
                        TabButton(
                            title = "Register",
                            selected = authMode == AuthMode.REGISTER,
                            modifier = Modifier.weight(1f)
                        ) {
                            viewModel.authMode.value = AuthMode.REGISTER
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    if (errorMessage != null) {
                        val isWarning = errorMessage!!.startsWith("✅") || errorMessage!!.startsWith("⚠️") || errorMessage!!.contains("verify your email")
                        val messageColor = if (isWarning) Color(0xFFF39C12) else DangerErrorRed
                        val iconVector = if (isWarning) Icons.Default.Info else Icons.Default.ErrorOutline

                        Surface(
                            color = messageColor.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = iconVector,
                                    contentDescription = null,
                                    tint = messageColor
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = errorMessage!!,
                                    color = messageColor,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    // Username Field with availability check
                    OutlinedTextField(
                        value = username,
                        onValueChange = { viewModel.onUsernameChange(it) },
                        label = { Text("Username") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        trailingIcon = {
                            if (authMode == AuthMode.REGISTER) {
                                if (isCheckingUsername) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else if (usernameAvailable == true) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Available", tint = OnlineGreen)
                                } else if (usernameAvailable == false) {
                                    Icon(Icons.Default.Cancel, contentDescription = "Unavailable", tint = DangerErrorRed)
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    if (authMode == AuthMode.REGISTER) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = email,
                            onValueChange = { viewModel.email.value = it },
                            label = { Text("Email Address") },
                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { viewModel.displayName.value = it },
                            label = { Text("Display Name") },
                            leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = password,
                        onValueChange = { viewModel.password.value = it },
                        label = { Text("Password (6+ chars)") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle password"
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            if (authMode == AuthMode.SIGN_IN) viewModel.login() else viewModel.register()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        enabled = !isLoading
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                        } else {
                            Text(
                                if (authMode == AuthMode.SIGN_IN) "Sign In" else "Create Account",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (authMode == AuthMode.SIGN_IN) {
                        TextButton(onClick = { viewModel.openForgotPasswordDialog() }) {
                            Text("Forgot Password?", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Forgot Password Component Dialog
        if (showForgotPasswordDialog) {
            AlertDialog(
                onDismissRequest = { viewModel.showForgotPasswordDialog.value = false },
                title = { Text("🔑 Forgot Password") },
                text = {
                    Column {
                        Text(
                            "Enter your @username below. We will find your registered email and send a password reset link to it.",
                            fontSize = 13.sp,
                            color = TextSecondaryMuted
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        OutlinedTextField(
                            value = forgotUsername,
                            onValueChange = { viewModel.forgotUsername.value = it },
                            label = { Text("Username") },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )

                        if (forgotError != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(forgotError!!, color = DangerErrorRed, fontSize = 12.sp)
                        }

                        if (forgotSuccess != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(forgotSuccess!!, color = OnlineGreen, fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.performForgotPasswordReset() },
                        enabled = !isLoading
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Send Reset Link")
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.showForgotPasswordDialog.value = false }) {
                        Text("Close")
                    }
                }
            )
        }
    }
}

@Composable
fun TabButton(
    title: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        shape = RoundedCornerShape(8.dp)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else TextSecondaryMuted
            )
        }
    }
}

@Composable
fun FeatureChip(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
