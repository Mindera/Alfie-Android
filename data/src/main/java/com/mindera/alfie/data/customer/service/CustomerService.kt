package com.mindera.alfie.data.customer.service

import com.mindera.alfie.graphql.bff.CustomerLoginWithPasswordMutation
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.graphql.bff.type.CustomerLoginMethod

internal interface CustomerService {

    suspend fun getLoginMethod(): Result<CustomerLoginMethod>

    suspend fun loginWithPassword(
        email: String,
        password: String
    ): Result<CustomerLoginWithPasswordMutation.CustomerLoginWithPassword>

    /** Sent with the customer token, so the session must hand it to the client before calling this. */
    suspend fun getMe(): Result<MeQuery.Me>
}
