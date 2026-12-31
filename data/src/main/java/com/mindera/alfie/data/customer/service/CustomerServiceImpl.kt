package com.mindera.alfie.data.customer.service

import com.apollographql.apollo.ApolloClient
import com.mindera.alfie.graphql.bff.CustomerLoginCompleteMutation
import com.mindera.alfie.graphql.bff.CustomerLoginMethodQuery
import com.mindera.alfie.graphql.bff.CustomerLoginStartMutation
import com.mindera.alfie.graphql.bff.CustomerLoginWithPasswordMutation
import com.mindera.alfie.graphql.bff.CustomerLogoutMutation
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.graphql.bff.type.CustomerLoginMethod
import com.mindera.alfie.network.extension.unwrap
import com.mindera.alfie.network.graphql.GraphService
import com.mindera.alfie.network.interceptor.sensitive
import com.mindera.alfie.network.interceptor.withCustomerToken
import javax.inject.Inject

internal class CustomerServiceImpl @Inject constructor(
    apolloClient: ApolloClient
) : GraphService(apolloClient), CustomerService {

    override suspend fun getLoginMethod(): Result<CustomerLoginMethod> =
        query(CustomerLoginMethodQuery()).unwrap().map { it.customerLoginMethod }

    override suspend fun loginWithPassword(
        email: String,
        password: String
    ): Result<CustomerLoginWithPasswordMutation.CustomerLoginWithPassword> =
        // The request carries the password and the response the token.
        mutate(CustomerLoginWithPasswordMutation(email = email, password = password)).sensitive().unwrap()
            .map { it.customerLoginWithPassword }

    // The response's `state` is what ties the callback to this sign-in.
    override suspend fun loginStart(): Result<CustomerLoginStartMutation.CustomerLoginStart> =
        mutate(CustomerLoginStartMutation()).sensitive().unwrap().map { it.customerLoginStart }

    // The request carries the platform's one-time code and the response the token.
    override suspend fun loginComplete(
        code: String,
        state: String
    ): Result<CustomerLoginCompleteMutation.CustomerLoginComplete> =
        mutate(CustomerLoginCompleteMutation(code = code, state = state)).sensitive().unwrap()
            .map { it.customerLoginComplete }

    // The response is the Customer's email and name.
    override suspend fun getMe(token: String): Result<MeQuery.Me> =
        query(MeQuery()).withCustomerToken(token).sensitive().unwrap().map { it.me }

    // The request carries the token.
    override suspend fun logout(token: String): Result<Boolean> =
        mutate(CustomerLogoutMutation()).withCustomerToken(token).sensitive().unwrap().map { it.customerLogout }
}
