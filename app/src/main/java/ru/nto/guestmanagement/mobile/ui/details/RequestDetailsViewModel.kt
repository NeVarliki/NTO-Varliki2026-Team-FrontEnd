package ru.nto.guestmanagement.mobile.ui.details

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.R
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestDetails
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate

internal enum class CancellationError(@get:StringRes val message: Int) {
    ALREADY_REVIEWED(R.string.details_cancel_conflict),
    NETWORK(R.string.details_cancel_network),
    OTHER(R.string.details_cancel_other),
}

internal data class RequestDetailsUiState(
    val details: RequestDetails? = null,
    val isRefreshing: Boolean = false,
    val loadFailed: Boolean = false,
    val isCancelling: Boolean = false,
    val confirmationOpen: Boolean = false,
    val cancelError: CancellationError? = null,
) {
    val canCancel: Boolean
        get() = details?.status == RequestStatus.PENDING &&
            cancelError != CancellationError.ALREADY_REVIEWED
}

internal class RequestDetailsViewModel(
    private val container: AppContainer,
    private val requestId: Long,
) : ViewModel() {
    var state by mutableStateOf(RequestDetailsUiState())
        private set

    private val api = RequestsApi(container.httpClient)
    private val refreshGate = RefreshGate()

    fun openConfirmation() {
        if (state.canCancel && !state.isCancelling && !state.isRefreshing) {
            state = state.copy(confirmationOpen = true)
        }
    }

    fun dismissConfirmation() {
        state = state.copy(confirmationOpen = false)
    }

    fun refresh(scope: CoroutineScope, onSessionExpired: () -> Unit) {
        if (state.isCancelling) return
        refreshGate.launch(scope) {
            state = state.copy(isRefreshing = true)
            try {
                val code = container.session.current() ?: run {
                    onSessionExpired()
                    return@launch
                }
                loadDetails(code, onSessionExpired)
            } finally {
                state = state.copy(isRefreshing = false)
            }
        }
    }

    fun cancelRequest(scope: CoroutineScope, onSessionExpired: () -> Unit) {
        if (state.isCancelling || !state.canCancel || !state.confirmationOpen) return
        state = state.copy(confirmationOpen = false, isCancelling = true, cancelError = null)
        refreshGate.cancel()
        scope.launch {
            try {
                val code = container.session.current() ?: run {
                    onSessionExpired()
                    return@launch
                }
                when (val result = api.cancel(code, requestId)) {
                    is ApiResult.Success -> showDetails(result.value)
                    is ApiResult.Conflict -> {
                        state = state.copy(cancelError = CancellationError.ALREADY_REVIEWED)
                        loadDetails(code, onSessionExpired)
                    }
                    ApiResult.Unauthorized -> expireSession(onSessionExpired)
                    ApiResult.Network, is ApiResult.Failure -> {
                        state = state.copy(cancelError = CancellationError.NETWORK)
                    }
                    else -> state = state.copy(cancelError = CancellationError.OTHER)
                }
            } finally {
                state = state.copy(isCancelling = false)
            }
        }
    }

    private suspend fun loadDetails(code: String, onSessionExpired: () -> Unit) {
        when (val result = api.get(code, requestId)) {
            is ApiResult.Success -> showDetails(result.value)
            ApiResult.Unauthorized -> expireSession(onSessionExpired)
            else -> state = state.copy(loadFailed = true)
        }
    }

    private fun showDetails(details: RequestDetails) {
        state = state.copy(
            details = details,
            loadFailed = false,
            confirmationOpen = state.confirmationOpen && details.status == RequestStatus.PENDING,
        )
    }

    private suspend fun expireSession(onSessionExpired: () -> Unit) {
        container.session.clear()
        onSessionExpired()
    }
}
