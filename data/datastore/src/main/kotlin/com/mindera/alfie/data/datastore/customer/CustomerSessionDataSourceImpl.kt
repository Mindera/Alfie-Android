package com.mindera.alfie.data.datastore.customer

import androidx.datastore.core.DataStore
import com.mindera.alfie.core.commons.dispatcher.DispatcherProvider
import com.mindera.alfie.data.datastore.CustomerSessionProto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal class CustomerSessionDataSourceImpl @Inject constructor(
    private val dataStore: DataStore<CustomerSessionProto>,
    private val dispatcherProvider: DispatcherProvider
) : CustomerSessionDataSource {

    override suspend fun getSession(): StoredCustomerSession? = withContext(dispatcherProvider.io()) {
        dataStore.data.first()
            .takeIf { it.token.isNotEmpty() }
            ?.let {
                StoredCustomerSession(token = it.token, expiresAt = it.expiresAt, displayName = it.displayName, bffUrl = it.bffUrl)
            }
    }

    override suspend fun setSession(session: StoredCustomerSession) {
        withContext(dispatcherProvider.io()) {
            dataStore.updateData {
                CustomerSessionProto.newBuilder()
                    .setToken(session.token)
                    .setExpiresAt(session.expiresAt)
                    .setDisplayName(session.displayName)
                    .setBffUrl(session.bffUrl)
                    .build()
            }
        }
    }

    override suspend fun clearSession() {
        withContext(dispatcherProvider.io()) {
            dataStore.updateData { CustomerSessionProto.getDefaultInstance() }
        }
    }
}
