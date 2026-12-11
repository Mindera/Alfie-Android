package com.mindera.alfie.debug.operational.interceptor

import android.content.Context
import com.chuckerteam.chucker.api.ChuckerInterceptor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

internal class ChuckerCreator @Inject constructor(
    @ApplicationContext private val context: Context
) {

    // Every BFF request carries the BFF API key in Authorization, and release builds include Chucker
    // too, so Chucker never shows it.
    fun create() = ChuckerInterceptor.Builder(context)
        .redactHeaders(AUTHORIZATION_HEADER)
        .build()

    private companion object {
        const val AUTHORIZATION_HEADER = "Authorization"
    }
}
