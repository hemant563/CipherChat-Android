package com.example.cipherchat.ui.screens

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cipherchat.ui.theme.*
import com.example.cipherchat.ui.viewmodel.PremiumViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PremiumScreen(
    viewModel: PremiumViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val currentUser by viewModel.currentUser.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val paymentSuccess by viewModel.paymentSuccess.collectAsState()

    var selectedPlan by remember { mutableStateOf("yearly") } // "monthly" or "yearly"

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.primary)
                    }
                },
                title = { Text("CipherChat Premium", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(CircleShape)
                    .background(VerifiedGoldAdmin.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Star, contentDescription = null, tint = VerifiedGoldAdmin, modifier = Modifier.size(44.dp))
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text("Upgrade to CipherChat Pro", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(
                "Unlock AI smart replies, verified badges, and unlimited media storage.",
                fontSize = 13.sp,
                color = TextSecondaryMuted,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            if (currentUser?.isPremium == true || paymentSuccess) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = PrimaryNavy)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = VerifiedGoldAdmin, modifier = Modifier.size(56.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("You are Pro Member!", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
                        Text("All premium features are active on your account.", fontSize = 13.sp, color = SecondaryFixed, textAlign = TextAlign.Center)
                    }
                }
            } else {
                // Tier Plan Selector Card
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PlanCard(
                        title = "Monthly",
                        price = "₹99",
                        period = "/ month",
                        isSelected = selectedPlan == "monthly",
                        modifier = Modifier.weight(1f),
                        onClick = { selectedPlan = "monthly" }
                    )

                    PlanCard(
                        title = "Yearly (Best Value)",
                        price = "₹999",
                        period = "/ year",
                        badge = "Save 16%",
                        isSelected = selectedPlan == "yearly",
                        modifier = Modifier.weight(1f),
                        onClick = { selectedPlan = "yearly" }
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Feature Checklist Table
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("WHAT'S INCLUDED", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondaryMuted)
                        Spacer(modifier = Modifier.height(12.dp))

                        FeatureRow("End-to-End Encrypted Messaging", isIncluded = true)
                        FeatureRow("AI Smart Reply Suggestions", isIncluded = true)
                        FeatureRow("Verified Checkmark Badge (Blue/Gold)", isIncluded = true)
                        FeatureRow("Unlimited Message Retention", isIncluded = true)
                        FeatureRow("HD Media & Large File Uploads", isIncluded = true)
                    }
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(errorMessage!!, color = DangerErrorRed, fontSize = 13.sp, textAlign = TextAlign.Center)
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        val activity = context as? Activity
                        if (activity != null) {
                            viewModel.startCheckout(activity, selectedPlan)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryNavy),
                    enabled = !isLoading
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = SurfaceWhite, modifier = Modifier.size(24.dp))
                    } else {
                        Text(
                            text = if (selectedPlan == "monthly") "Upgrade for ₹99/mo" else "Upgrade for ₹999/yr",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlanCard(
    title: String,
    price: String,
    period: String,
    badge: String? = null,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.border(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) PrimaryNavy else BorderSubtle,
            shape = RoundedCornerShape(16.dp)
        ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) PrimaryFixed.copy(alpha = 0.5f) else SurfaceWhite
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (badge != null) {
                Surface(color = VerifiedGoldAdmin, shape = RoundedCornerShape(8.dp)) {
                    Text(badge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
            Spacer(modifier = Modifier.height(4.dp))
            Text(price, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            Text(period, fontSize = 12.sp, color = TextSecondaryMuted)
        }
    }
}

@Composable
fun FeatureRow(title: String, isIncluded: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isIncluded) Icons.Default.CheckCircle else Icons.Default.Cancel,
            contentDescription = null,
            tint = if (isIncluded) OnlineGreen else TextSecondaryMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(title, fontSize = 14.sp, color = TextPrimaryDark)
    }
}
