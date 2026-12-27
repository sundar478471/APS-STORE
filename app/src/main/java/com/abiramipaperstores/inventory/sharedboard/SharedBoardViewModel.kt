package com.abiramipaperstores.inventory.sharedboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SharedBoardUiState(
    val items: List<SharedItem> = emptyList(),
    val isLoading: Boolean = true,
    val currentUserProfile: UserProfile = UserProfile(),
    val isConnected: Boolean = true,
    val lastSnapshotTimestamp: String = "Waiting...",
    val lastOperation: String = "System Initialized",
    val lastError: String? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SharedBoardViewModel(
    private val boardRepo: SharedBoardRepository = SharedBoardRepository(),
    private val authRepo: SharedAuthRepository = SharedAuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(SharedBoardUiState())
    val uiState: StateFlow<SharedBoardUiState> = _uiState.asStateFlow()

    private val timeFormatter = SimpleDateFormat("hh:mm:ss.SSS a", Locale.getDefault())

    init {
        initializeAndObserve()
    }

    private fun initializeAndObserve() {
        viewModelScope.launch {
            try {
                val firebaseUser = authRepo.getAuthenticatedUser()
                _uiState.update {
                    it.copy(
                        lastOperation = "Auth Success (UID: ${firebaseUser.uid.take(6)}...)",
                        isConnected = true
                    )
                }

                // Observe User Profile in Real-Time
                launch {
                    authRepo.observeUserProfile(firebaseUser.uid)
                        .catch { e ->
                            val timeStr = timeFormatter.format(Date())
                            _uiState.update {
                                it.copy(
                                    lastError = "Profile Error: ${e.localizedMessage}",
                                    errorMessage = e.localizedMessage
                                )
                            }
                        }
                        .collect { profile ->
                            _uiState.update { it.copy(currentUserProfile = profile) }
                        }
                }

                // Observe Shared Items in Real-Time
                launch {
                    boardRepo.observeItems()
                        .catch { e ->
                            val timeStr = timeFormatter.format(Date())
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    isConnected = false,
                                    lastError = "Snapshot Error: ${e.localizedMessage}",
                                    errorMessage = e.localizedMessage
                                )
                            }
                        }
                        .collect { items ->
                            val timeStr = timeFormatter.format(Date())
                            _uiState.update {
                                it.copy(
                                    items = items,
                                    isLoading = false,
                                    isConnected = true,
                                    lastSnapshotTimestamp = timeStr,
                                    lastOperation = "Snapshot Sync (${items.size} documents)"
                                )
                            }
                        }
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isConnected = false,
                        lastError = "Init Exception: ${ex.localizedMessage}",
                        errorMessage = ex.localizedMessage
                    )
                }
            }
        }
    }

    fun createItem(title: String, desc: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            val result = boardRepo.createItem(title, desc)
            val timeStr = timeFormatter.format(Date())
            result.onSuccess { docId ->
                _uiState.update {
                    it.copy(
                        lastOperation = "Created Doc $docId",
                        successMessage = "Item published to Firestore live!"
                    )
                }
            }.onFailure { ex ->
                _uiState.update {
                    it.copy(
                        lastError = "Create Failed: ${ex.localizedMessage}",
                        errorMessage = ex.localizedMessage ?: "Failed to create item."
                    )
                }
            }
        }
    }

    fun updateItem(id: String, newTitle: String, newDesc: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            val result = boardRepo.updateItem(id, newTitle, newDesc)
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        lastOperation = "Updated Doc $id",
                        successMessage = "Item updated live in Firestore!"
                    )
                }
            }.onFailure { ex ->
                _uiState.update {
                    it.copy(
                        lastError = "Update Failed: ${ex.localizedMessage}",
                        errorMessage = ex.localizedMessage ?: "Failed to update item."
                    )
                }
            }
        }
    }

    fun deleteItem(id: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            val result = boardRepo.deleteItem(id)
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        lastOperation = "Deleted Doc $id",
                        successMessage = "Item deleted from Firestore!"
                    )
                }
            }.onFailure { ex ->
                _uiState.update {
                    it.copy(
                        lastError = "Delete Failed: ${ex.localizedMessage}",
                        errorMessage = ex.localizedMessage ?: "Failed to delete item."
                    )
                }
            }
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, successMessage = null) }
    }
}
