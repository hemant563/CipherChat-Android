package com.example.cipherchat.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cipherchat.data.firebase.FirebaseRepository
import com.example.cipherchat.data.model.CallRecord
import com.example.cipherchat.data.remote.RetrofitClient
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class CallFilter { ALL, MISSED }

class CallsViewModel(application: Application) : AndroidViewModel(application) {

    private val apiService = RetrofitClient.getApiService(application)
    private val firebaseRepo = FirebaseRepository

    val selectedFilter = MutableStateFlow(CallFilter.ALL)
    private val _rawHistory = MutableStateFlow<List<CallRecord>>(emptyList())

    val callHistory: StateFlow<List<CallRecord>> = combine(_rawHistory, selectedFilter) { list, filter ->
        when (filter) {
            CallFilter.ALL -> list
            CallFilter.MISSED -> list.filter { it.status == "missed" }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        loadCallHistory()
    }

    fun loadCallHistory() {
        viewModelScope.launch {
            _isLoading.value = true
            firebaseRepo.listenCallHistory().collect { list ->
                if (list.isNotEmpty()) {
                    _rawHistory.value = list
                } else {
                    try {
                        val resp = apiService.getCallHistory()
                        if (resp.isSuccessful && resp.body() != null) {
                            _rawHistory.value = resp.body()!!
                        }
                    } catch (e: Exception) {
                        // Ignore
                    }
                }
                _isLoading.value = false
            }
        }
    }
}
