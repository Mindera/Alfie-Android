package com.mindera.alfie.network.extension

import com.apollographql.apollo.ApolloCall
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Error
import com.apollographql.apollo.api.ExecutionContext
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.http.HttpHeader
import com.apollographql.apollo.exception.ApolloHttpException
import com.apollographql.apollo.network.http.HttpInfo
import com.mindera.alfie.core.test.setPrivatePropertyField
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_BAD_REQUEST
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_CONFLICT
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_METHOD_NOT_ALLOWED
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_NOT_FOUND
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_UNAUTHORIZED
import com.mindera.alfie.network.exception.ExceptionErrorCodes.HTTP_CLIENT_ERROR_UN_PROCESSABLE_CONTENT
import com.mindera.alfie.network.exception.ExceptionErrorCodes.INTERNAL_HTTP_ERROR
import com.mindera.alfie.network.exception.GraphNetworkException
import com.mindera.alfie.network.exception.GraphNetworkException.BadRequestException
import com.mindera.alfie.network.exception.GraphNetworkException.ConflictException
import com.mindera.alfie.network.exception.GraphNetworkException.MethodNotAllowedException
import com.mindera.alfie.network.exception.GraphNetworkException.NetworkException
import com.mindera.alfie.network.exception.GraphNetworkException.NotFoundException
import com.mindera.alfie.network.exception.GraphNetworkException.ThrottledException
import com.mindera.alfie.network.exception.GraphNetworkException.TimeoutException
import com.mindera.alfie.network.exception.GraphNetworkException.UnProcessableEntityException
import com.mindera.alfie.network.exception.GraphNetworkException.UnauthorizedException
import io.mockk.coEvery
import io.mockk.every
import io.mockk.impl.annotations.RelaxedMockK
import io.mockk.junit5.MockKExtension
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.net.SocketTimeoutException
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@ExtendWith(MockKExtension::class)
internal class ApolloCallExtTest {

    @RelaxedMockK
    lateinit var apolloResponse: ApolloResponse<Operation.Data>

    @RelaxedMockK
    lateinit var apolloCall: ApolloCall<Operation.Data>

    @BeforeEach
    fun setUp() {
        // A real response always has one; the relaxed mock's field would otherwise be null.
        apolloResponse.setPrivatePropertyField("executionContext", ExecutionContext.Empty)
    }

    @Test
    fun `WHEN response is success THEN unwrap data`() = runTest {
        apolloResponse.setPrivatePropertyField("data", mockk<Operation.Data>())
        every { apolloResponse.hasErrors() } returns false
        coEvery { apolloCall.execute() } returns apolloResponse

        val expected = Result.success(apolloResponse.dataAssertNoErrors)

        val result = apolloCall.unwrap()

        verify { apolloResponse.dataAssertNoErrors }
        assertEquals(expected, result)
    }

    @Test
    fun `WHEN response has errors THEN throw NetworkException exception`() = runTest {
        every { apolloResponse.hasErrors() } returns true
        coEvery { apolloCall.execute() } returns apolloResponse

        val result = apolloCall.unwrap()

        assert(result.isFailure)
        assert(result.exceptionOrNull() is NetworkException)
    }

    @Test
    fun `WHEN a GraphQL error has extensions THEN the exception carries its code and status`() = runTest {
        val error = Error.Builder(message = "Not Found")
            .putExtension("code", "NOT_FOUND")
            .putExtension("status", 404)
            .build()
        every { apolloResponse.hasErrors() } returns true
        apolloResponse.setPrivatePropertyField("errors", listOf(error))
        coEvery { apolloCall.execute() } returns apolloResponse

        val exception = apolloCall.unwrap().exceptionOrNull() as GraphNetworkException

        assertEquals("NOT_FOUND", exception.extensionCode)
        assertEquals(404, exception.extensionStatus)
    }

    @Test
    fun `WHEN a GraphQL error has no extensions THEN the exception carries no code or status`() = runTest {
        apolloResponse.setPrivatePropertyField("errors", listOf(Error.Builder(message = "Something failed").build()))
        every { apolloResponse.hasErrors() } returns true
        coEvery { apolloCall.execute() } returns apolloResponse

        val exception = apolloCall.unwrap().exceptionOrNull()

        assertEquals(
            NetworkException(code = INTERNAL_HTTP_ERROR.code, message = "Something failed"),
            exception
        )
    }

    @Test
    fun `WHEN response has error 401 with a GraphQL error body THEN UnauthorizedException carries its code`() =
        runTest {
            val body = Buffer().writeUtf8(
                """{"errors":[{"message":"Missing or invalid API key","extensions":{"code":"UNAUTHENTICATED"}}]}"""
            )
            val exception = ApolloHttpException(
                statusCode = HTTP_CLIENT_ERROR_UNAUTHORIZED.code,
                headers = listOf(),
                message = "Unit test",
                body = body
            )
            apolloResponse.setPrivatePropertyField("exception", exception)
            coEvery { apolloCall.execute() } returns apolloResponse

            val result = apolloCall.unwrap().exceptionOrNull()

            assertEquals(
                UnauthorizedException(message = "Unit test", extensionCode = "UNAUTHENTICATED"),
                result
            )
        }

