package com.mindera.alfie.repository.result

/**
 * @property code the network exception's code, as a string: an HTTP status, or an internal one.
 * @property extensionCode the BFF's `errors[].extensions.code` (e.g. `ERR_SESSION_EXPIRED`), when the
 * response carried one.
 * @property extensionStatus the BFF's `errors[].extensions.status`, when the response carried one.
 */
data class ErrorResult(
    val type: ErrorType,
    val errorMessage: String? = null,
    val code: String? = null,
    val extensionCode: String? = null,
    val extensionStatus: Int? = null
) : Exception()
