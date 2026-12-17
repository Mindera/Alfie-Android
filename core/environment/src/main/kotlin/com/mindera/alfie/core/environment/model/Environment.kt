package com.mindera.alfie.core.environment.model

/**
 * A BFF the app can talk to, and the [BffApiKey] the app sends to it.
 */
sealed class Environment(
    open val graphQLUrl: String,
    open val webUrl: String,
    open val apiKey: BffApiKey
) {

    data class Dev(
        override val graphQLUrl: String,
        override val webUrl: String,
        override val apiKey: BffApiKey
    ) : Environment(
        graphQLUrl = graphQLUrl,
        webUrl = webUrl,
        apiKey = apiKey
    )

    data class PreProd(
        override val graphQLUrl: String,
        override val webUrl: String,
        override val apiKey: BffApiKey
    ) : Environment(
        graphQLUrl = graphQLUrl,
        webUrl = webUrl,
        apiKey = apiKey
    )

    data class Prod(
        override val graphQLUrl: String,
        override val webUrl: String,
        override val apiKey: BffApiKey
    ) : Environment(
        graphQLUrl = graphQLUrl,
        webUrl = webUrl,
        apiKey = apiKey
    )

    data class Custom(
        override val graphQLUrl: String,
        override val webUrl: String,
        override val apiKey: BffApiKey
    ) : Environment(
        graphQLUrl = graphQLUrl,
        webUrl = webUrl,
        apiKey = apiKey
    )
}
