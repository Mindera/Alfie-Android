package com.mindera.alfie.data.datastore.di

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import com.mindera.alfie.data.datastore.CartSessionProto
import com.mindera.alfie.data.datastore.CustomerSessionProto
import com.mindera.alfie.data.datastore.DebugPreferencesProto
import com.mindera.alfie.data.datastore.UserPreferencesProto
import com.mindera.alfie.data.datastore.cart.CartSessionDataSource
import com.mindera.alfie.data.datastore.cart.CartSessionDataSourceImpl
import com.mindera.alfie.data.datastore.cart.CartSessionProtoSerializer
import com.mindera.alfie.data.datastore.customer.CustomerSessionDataSource
import com.mindera.alfie.data.datastore.customer.CustomerSessionDataSourceImpl
import com.mindera.alfie.data.datastore.customer.CustomerSessionProtoSerializer
import com.mindera.alfie.data.datastore.customer.KeystoreSessionCipher
import com.mindera.alfie.data.datastore.debug.DebugPreferencesDataSource
import com.mindera.alfie.data.datastore.debug.DebugPreferencesDataSourceImpl
import com.mindera.alfie.data.datastore.debug.DebugPreferencesProtoSerializer
import com.mindera.alfie.data.datastore.user.UserPreferencesDataSource
import com.mindera.alfie.data.datastore.user.UserPreferencesDataSourceImpl
import com.mindera.alfie.data.datastore.user.UserPreferencesProtoSerializer
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal interface DataStoreModule {

    companion object {
        private const val DEBUG_SETTINGS_FILE_NAME = "debug_settings.pb"
        private const val USER_SETTINGS_FILE_NAME = "app_session_settings.pb"
        private const val CART_SESSION_FILE_NAME = "cart_session.pb"

        // Excluded from backups by name in the app's backup_rules.xml and data_extraction_rules.xml.
        private const val CUSTOMER_SESSION_FILE_NAME = "customer_session.pb"

        @Provides
        @Singleton
        fun providesDebugPreferencesDataStore(
            @ApplicationContext context: Context
        ): DataStore<DebugPreferencesProto> {
            val corruptionHandler: (CorruptionException) -> DebugPreferencesProto = {
                DebugPreferencesProto.getDefaultInstance()
            }

            return DataStoreFactory.create(
                serializer = DebugPreferencesProtoSerializer(),
                corruptionHandler = ReplaceFileCorruptionHandler(corruptionHandler)
            ) {
                context.dataStoreFile(DEBUG_SETTINGS_FILE_NAME)
            }
        }

        @Provides
        @Singleton
        fun providesUserPreferencesDataStore(
            @ApplicationContext context: Context
        ): DataStore<UserPreferencesProto> {
            val corruptionHandler: (CorruptionException) -> UserPreferencesProto = {
                UserPreferencesProto.getDefaultInstance()
            }

            return DataStoreFactory.create(
                serializer = UserPreferencesProtoSerializer(),
                corruptionHandler = ReplaceFileCorruptionHandler(corruptionHandler)
            ) {
                context.dataStoreFile(USER_SETTINGS_FILE_NAME)
            }
        }

        @Provides
        @Singleton
        fun providesCartSessionDataStore(
            @ApplicationContext context: Context
        ): DataStore<CartSessionProto> {
            // A corrupt file loses only the Cart id: the Cart itself lives on the BFF.
            val corruptionHandler: (CorruptionException) -> CartSessionProto = {
                CartSessionProto.getDefaultInstance()
            }

            return DataStoreFactory.create(
                serializer = CartSessionProtoSerializer(),
                corruptionHandler = ReplaceFileCorruptionHandler(corruptionHandler)
            ) {
                context.dataStoreFile(CART_SESSION_FILE_NAME)
            }
        }

        @Provides
        @Singleton
        fun providesCustomerSessionDataStore(
            @ApplicationContext context: Context
        ): DataStore<CustomerSessionProto> {
            // A file that can't be read or decrypted starts the Shopper signed out.
            val corruptionHandler: (CorruptionException) -> CustomerSessionProto = {
                CustomerSessionProto.getDefaultInstance()
            }

            return DataStoreFactory.create(
                serializer = CustomerSessionProtoSerializer(cipher = KeystoreSessionCipher()),
                corruptionHandler = ReplaceFileCorruptionHandler(corruptionHandler)
            ) {
                context.dataStoreFile(CUSTOMER_SESSION_FILE_NAME)
            }
        }
    }

    @Binds
    fun bindDebugPreferencesDataSource(
        debugPreferencesDataSourceImpl: DebugPreferencesDataSourceImpl
    ): DebugPreferencesDataSource

    @Binds
    fun bindUserPreferencesDataSource(
        userPreferencesDataSourceImpl: UserPreferencesDataSourceImpl
    ): UserPreferencesDataSource

    @Binds
    fun bindCartSessionDataSource(
        cartSessionDataSourceImpl: CartSessionDataSourceImpl
    ): CartSessionDataSource

    @Binds
    fun bindCustomerSessionDataSource(
        customerSessionDataSourceImpl: CustomerSessionDataSourceImpl
    ): CustomerSessionDataSource
}
