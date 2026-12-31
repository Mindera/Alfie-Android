package com.mindera.alfie.network.extension

import com.apollographql.apollo.api.AnyAdapter
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.CustomScalarAdapters
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.http.HttpHeader
import com.apollographql.apollo.api.json.jsonReader
import com.apollographql.apollo.exception.ApolloHttpException
import com.apollographql.apollo.network.http.HttpInfo
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_BAD_REQUEST
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_CONFLICT
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_METHOD_NOT_ALLOWED
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_NOT_FOUND
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS_EXTENDED
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_UNAUTHORIZED
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_UN_PROCESSABLE_CONTENT
import com.mindera.alfie.network.exception.ExceptionErrorCodes.INTERNAL_HTTP_ERROR
import com.mindera.alfie.network.exception.GraphNetworkException.BadRequestException
import com.mindera.alfie.network.exception.GraphNetworkException.ClientException
import com.mindera.alfie.network.exception.GraphNetworkException.ConflictException
import com.mindera.alfie.network.exception.GraphNetworkException.InvalidResponseException
import com.mindera.alfie.network.exception.GraphNetworkException.MethodNotAllowedException
import com.mindera.alfie.network.exception.GraphNetworkException.NetworkException
import com.mindera.alfie.network.exception.GraphNetworkException.NotFoundException
import com.mindera.alfie.network.exception.GraphNetworkException.ServerException
import com.mindera.alfie.network.exception.GraphNetworkException.ThrottledException
import com.mindera.alfie.network.exception.GraphNetworkException.UnProcessableEntityException
import com.mindera.alfie.network.exception.GraphNetworkException.UnauthorizedException
import com.mindera.alfie.network.exception.GraphNetworkException.UnexpectedException
import okio.BufferedSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val HTTP_ERROR_NUMBER_CUTOFF = 3
private const val HTTP_SUCCESS_MIN_CODE = 200
private const val HTTP_SUCCESS_MAX_CODE = 299
private const val HTTP_CLIENT_ERROR_MIN_CODE = 400
private const val HTTP_CLIENT_ERROR_MAX_CODE = 499
private const val HTTP_SERVER_ERROR_MIN_CODE = 500
private const val HTTP_SERVER_ERROR_MAX_CODE = 599
private const val RETRY_AFTER_HEADER = "Retry-After"
private const val EXTENSION_CODE = "code"
private const val EXTENSION_STATUS = "status"
private const val ERRORS = "errors"
private const val EXTENSIONS = "extensions"

/** The BFF's codes for Sign-in expiry: the customer session has ended. Each is answered with a 401. */
internal val SIGN_IN_EXPIRY_CODES = setOf("UNAUTHENTICATED", "ERR_UNAUTHENTICATED", "ERR_SESSION_EXPIRED")

// The BFF answers these codes with this HTTP status (its error-http-status plugin). When a response has
// several errors, the one whose code set the status is the one read.
private val HTTP_STATUS_BY_BFF_CODE =
    SIGN_IN_EXPIRY_CODES.associateWith { HTTP_CLIENT_ERROR_UNAUTHORIZED.code } +
        ("ERR_RATE_LIMITED" to HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS.code)

/**
 * The `errors` of a GraphQL error response in [body], or null when the body isn't one. Doesn't close
 * [body].
 */
internal fun bffErrors(body: BufferedSource): List<Map<*, *>>? = runCatching {
    val response = AnyAdapter.fromJson(body.jsonReader(), CustomScalarAdapters.Empty) as? Map<*, *>
    (response?.get(ERRORS) as? List<*>)?.filterIsInstance<Map<*, *>>()
}.getOrNull()

/** An error's `extensions.code`. */
internal fun Map<*, *>.bffErrorCode(): String? = (this[EXTENSIONS] as? Map<*, *>)?.get(EXTENSION_CODE) as? String

fun <T : Operation.Data> ApolloResponse<T>.toException(): Throwable = when {
    hasErrors().not() && exception == null && data == null -> {
        InvalidResponseException(message = "Call successful, but response body is null")
    }
    exception is ApolloHttpException -> {
        val httpException = exception as ApolloHttpException
        mapException(
            code = httpException.statusCode,
            message = httpException.message.orEmpty(),
            retryAfter = httpException.headers.retryAfter(),
            extensions = BffErrorExtensions.fromErrorBody(httpException.body, httpException.statusCode)
        )
    }
    else -> {
        // A GraphQL error response can still come with a non-2xx status: the BFF answers its
        // session codes with 401 and too many sign-in attempts with 429, and Apollo parses them
        // because they are `application/graphql-response+json`. That status wins over the message.
        val httpInfo = executionContext[HttpInfo]
        val httpErrorCode = httpInfo?.statusCode?.takeUnless { it in HTTP_SUCCESS_MIN_CODE..HTTP_SUCCESS_MAX_CODE }
        val error = errors?.explaining(httpErrorCode) { it.extensions }
        val errorMessage = error?.message.orEmpty()
        mapException(
            code = httpErrorCode ?: errorMessage.errorCodeFromDigits(),
            message = errorMessage,
            retryAfter = httpInfo?.headers?.retryAfter(),
            extensions = BffErrorExtensions.from(error?.extensions)
        )
    }
}

