package com.example.ui.webview

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface WebErrorState {
    data object Offline : WebErrorState
    data object SslError : WebErrorState
    data class LoadFailure(val description: String?) : WebErrorState
}

data class WebAppUiState(
    val currentUrl: String = WebAppConfig.HOME_URL,
    val pageTitle: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = true,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isOnline: Boolean = true,
    val errorState: WebErrorState? = null,
    val showSplash: Boolean = true,
    val hasCompletedInitialLoad: Boolean = false,
)

class WebAppViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(WebAppUiState())
    val uiState: StateFlow<WebAppUiState> = _uiState.asStateFlow()

    fun onPageStarted(url: String?, canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { state ->
            state.copy(
                currentUrl = url ?: state.currentUrl,
                isLoading = true,
                errorState = null,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
            )
        }
    }

    fun onProgressChanged(progress: Int) {
        _uiState.update { state ->
            val finishedInitial = state.hasCompletedInitialLoad || (progress >= 75 && state.errorState == null)
            state.copy(
                progress = progress.coerceIn(0, 100),
                isLoading = progress < 100 && state.errorState == null,
                hasCompletedInitialLoad = finishedInitial,
                showSplash = if (finishedInitial) false else state.showSplash,
            )
        }
    }

    fun onPageFinished(url: String?, canGoBack: Boolean, canGoForward: Boolean) {
        _uiState.update { state ->
            val succeeded = state.errorState == null
            state.copy(
                currentUrl = if (succeeded && !url.isNullOrBlank()) url else state.currentUrl,
                progress = if (succeeded) 100 else 0,
                isLoading = false,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                hasCompletedInitialLoad = state.hasCompletedInitialLoad || succeeded,
                showSplash = false,
            )
        }
    }

    fun onTitleChanged(title: String?) {
        if (!title.isNullOrBlank()) {
            _uiState.update { it.copy(pageTitle = title) }
        }
    }

    fun onMainFrameError(description: String?) {
        _uiState.update { state ->
            val error = if (!state.isOnline) {
                WebErrorState.Offline
            } else {
                WebErrorState.LoadFailure(description)
            }
            state.copy(
                isLoading = false,
                progress = 0,
                errorState = error,
                showSplash = false,
            )
        }
    }

    fun onSslError() {
        _uiState.update { state ->
            state.copy(
                isLoading = false,
                progress = 0,
                errorState = WebErrorState.SslError,
                showSplash = false,
            )
        }
    }

    fun onConnectivityChanged(isOnline: Boolean) {
        _uiState.update { state ->
            state.copy(
                isOnline = isOnline,
                errorState = if (!isOnline && !state.hasCompletedInitialLoad) {
                    WebErrorState.Offline
                } else {
                    state.errorState
                },
            )
        }
    }

    fun clearErrorForRetry() {
        _uiState.update { state ->
            state.copy(
                errorState = null,
                isLoading = true,
                progress = 15,
            )
        }
    }

    fun dismissSplash() {
        _uiState.update { it.copy(showSplash = false) }
    }
}
