package com.orin.app.ui.memory

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orin.app.data.db.entity.AliasEntity
import com.orin.app.data.repository.MemoryRepository
import com.orin.app.domain.model.Attribute
import com.orin.app.domain.model.Person
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PersonDetailUiState(
    val person: Person? = null,
    val isLoading: Boolean = true,
    val showRenameDialog: Boolean = false,
    val showAddAliasDialog: Boolean = false,
    val snackbarMessage: String? = null,
)

@HiltViewModel
class PersonDetailViewModel @Inject constructor(
    private val memoryRepository: MemoryRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    val personId: Long = checkNotNull(savedStateHandle["personId"])

    private val _uiState = MutableStateFlow(PersonDetailUiState())
    val uiState: StateFlow<PersonDetailUiState> = _uiState.asStateFlow()

    /** All facts for this person, live-updated. */
    val attributes: StateFlow<List<Attribute>> =
        memoryRepository.observeAttributesForPerson(personId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** All aliases for this person, live-updated. */
    val aliases: StateFlow<List<AliasEntity>> =
        memoryRepository.observeAliasesForPerson(personId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            val person = memoryRepository.getPersonById(personId)
            _uiState.value = _uiState.value.copy(person = person, isLoading = false)
        }
    }

    // ── Dialog control ────────────────────────────────────────────────────

    fun showRenameDialog() { _uiState.value = _uiState.value.copy(showRenameDialog = true) }
    fun hideRenameDialog() { _uiState.value = _uiState.value.copy(showRenameDialog = false) }

    fun showAddAliasDialog() { _uiState.value = _uiState.value.copy(showAddAliasDialog = true) }
    fun hideAddAliasDialog() { _uiState.value = _uiState.value.copy(showAddAliasDialog = false) }

    fun clearSnackbar() { _uiState.value = _uiState.value.copy(snackbarMessage = null) }

    // ── Actions ───────────────────────────────────────────────────────────

    fun rename(newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            memoryRepository.updateDisplayName(personId, newName.trim())
            // Refresh person
            val updated = memoryRepository.getPersonById(personId)
            _uiState.value = _uiState.value.copy(
                person = updated,
                showRenameDialog = false,
                snackbarMessage = "Name updated to \"${newName.trim()}\"",
            )
        }
    }

    fun addAlias(alias: String) {
        if (alias.isBlank()) return
        viewModelScope.launch {
            try {
                memoryRepository.addAlias(personId, alias.trim())
                _uiState.value = _uiState.value.copy(
                    showAddAliasDialog = false,
                    snackbarMessage = "Alias \"${alias.trim()}\" added",
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    showAddAliasDialog = false,
                    snackbarMessage = "Alias already exists or is taken by another person.",
                )
            }
        }
    }

    fun removeAlias(aliasId: Long) {
        viewModelScope.launch {
            memoryRepository.removeAlias(aliasId)
            _uiState.value = _uiState.value.copy(snackbarMessage = "Alias removed")
        }
    }

    fun deleteAttribute(attributeId: Long) {
        viewModelScope.launch {
            memoryRepository.deleteAttribute(attributeId)
        }
    }

    fun blockPerson(onComplete: () -> Unit) {
        viewModelScope.launch {
            memoryRepository.blockPerson(personId)
            onComplete()
        }
    }
}