private fun <E> List<E>.explaining(httpStatus: Int?, extensions: (E) -> Map<*, *>?): E? =
    firstOrNull { httpStatus != null && HTTP_STATUS_BY_BFF_CODE[extensions(it)?.get(EXTENSION_CODE)] == httpStatus }
        ?: firstOrNull()

private fun String.errorCodeFromDigits(): Int {
    val extractedCode = filter(Char::isDigit)
    return if (extractedCode.isNotEmpty()) {
        extractedCode.take(HTTP_ERROR_NUMBER_CUTOFF).toInt()
    } else {
        INTERNAL_HTTP_ERROR.code
    }
}

private fun List<HttpHeader>.retryAfter(): Duration? =
    firstOrNull { it.name.equals(RETRY_AFTER_HEADER, ignoreCase = true) }
        ?.value
        ?.toLongOrNull()
        ?.seconds

private data class BffErrorExtensions(val code: String?, val status: Int?) {
    companion object {
        val NONE = BffErrorExtensions(code = null, status = null)

        fun from(extensions: Map<String, Any?>?) = BffErrorExtensions(
            code = extensions?.get(EXTENSION_CODE) as? String,
            status = (extensions?.get(EXTENSION_STATUS) as? Number)?.toInt()
        )

        /**
         * Apollo rejects a non-2xx response without parsing it unless its content type is
         * `application/graphql-response+json`. The BFF's auth middleware answers its 401 that way,
         * in plain `application/json`, but the body is still a GraphQL error response, so the
         * extensions are read from it. A body that isn't one carries no extensions. The body is
         * always closed.
         */
        fun fromErrorBody(body: BufferedSource?, httpStatus: Int): BffErrorExtensions = body?.use {
            val error = bffErrors(it)?.explaining(httpStatus) { error -> error[EXTENSIONS] as? Map<*, *> }
            @Suppress("UNCHECKED_CAST")
            from(error?.get(EXTENSIONS) as? Map<String, Any?>)
        } ?: NONE
    }
}

private fun mapException(
    code: Int,
    message: String,
    retryAfter: Duration? = null,
    extensions: BffErrorExtensions = BffErrorExtensions.NONE
): Throwable {
    val extensionCode = extensions.code
    val extensionStatus = extensions.status
    return when (code) {
        INTERNAL_HTTP_ERROR.code -> NetworkException(
            code = code,
            message = message,
            extensionCode = extensionCode,
            extensionStatus = extensionStatus
        )
        HTTP_CLIENT_ERROR_BAD_REQUEST.code ->
            BadRequestException(message = message, extensionCode = extensionCode, extensionStatus = extensionStatus)
        HTTP_CLIENT_ERROR_UNAUTHORIZED.code ->
            UnauthorizedException(message = message, extensionCode = extensionCode, extensionStatus = extensionStatus)
        HTTP_CLIENT_ERROR_NOT_FOUND.code ->
            NotFoundException(message = message, extensionCode = extensionCode, extensionStatus = extensionStatus)
        HTTP_CLIENT_ERROR_METHOD_NOT_ALLOWED.code -> MethodNotAllowedException(
            message = message,
            extensionCode = extensionCode,
            extensionStatus = extensionStatus
        )
        HTTP_CLIENT_ERROR_CONFLICT.code ->
            ConflictException(message = message, extensionCode = extensionCode, extensionStatus = extensionStatus)
        HTTP_CLIENT_ERROR_UN_PROCESSABLE_CONTENT.code -> UnProcessableEntityException(
            message = message,
            extensionCode = extensionCode,
            extensionStatus = extensionStatus
        )
        HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS.code,
        HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS_EXTENDED.code -> ThrottledException(
            code = code,
            message = message,
            retryAfter = retryAfter,
            extensionCode = extensionCode,
            extensionStatus = extensionStatus
        )
        in HTTP_CLIENT_ERROR_MIN_CODE..HTTP_CLIENT_ERROR_MAX_CODE -> ClientException(
            code = code,
            message = message,
            extensionCode = extensionCode,
            extensionStatus = extensionStatus
        )
        in HTTP_SERVER_ERROR_MIN_CODE..HTTP_SERVER_ERROR_MAX_CODE -> ServerException(
            code = code,
            message = message,
            extensionCode = extensionCode,
            extensionStatus = extensionStatus
        )
        else -> UnexpectedException(message = message, extensionCode = extensionCode, extensionStatus = extensionStatus)
    }
}
