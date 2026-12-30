package com.mindera.alfie.data.customer.di

import com.mindera.alfie.data.customer.CustomerSessionRepositoryImpl
import com.mindera.alfie.data.customer.service.CustomerService
import com.mindera.alfie.data.customer.service.CustomerServiceImpl
import com.mindera.alfie.network.interceptor.CustomerTokenSource
import com.mindera.alfie.network.interceptor.SignInExpiryListener
import com.mindera.alfie.repository.customer.CustomerSessionRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock

@Module
@InstallIn(SingletonComponent::class)
internal interface CustomerModule {

    // All three bindings are the one session: CustomerSessionRepositoryImpl is a @Singleton.
    @Binds
    fun bindCustomerSessionRepository(impl: CustomerSessionRepositoryImpl): CustomerSessionRepository

    @Binds
    fun bindCustomerTokenSource(impl: CustomerSessionRepositoryImpl): CustomerTokenSource

    @Binds
    fun bindSignInExpiryListener(impl: CustomerSessionRepositoryImpl): SignInExpiryListener

    @Binds
    fun bindCustomerService(impl: CustomerServiceImpl): CustomerService

    companion object {
        // Tells the session when its token has expired.
        @Provides
        fun provideClock(): Clock = Clock.systemUTC()
    }
}
