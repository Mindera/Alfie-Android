package com.mindera.alfie.data.customer.service

import com.apollographql.apollo.ApolloClient
import com.mindera.alfie.graphql.bff.CustomerLoginMethodQuery
import com.mindera.alfie.graphql.bff.CustomerLoginWithPasswordMutation
import com.mindera.alfie.graphql.bff.MeQuery
import com.mindera.alfie.graphql.bff.type.CustomerLoginMethod
import com.mindera.alfie.network.extension.unwrap
import com.mindera.alfie.network.graphql.GraphService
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
        mutate(CustomerLoginWithPasswordMutation(email = email, password = password)).unwrap()
            .map { it.customerLoginWithPassword }

    override suspend fun getMe(): Result<MeQuery.Me> = query(MeQuery()).unwrap().map { it.me }
}
