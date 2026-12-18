package com.example.callrecorder.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.callrecorder.data.Recording
import com.example.callrecorder.storage.RecordingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RecordingsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = RecordingRepository(application)

    private val allRecordings = MutableStateFlow<List<Recording>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val visibleRecordings: StateFlow<List<Recording>> =
        combine(allRecordings, _searchQuery) { all, query ->
            if (query.isBlank()) all
            else all.filter { it.phoneNumber.contains(query, ignoreCase = true) }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val recordings = withContext(Dispatchers.IO) { repository.loadAll() }
            allRecordings.update { recordings }
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.update { query }
    }

    fun delete(recording: Recording) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.delete(recording) }
            refresh()
        }
    }
}
