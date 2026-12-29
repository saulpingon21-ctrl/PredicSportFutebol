package com.example.data

sealed class ApiResult<out T> {
    data class Success<T>(
        val data: T,
        val usedSeason: Int? = null,
        val sourceLabel: String? = null
    ) : ApiResult<T>()

    data class Error(
        val message: String,
        val httpCode: Int? = null,
        val isAuthError: Boolean = false,
        val isQuotaLimit: Boolean = false
    ) : ApiResult<Nothing>()
}
