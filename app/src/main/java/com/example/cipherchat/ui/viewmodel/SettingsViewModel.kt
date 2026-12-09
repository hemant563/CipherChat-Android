package com.example.cipherchat.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cipherchat.data.firebase.FirebaseRepository
import com.example.cipherchat.data.local.TokenManager
import com.example.cipherchat.data.model.User
import com.example.cipherchat.data.model.UserSettings
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenManager = TokenManager.getInstance(application)
    private val firebaseRepo = FirebaseRepository

    val currentUser: StateFlow<User?> = tokenManager.currentUser
    val themeMode: StateFlow<String> = tokenManager.themeMode

    // Edit Profile Modal State
    val showEditProfileModal = MutableStateFlow(false)
    val editDisplayName = MutableStateFlow("")
    val editBio = MutableStateFlow("")

    // Chat Pin Dialog State
    val showPinSetupModal = MutableStateFlow(false)
    val newPin = MutableStateFlow("")
    val oldPin = MutableStateFlow("")
    val pinSetupError = MutableStateFlow<String?>(null)

    // Logout Dialog State
    val showLogoutModal = MutableStateFlow(false)

    // Delete Account Dialog State
    val showDeleteAccountModal = MutableStateFlow(false)
    val deleteAccountPassword = MutableStateFlow("")
    val deleteAccountError = MutableStateFlow<String?>(null)

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()

    init {
        loadUserProfile()
    }

    fun loadUserProfile() {
        viewModelScope.launch {
            try {
                val profile = firebaseRepo.getCurrentUserProfile()
                if (profile != null) {
                    tokenManager.saveUser(profile)
                }
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun setThemeMode(mode: String) {
        tokenManager.setThemeMode(mode)
    }

    fun updateAvatar(uri: Uri) {
        val context = getApplication<Application>()
        val uid = firebaseRepo.currentUserId ?: return
        viewModelScope.launch {
            _isUploading.value = true
            try {
                val avatarUrl = firebaseRepo.uploadProfileImage(context, uri, uid)
                if (avatarUrl.isNotBlank()) {
                    val data = hashMapOf<String, Any>("avatar" to avatarUrl)
                    firebaseRepo.firestore.collection("users").document(uid)
                        .set(data, SetOptions.merge())
                        .await()

                    val current = currentUser.value
                    if (current != null) {
                        val updatedUser = current.copy(avatar = avatarUrl)
                        tokenManager.saveUser(updatedUser)
                        firebaseRepo.cachedUserProfile = updatedUser
                    }
                }
            } catch (e: Exception) {
                // Ignore
            } finally {
                _isUploading.value = false
            }
        }
    }

    fun saveProfile() {
        val uid = firebaseRepo.currentUserId ?: return
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val newName = editDisplayName.value.trim()
                val newBio = editBio.value.trim()

                val data = hashMapOf<String, Any>(
                    "displayName" to newName,
                    "bio" to newBio
                )

                firebaseRepo.firestore.collection("users").document(uid)
                    .set(data, SetOptions.merge())
                    .await()

                val current = currentUser.value
                if (current != null) {
                    tokenManager.saveUser(current.copy(displayName = newName, bio = newBio))
                }
                showEditProfileModal.value = false
            } catch (e: Exception) {
                // Ignore
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun toggleHideActiveStatus(hide: Boolean) {
        val current = currentUser.value ?: return
        val newSettings = current.settings.copy(
            privacy = current.settings.privacy.copy(hideActiveStatus = hide)
        )
        tokenManager.saveUser(current.copy(settings = newSettings))
        updateUserSettings(newSettings)
        viewModelScope.launch {
            firebaseRepo.updatePresence(!hide)
        }
    }

    fun toggleReadReceipts(enabled: Boolean) {
        val current = currentUser.value ?: return
        val newSettings = current.settings.copy(
            privacy = current.settings.privacy.copy(readReceipts = enabled)
        )
        tokenManager.saveUser(current.copy(settings = newSettings))
        updateUserSettings(newSettings)
    }

    fun updateNotificationSettings(vibrate: Boolean? = null, inAppAlerts: Boolean? = null) {
        val current = currentUser.value ?: return
        val oldNotif = current.settings.notifications
        val newSettings = current.settings.copy(
            notifications = oldNotif.copy(
                vibrate = vibrate ?: oldNotif.vibrate,
                inAppAlerts = inAppAlerts ?: oldNotif.inAppAlerts
            )
        )
        tokenManager.saveUser(current.copy(settings = newSettings))
        updateUserSettings(newSettings)
    }

    fun setupMasterPin() {
        if (newPin.value.length < 4) {
            pinSetupError.value = "PIN must be 4 digits"
            return
        }

        val uid = firebaseRepo.currentUserId ?: return
        viewModelScope.launch {
            pinSetupError.value = null
            try {
                firebaseRepo.firestore.collection("users").document(uid)
                    .update("chatPin", newPin.value)
                    .await()

                val current = currentUser.value
                if (current != null) {
                    tokenManager.saveUser(current.copy(chatPin = newPin.value))
                }
                showPinSetupModal.value = false
                newPin.value = ""
                oldPin.value = ""
            } catch (e: Exception) {
                pinSetupError.value = "Error: ${e.localizedMessage}"
            }
        }
    }

    private fun updateUserSettings(newSettings: UserSettings) {
        val uid = firebaseRepo.currentUserId ?: return
        viewModelScope.launch {
            try {
                firebaseRepo.firestore.collection("users").document(uid)
                    .update("settings", newSettings)
                    .await()
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            try {
                firebaseRepo.updatePresence(false)
                firebaseRepo.logout()
            } catch (e: Exception) {
                // Ignore
            } finally {
                tokenManager.clear()
                showLogoutModal.value = false
                onLoggedOut()
            }
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        val pwd = deleteAccountPassword.value.trim()
        if (pwd.isBlank()) {
            deleteAccountError.value = "Password is required"
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            deleteAccountError.value = null
            try {
                val result = firebaseRepo.deleteAccount(pwd)
                result.onSuccess {
                    tokenManager.clear()
                    showDeleteAccountModal.value = false
                    deleteAccountPassword.value = ""
                    onDeleted()
                }.onFailure { err ->
                    deleteAccountError.value = err.localizedMessage ?: "Failed to delete account"
                }
            } catch (e: Exception) {
                deleteAccountError.value = e.localizedMessage
            } finally {
                _isLoading.value = false
            }
        }
    }
}
