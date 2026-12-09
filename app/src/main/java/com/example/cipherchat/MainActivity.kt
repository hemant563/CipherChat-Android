package com.example.cipherchat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.cipherchat.data.firebase.FirebaseRepository
import com.example.cipherchat.data.local.TokenManager
import com.example.cipherchat.ui.navigation.CipherNavHost
import com.example.cipherchat.ui.theme.CipherChatTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val firebaseRepo = FirebaseRepository
    private var presenceJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val tokenManager = TokenManager.getInstance(this)
            val themeMode by tokenManager.themeMode.collectAsState()

            CipherChatTheme(themeMode = themeMode) {
                CipherNavHost()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        presenceJob?.cancel()
        presenceJob = CoroutineScope(Dispatchers.IO).launch {
            launch {
                val tokenManager = TokenManager.getInstance(applicationContext)
                firebaseRepo.listenCurrentUserProfile().collect { liveUser ->
                    if (liveUser != null) {
                        tokenManager.saveUser(liveUser)
                    }
                }
            }
            while (isActive) {
                firebaseRepo.updatePresence(true)
                delay(30_000L) // Ping active status every 30 seconds while in foreground
            }
        }
    }

    override fun onStop() {
        super.onStop()
        presenceJob?.cancel()
        CoroutineScope(Dispatchers.IO).launch {
            firebaseRepo.updatePresence(false)
        }
    }
}
