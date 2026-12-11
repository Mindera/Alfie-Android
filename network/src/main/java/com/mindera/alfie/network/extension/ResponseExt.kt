package com.mindera.alfie.network.extension

import com.apollographql.apollo.api.AnyAdapter
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.CustomScalarAdapters
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.json.jsonReader
import com.apollographql.apollo.exception.ApolloHttpException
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
private const val HTTP_CLIENT_ERROR_MIN_CODE = 400
private const val HTTP_CLIENT_ERROR_MAX_CODE = 499
private const val HTTP_SERVER_ERROR_MIN_CODE = 500
private const val HTTP_SERVER_ERROR_MAX_CODE = 599
private const val RETRY_AFTER_HEADER = "Retry-After"
private const val EXTENSION_CODE = "code"
private const val EXTENSION_STATUS = "status"
private const val ERRORS = "errors"
private const val EXTENSIONS = "extensions"

fun <T : Operation.Data> ApolloResponse<T>.toException(): Throwable = when {
    hasErrors().not() && exception == null && data == null -> {
        InvalidResponseException(message = "Call successful, but response body is null")
    }
    exception is ApolloHttpException -> {
        val httpException = exception as ApolloHttpException
        val retryAfter = httpException.headers
            .firstOrNull { it.name.equals(RETRY_AFTER_HEADER, ignoreCase = true) }
            ?.value
            ?.toLongOrNull()
            ?.seconds
        mapException(
            code = httpException.statusCode,
            message = httpException.message.orEmpty(),
            retryAfter = retryAfter,
            extensions = BffErrorExtensions.from(httpException.body)
        )
    }
    else -> {
        val firstError = errors?.first()
        val errorMessage = firstError?.message.orEmpty()
        val extractedCode = errorMessage.filter(Char::isDigit)
        val errorCode = if (extractedCode.isNotEmpty()) {
            extractedCode.take(HTTP_ERROR_NUMBER_CUTOFF).toInt()
        } else {
            INTERNAL_HTTP_ERROR.code
        }
        mapException(
            code = errorCode,
            message = errorMessage,
            extensions = BffErrorExtensions.from(firstError?.extensions)
        )
    }
}

/** The BFF's `extensions.code` and `extensions.status` on the first GraphQL error. */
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
        fun from(body: BufferedSource?): BffErrorExtensions = body?.use {
            runCatching {
                val response = AnyAdapter.fromJson(it.jsonReader(), CustomScalarAdapters.Empty) as? Map<*, *>
                val firstError = (response?.get(ERRORS) as? List<*>)?.firstOrNull() as? Map<*, *>
                @Suppress("UNCHECKED_CAST")
                from(firstError?.get(EXTENSIONS) as? Map<String, Any?>)
            }.getOrNull()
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
        INTERNAL_HTTP_ERROR.code -> NetworkException(code, message, extensionCode, extensionStatus)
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
        HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS_EXTENDED.code ->
            ThrottledException(code, message, retryAfter, extensionCode, extensionStatus)
        in HTTP_CLIENT_ERROR_MIN_CODE..HTTP_CLIENT_ERROR_MAX_CODE ->
            ClientException(code, message, extensionCode, extensionStatus)
        in HTTP_SERVER_ERROR_MIN_CODE..HTTP_SERVER_ERROR_MAX_CODE ->
            ServerException(code, message, extensionCode, extensionStatus)
        else -> UnexpectedException(message = message, extensionCode = extensionCode, extensionStatus = extensionStatus)
    }
}
