package `in`.enterweb.slinger.core.security

import `in`.enterweb.slinger.core.security.errors.SlingerError

/**
 * Strict sealed UI state contract preventing nullable/uninitialized screens across all five hubs.
 */
sealed interface SlingerUiState<out T> {
    data object Idle : SlingerUiState<Nothing>
    data class Loading(val progress: Float? = null, val statusMessage: String? = null) : SlingerUiState<Nothing>
    data class Success<T>(val data: T) : SlingerUiState<T>
    data class Empty(val reason: String = "No items found.") : SlingerUiState<Nothing>
    data class Error(val error: SlingerError) : SlingerUiState<Nothing>
}