    @Test
    fun `WHEN a GraphQL error response came with HTTP 401 THEN UnauthorizedException carries its code`() = runTest {
        val error = Error.Builder(message = "Session expired").putExtension("code", "ERR_SESSION_EXPIRED").build()
        apolloResponse.setPrivatePropertyField("errors", listOf(error))
        apolloResponse.setPrivatePropertyField("executionContext", httpInfo(HTTP_CLIENT_ERROR_UNAUTHORIZED.code))
        every { apolloResponse.hasErrors() } returns true
        coEvery { apolloCall.execute() } returns apolloResponse

        val exception = apolloCall.unwrap().exceptionOrNull()

        assertEquals(
            UnauthorizedException(message = "Session expired", extensionCode = "ERR_SESSION_EXPIRED"),
            exception
        )
    }

    @Test
    fun `WHEN a GraphQL error response came with HTTP 429 THEN ThrottledException carries its code and Retry-After`() =
        runTest {
            val error = Error.Builder(message = "Too many attempts").putExtension("code", "ERR_RATE_LIMITED").build()
            apolloResponse.setPrivatePropertyField("errors", listOf(error))
            apolloResponse.setPrivatePropertyField(
                "executionContext",
                httpInfo(HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS.code, headers = listOf(HttpHeader("Retry-After", "30")))
            )
            every { apolloResponse.hasErrors() } returns true
            coEvery { apolloCall.execute() } returns apolloResponse

            val exception = apolloCall.unwrap().exceptionOrNull()

            assertEquals(
                ThrottledException(
                    code = HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS.code,
                    message = "Too many attempts",
                    retryAfter = 30.seconds,
                    extensionCode = "ERR_RATE_LIMITED"
                ),
                exception
            )
        }

    @Test
    fun `WHEN a GraphQL error response with several errors came with HTTP 401 THEN reads the error that set it`() =
        runTest {
            val errors = listOf(
                Error.Builder(message = "Too many attempts").putExtension("code", "ERR_RATE_LIMITED").build(),
                Error.Builder(message = "Session expired").putExtension("code", "ERR_SESSION_EXPIRED").build()
            )
            apolloResponse.setPrivatePropertyField("errors", errors)
            apolloResponse.setPrivatePropertyField("executionContext", httpInfo(HTTP_CLIENT_ERROR_UNAUTHORIZED.code))
            every { apolloResponse.hasErrors() } returns true
            coEvery { apolloCall.execute() } returns apolloResponse

            val exception = apolloCall.unwrap().exceptionOrNull()

            assertEquals(
                UnauthorizedException(message = "Session expired", extensionCode = "ERR_SESSION_EXPIRED"),
                exception
            )
        }

    @Test
    fun `WHEN a 401 body has several errors THEN reads the error that set it`() = runTest {
        val exception = unauthorizedWithBody(
            Buffer().writeUtf8(
                """{"errors":[{"message":"Not found","extensions":{"code":"NOT_FOUND"}},""" +
                    """{"message":"Session expired","extensions":{"code":"ERR_SESSION_EXPIRED"}}]}"""
            )
        )

        assertEquals(UnauthorizedException(message = "Unit test", extensionCode = "ERR_SESSION_EXPIRED"), exception)
    }

    @Test
    fun `WHEN a 401 body isn't a GraphQL response THEN UnauthorizedException carries no code`() = runTest {
        val exception = unauthorizedWithBody(Buffer().writeUtf8("<html>Unauthorized</html>"))

        assertEquals(UnauthorizedException(message = "Unit test"), exception)
    }

    @Test
    fun `WHEN an error body is read THEN it is closed, whatever it holds`() = runTest {
        listOf("""{"errors":[{"message":"Nope","extensions":{"code":"UNAUTHENTICATED"}}]}""", "not json").forEach { text ->
            val body = ClosingSource(text)

            unauthorizedWithBody(body.buffered)

            assertTrue(body.closed, "Body \"$text\" was left open")
        }
    }

    @Test
    fun `WHEN response has error 400 exception THEN throw BadRequestException`() = runTest {
        val exception = ApolloHttpException(
            statusCode = HTTP_CLIENT_ERROR_BAD_REQUEST.code,
            headers = listOf(),
            message = "Unit test",
            body = null
        )
        apolloResponse.setPrivatePropertyField("exception", exception)

        coEvery { apolloCall.execute() } returns apolloResponse

        val result = apolloCall.unwrap()

        assert(result.isFailure)
        assert(result.exceptionOrNull() is BadRequestException)
    }

    @Test
    fun `WHEN response has error 401 exception THEN throw UnauthorizedException`() = runTest {
        val exception = ApolloHttpException(
            statusCode = HTTP_CLIENT_ERROR_UNAUTHORIZED.code,
            headers = listOf(),
            message = "Unit test",
            body = null
        )
        apolloResponse.setPrivatePropertyField("exception", exception)

        coEvery { apolloCall.execute() } returns apolloResponse

        val result = apolloCall.unwrap()

        assert(result.isFailure)
        assert(result.exceptionOrNull() is UnauthorizedException)
    }

