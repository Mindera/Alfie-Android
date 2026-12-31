package com.mindera.alfie.feature.account.signin

import androidx.annotation.StringRes
import com.mindera.alfie.feature.account.R
import com.mindera.alfie.feature.mappers.toApiErrorType
import com.mindera.alfie.feature.model.toStringRes
import com.mindera.alfie.repository.result.ErrorResult
import com.mindera.alfie.feature.R as FeatureR

private const val ERR_INVALID_CREDENTIALS = "ERR_INVALID_CREDENTIALS"
private const val ERR_RATE_LIMITED = "ERR_RATE_LIMITED"
private const val ERR_LOGIN_STATE_MISMATCH = "ERR_LOGIN_STATE_MISMATCH"

/** What the Shopper sees when Password sign-in fails: the spec's table, else the normal failure messages. */
@StringRes
internal fun ErrorResult.toSignInMessage(): Int = when (extensionCode) {
    ERR_INVALID_CREDENTIALS -> R.string.sign_in_error_invalid_credentials
    ERR_RATE_LIMITED -> FeatureR.string.error_throttled
    else -> type.toApiErrorType().toStringRes()
}

/** What the Shopper sees when finishing Hosted sign-in fails: the spec's table, else the normal failure messages. */
@StringRes
internal fun ErrorResult.toHostedSignInMessage(): Int = when (extensionCode) {
    ERR_LOGIN_STATE_MISMATCH -> R.string.sign_in_error_not_finished
    else -> type.toApiErrorType().toStringRes()
}
