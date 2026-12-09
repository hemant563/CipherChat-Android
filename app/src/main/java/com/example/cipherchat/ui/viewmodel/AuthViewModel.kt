package com.example.cipherchat.ui.viewmodel

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cipherchat.data.firebase.FirebaseRepository
import com.example.cipherchat.data.local.TokenManager
import com.example.cipherchat.utils.NotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class AuthMode { SIGN_IN, REGISTER }

class AuthViewModel(application: Application) : AndroidViewModel(application) {

    private val firebaseRepo = FirebaseRepository
    private val tokenManager = TokenManager.getInstance(application)

    // UI state
    val authMode = MutableStateFlow(AuthMode.SIGN_IN)

    // Username / Password Form
    val username = MutableStateFlow("")
    val password = MutableStateFlow("")
    val email = MutableStateFlow("")
    val displayName = MutableStateFlow("")

    val usernameAvailable = MutableStateFlow<Boolean?>(null)
    val isCheckingUsername = MutableStateFlow(false)
    private var checkUsernameJob: Job? = null

    // Forgot Password Dialog State
    val showForgotPasswordDialog = MutableStateFlow(false)
    val forgotUsername = MutableStateFlow("")
    val forgotError = MutableStateFlow<String?>(null)
    val forgotSuccess = MutableStateFlow<String?>(null)

    // Network / Error States
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _authSuccess = MutableStateFlow(false)
    val authSuccess: StateFlow<Boolean> = _authSuccess.asStateFlow()

    init {
        checkInitialAuthState()
    }

    fun checkInitialAuthState() {
        val currentFirebaseUser = firebaseRepo.auth.currentUser
        val hasLocalUser = tokenManager.getUserId() != null || tokenManager.getAccessToken() != null
        if (currentFirebaseUser != null && hasLocalUser) {
            viewModelScope.launch {
                val profile = firebaseRepo.getCurrentUserProfile()
                if (profile != null) {
                    tokenManager.saveUser(profile)
                    _authSuccess.value = true
                } else {
                    _authSuccess.value = false
                }
            }
        } else {
            _authSuccess.value = false
        }
    }

    fun resetAuthState() {
        _authSuccess.value = false
        _errorMessage.value = null
        _isLoading.value = false
        showForgotPasswordDialog.value = false
        username.value = ""
        password.value = ""
        email.value = ""
        displayName.value = ""
        forgotUsername.value = ""
        forgotError.value = null
        forgotSuccess.value = null
        authMode.value = AuthMode.SIGN_IN
    }

    fun onUsernameChange(newVal: String) {
        username.value = newVal
        usernameAvailable.value = null

        checkUsernameJob?.cancel()
        if (newVal.length >= 3 && authMode.value == AuthMode.REGISTER) {
            isCheckingUsername.value = true
            checkUsernameJob = viewModelScope.launch {
                delay(400)
                try {
                    val allUsers = firebaseRepo.firestore.collection("users").get().await()
                    val exists = allUsers.documents.any { doc ->
                        val u = doc.getString("username") ?: ""
                        u.equals(newVal.trim(), ignoreCase = true)
                    }
                    usernameAvailable.value = !exists
                } catch (e: Exception) {
                    usernameAvailable.value = true
                } finally {
                    isCheckingUsername.value = false
                }
            }
        }
    }

    fun login() {
        val identifier = username.value.trim()
        val pass = password.value
        if (identifier.isBlank() || pass.isBlank()) {
            _errorMessage.value = "Please enter both Email/Username and Password"
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            val result = firebaseRepo.loginUser(identifier, pass)
            result.onSuccess { user ->
                tokenManager.saveAuthData(
                    accessToken = firebaseRepo.auth.currentUser?.uid ?: user.id,
                    refreshToken = "firebase_token",
                    user = user
                )
                _authSuccess.value = true
            }.onFailure { err ->
                _errorMessage.value = err.localizedMessage ?: "Invalid login credentials. Check email/password."
            }
            _isLoading.value = false
        }
    }

