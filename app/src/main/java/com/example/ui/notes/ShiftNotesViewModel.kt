package com.example.ui.notes

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.ShiftNote
import com.example.data.firebase.ShiftNotesRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ShiftNotesUiState {
    data object Loading : ShiftNotesUiState
    data class Success(val notes: List<ShiftNote>) : ShiftNotesUiState
    data class Error(val message: String) : ShiftNotesUiState
}

class ShiftNotesViewModel(
    private val repository: ShiftNotesRepository,
    private val currentUserId: String,
) : ViewModel() {

    val notesState: StateFlow<ShiftNotesUiState> = repository.observeShiftNotes(currentUserId)
        .map<List<ShiftNote>, ShiftNotesUiState> { ShiftNotesUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing shift notes", rootError)
            emit(ShiftNotesUiState.Error(rootError.message ?: "Failed to load shift notes"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ShiftNotesUiState.Loading,
        )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    fun syncProfile(displayName: String, lastVisitedUrl: String? = null) {
        viewModelScope.launch {
            repository.syncUserProfile(displayName, lastVisitedUrl)
        }
    }

    fun addNote(
        title: String,
        note: String?,
        pageUrl: String?,
        onSuccess: () -> Unit,
        onError: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addShiftNote(title, note, pageUrl)
            _isSaving.value = false
            result.fold(
                onSuccess = { onSuccess() },
                onFailure = { onError(it.localizedMessage) },
            )
        }
    }

    fun toggleResolved(
        noteId: String,
        resolved: Boolean,
        onError: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            repository.toggleNoteResolved(noteId, resolved).onFailure {
                onError(it.localizedMessage)
            }
        }
    }

    fun deleteNote(
        noteId: String,
        onSuccess: () -> Unit,
        onError: (String?) -> Unit,
    ) {
        viewModelScope.launch {
            repository.deleteShiftNote(noteId).fold(
                onSuccess = { onSuccess() },
                onFailure = { onError(it.localizedMessage) },
            )
        }
    }

    private companion object {
        const val TAG = "ShiftNotesVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
