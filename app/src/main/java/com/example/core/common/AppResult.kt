package com.example.core.common

enum class OperationStatus(val label: String) {
    SUCCESS("Success"),
    REQUEST_FAILED("Request failed"),
    AUTHENTICATION_REQUIRED("Authentication required"),
    UNSUPPORTED_MODEL("Unsupported model"),
    UNSUPPORTED_FIRMWARE("Unsupported firmware"),
    VERIFICATION_UNAVAILABLE("Verification unavailable"),
    CONNECTION_TIMEOUT("Connection timeout")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String, val cause: Throwable? = null) : UiState<Nothing>
}
