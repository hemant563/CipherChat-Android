package com.example.cipherchat.ui.viewmodel

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cipherchat.data.firebase.FirebaseRepository
import com.example.cipherchat.data.local.TokenManager
import com.example.cipherchat.data.model.CreateOrderRequest
import com.example.cipherchat.data.model.CreateOrderResponse
import com.example.cipherchat.data.remote.RetrofitClient
import com.razorpay.Checkout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

class PremiumViewModel(application: Application) : AndroidViewModel(application) {

    private val apiService = RetrofitClient.getApiService(application)
    private val tokenManager = TokenManager.getInstance(application)
    private val firebaseRepo = FirebaseRepository

    val currentUser = tokenManager.currentUser

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _paymentSuccess = MutableStateFlow(false)
    val paymentSuccess: StateFlow<Boolean> = _paymentSuccess.asStateFlow()

    fun startCheckout(activity: Activity, plan: String) {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                // Try REST API order creation first
                val resp = apiService.createPaymentOrder(CreateOrderRequest(plan))
                if (resp.isSuccessful && resp.body() != null) {
                    val order = resp.body()!!
                    launchRazorpay(activity, order)
                } else {
                    // Fallback to Razorpay Test Checkout mode
                    val amount = if (plan == "monthly") 9900 else 99900
                    val testOrder = CreateOrderResponse(
                        orderId = "order_test_${System.currentTimeMillis()}",
                        amount = amount,
                        currency = "INR",
                        keyId = "rzp_test_1DP5mmOlF5G5ag"
                    )
                    launchRazorpay(activity, testOrder)
                }
            } catch (e: Exception) {
                // Fallback to Razorpay Test Checkout mode
                val amount = if (plan == "monthly") 9900 else 99900
                val testOrder = CreateOrderResponse(
                    orderId = "order_test_${System.currentTimeMillis()}",
                    amount = amount,
                    currency = "INR",
                    keyId = "rzp_test_1DP5mmOlF5G5ag"
                )
                launchRazorpay(activity, testOrder)
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun launchRazorpay(activity: Activity, order: CreateOrderResponse) {
        val checkout = Checkout()
        checkout.setKeyID(order.keyId.ifBlank { "rzp_test_1DP5mmOlF5G5ag" })

        try {
            val user = currentUser.value
            val options = JSONObject().apply {
                put("name", "CipherChat Premium")
                put("description", "Upgrade to CipherChat Pro")
                put("currency", order.currency)
                put("amount", order.amount)

                if (order.orderId.isNotBlank() && !order.orderId.startsWith("order_test_")) {
                    put("order_id", order.orderId)
                }

                val prefill = JSONObject().apply {
                    put("email", user?.email ?: "user@cipherchat.com")
                    put("contact", "9999999999")
                }
                put("prefill", prefill)

                val theme = JSONObject().apply {
                    put("color", "#00236F")
                }
                put("theme", theme)
            }

            checkout.open(activity, options)
        } catch (e: Exception) {
            _errorMessage.value = "Razorpay launch error: ${e.localizedMessage}"
        }
    }

    fun verifyPayment(razorpayOrderId: String, razorpayPaymentId: String, razorpaySignature: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val uid = firebaseRepo.currentUserId ?: tokenManager.getUserId() ?: ""
                val updates = mapOf(
                    "isPremium" to true,
                    "isVerified" to true,
                    "verifiedTier" to "yearly"
                )

                if (uid.isNotBlank()) {
                    firebaseRepo.firestore.collection("users").document(uid)
                        .update(updates)
                        .await()
                }

                val current = currentUser.value
                if (current != null) {
                    tokenManager.saveUser(current.copy(isPremium = true, isVerified = true, verifiedTier = "yearly"))
                }

                _paymentSuccess.value = true
            } catch (e: Exception) {
                _errorMessage.value = "Verification error: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