    fun register() {
        val un = username.value.trim()
        val em = email.value.trim().lowercase()
        val pass = password.value
        val dn = displayName.value.ifBlank { un }

        if (un.isBlank() || em.isBlank() || pass.isBlank()) {
            _errorMessage.value = "Please fill in all required fields (Username, Email, Password)"
            return
        }

        if (pass.length < 6) {
            _errorMessage.value = "Password must be at least 6 characters long"
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val allUsersSnap = firebaseRepo.firestore.collection("users").get().await()

                val usernameExists = allUsersSnap.documents.any { doc ->
                    val uName = doc.getString("username") ?: ""
                    uName.equals(un, ignoreCase = true)
                }

                if (usernameExists) {
                    _errorMessage.value = "Username @$un is already taken. Please choose another username."
                    _isLoading.value = false
                    return@launch
                }

                val regResult = firebaseRepo.registerUser(
                    email = em,
                    pass = pass,
                    username = un,
                    displayName = dn
                )
                regResult.onSuccess {
                    // Send official Firebase Email Verification Link after successful signup
                    try {
                        firebaseRepo.auth.currentUser?.sendEmailVerification()
                        firebaseRepo.auth.signOut() // Force them to log in later
                        
                        _errorMessage.value = null // Clear any errors
                        // We do NOT set _authSuccess = true because they are not verified yet
                        // Show success message in the error text component to alert the user
                        _errorMessage.value = "✅ Account created successfully! A verification link has been sent to $em. Please verify your email before logging in."
                        authMode.value = AuthMode.SIGN_IN
                        password.value = "" // clear password
                    } catch (e: Exception) {
                        _errorMessage.value = "Account created, but there was an issue reporting verification status: ${e.localizedMessage}"
                    }
                }.onFailure { err ->
                    _errorMessage.value = err.localizedMessage ?: "Registration failed."
                }
            } catch (e: Exception) {
                _errorMessage.value = "Registration error: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun openForgotPasswordDialog() {
        forgotUsername.value = username.value.trim()
        forgotError.value = null
        forgotSuccess.value = null
        showForgotPasswordDialog.value = true
    }

    fun performForgotPasswordReset() {
        val un = forgotUsername.value.trim()
        if (un.isBlank()) {
            forgotError.value = "Please enter your username"
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            forgotError.value = null
            forgotSuccess.value = null

            try {
                val allUsers = firebaseRepo.firestore.collection("users").get().await()
                val doc = allUsers.documents.firstOrNull { d ->
                    val u = d.getString("username") ?: ""
                    u.equals(un, ignoreCase = true)
                }

                if (doc != null) {
                    val registeredEmail = doc.getString("email") ?: doc.getString("authEmail")
                    if (!registeredEmail.isNullOrBlank()) {
                        val result = firebaseRepo.resetPassword(registeredEmail)
                        result.onSuccess {
                            val maskedEmail = maskEmail(registeredEmail)
                            forgotSuccess.value = "Password reset link sent to registered email: $maskedEmail"
                        }.onFailure { err ->
                            forgotError.value = err.localizedMessage ?: "Failed to send reset link"
                        }
                    } else {
                        forgotError.value = "No registered email linked to @$un"
                    }
                } else {
                    forgotError.value = "No account found with username @$un"
                }
            } catch (e: Exception) {
                forgotError.value = "Error: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun maskEmail(email: String): String {
        val parts = email.split("@")
        if (parts.size != 2) return email
        val name = parts[0]
        val domain = parts[1]
        val maskedName = if (name.length <= 2) name else name.first() + "***" + name.last()
        return "$maskedName@$domain"
    }

    fun setErrorMessage(msg: String) {
        _errorMessage.value = msg
    }

    fun clearError() {
        _errorMessage.value = null
    }
}