    @Test
    fun `WHEN response has error 404 exception THEN throw NotFoundException`() = runTest {
        val exception = ApolloHttpException(
            statusCode = HTTP_CLIENT_ERROR_NOT_FOUND.code,
            headers = listOf(),
            message = "Unit test",
            body = null
        )
        apolloResponse.setPrivatePropertyField("exception", exception)

        coEvery { apolloCall.execute() } returns apolloResponse

        val result = apolloCall.unwrap()

        assert(result.isFailure)
        assert(result.exceptionOrNull() is NotFoundException)
    }

    @Test
    fun `WHEN response has error 405 exception THEN throw MethodNotAllowedException`() = runTest {
        val exception = ApolloHttpException(
            statusCode = HTTP_CLIENT_ERROR_METHOD_NOT_ALLOWED.code,
            headers = listOf(),
            message = "Unit test",
            body = null
        )
        apolloResponse.setPrivatePropertyField("exception", exception)

        coEvery { apolloCall.execute() } returns apolloResponse

        val result = apolloCall.unwrap()

        assert(result.isFailure)
        assert(result.exceptionOrNull() is MethodNotAllowedException)
    }

    @Test
    fun `WHEN response has error 409 exception THEN throw ConflictException`() = runTest {
        val exception = ApolloHttpException(
            statusCode = HTTP_CLIENT_ERROR_CONFLICT.code,
            headers = listOf(),
            message = "Unit test",
            body = null
        )
        apolloResponse.setPrivatePropertyField("exception", exception)

        coEvery { apolloCall.execute() } returns apolloResponse

        val result = apolloCall.unwrap()

        assert(result.isFailure)
        assert(result.exceptionOrNull() is ConflictException)
    }

    @Test
    fun `WHEN response has error 422 exception THEN throw UnProcessableEntityException`() = runTest {
        val exception = ApolloHttpException(
            statusCode = HTTP_CLIENT_ERROR_UN_PROCESSABLE_CONTENT.code,
            headers = listOf(),
            message = "Unit test",
            body = null
        )
        apolloResponse.setPrivatePropertyField("exception", exception)

        coEvery { apolloCall.execute() } returns apolloResponse

        val result = apolloCall.unwrap()

        assert(result.isFailure)
        assert(result.exceptionOrNull() is UnProcessableEntityException)
    }

    @Test
    fun `WHEN response has error 429 exception THEN throw ThrottledException`() = runTest {
        val exception = ApolloHttpException(
            statusCode = HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS.code,
            headers = listOf(),
            message = "Unit test",
            body = null
        )
        apolloResponse.setPrivatePropertyField("exception", exception)

        coEvery { apolloCall.execute() } returns apolloResponse

        val result = apolloCall.unwrap()

        assert(result.isFailure)
        assert(result.exceptionOrNull() is ThrottledException)
    }

    @Test
    fun `WHEN response has error 429 with Retry-After header THEN ThrottledException carries retryAfter`() = runTest {
        val retryAfterHeader = HttpHeader("Retry-After", "60")
        val exception = ApolloHttpException(
            statusCode = HTTP_CLIENT_ERROR_TOO_MANY_REQUESTS.code,
            headers = listOf(retryAfterHeader),
            message = "Unit test",
            body = null
        )
        apolloResponse.setPrivatePropertyField("exception", exception)

        coEvery { apolloCall.execute() } returns apolloResponse

        val result = apolloCall.unwrap()

        assert(result.isFailure)
        val throttled = result.exceptionOrNull() as? ThrottledException
        assert(throttled?.retryAfter != null)
        assert(throttled?.retryAfter?.inWholeSeconds == 60L)
    }

    @Test
    fun `WHEN SocketTimeoutException is thrown THEN unwrap returns TimeoutException`() = runTest {
        coEvery { apolloCall.execute() } throws SocketTimeoutException("timeout")

        val result = apolloCall.unwrap()

        assert(result.isFailure)
        assert(result.exceptionOrNull() is TimeoutException)
    }

    private suspend fun unauthorizedWithBody(body: BufferedSource): Throwable? {
        val exception = ApolloHttpException(
            statusCode = HTTP_CLIENT_ERROR_UNAUTHORIZED.code,
            headers = listOf(),
            message = "Unit test",
            body = body
        )
        apolloResponse.setPrivatePropertyField("exception", exception)
        coEvery { apolloCall.execute() } returns apolloResponse
        return apolloCall.unwrap().exceptionOrNull()
    }

    @Suppress("DEPRECATION")
    private fun httpInfo(statusCode: Int, headers: List<HttpHeader> = emptyList()) =
        HttpInfo(startMillis = 0, endMillis = 0, statusCode = statusCode, headers = headers)

    private class ClosingSource(text: String) : ForwardingSource(Buffer().writeUtf8(text)) {
        var closed = false
        val buffered = buffer()

        override fun close() {
            closed = true
            super.close()
        }
    }
}
