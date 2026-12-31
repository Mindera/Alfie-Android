package com.mindera.alfie.data.customer.service

import com.mindera.alfie.graphql.bff.CustomerLoginCompleteMutation
import com.mindera.alfie.graphql.bff.CustomerLoginStartMutation
import com.mindera.alfie.graphql.bff.CustomerLoginWithPasswordMutation
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.graphql.bff.type.CustomerLoginMethod

internal interface CustomerService {

    suspend fun getLoginMethod(): Result<CustomerLoginMethod>

    suspend fun loginWithPassword(
        email: String,
        password: String
    ): Result<CustomerLoginWithPasswordMutation.CustomerLoginWithPassword>

    suspend fun loginStart(): Result<CustomerLoginStartMutation.CustomerLoginStart>

    suspend fun loginComplete(code: String, state: String): Result<CustomerLoginCompleteMutation.CustomerLoginComplete>

    /** Sent with [token], so it works before the session holds it. */
    suspend fun getMe(token: String): Result<MeQuery.Me>

    /** Sent with [token], not the session's: the session has dropped it by then. */
    suspend fun logout(token: String): Result<Boolean>
}
