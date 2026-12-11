package com.mindera.alfie.core.environment.model

/**
 * A BFF the app can talk to. [apiKey] is the BFF API key the app sends to it, from build config; empty
 * when none is configured.
 */
sealed class Environment(
    open val graphQLUrl: String,
    open val webUrl: String,
    open val apiKey: String
) {

    data class Dev(
        override val graphQLUrl: String,
        override val webUrl: String,
        override val apiKey: String
    ) : Environment(
        graphQLUrl = graphQLUrl,
        webUrl = webUrl,
        apiKey = apiKey
    )

    data class PreProd(
        override val graphQLUrl: String,
        override val webUrl: String,
        override val apiKey: String
    ) : Environment(
        graphQLUrl = graphQLUrl,
        webUrl = webUrl,
        apiKey = apiKey
    )

    data class Prod(
        override val graphQLUrl: String,
        override val webUrl: String,
        override val apiKey: String
    ) : Environment(
        graphQLUrl = graphQLUrl,
        webUrl = webUrl,
        apiKey = apiKey
    )

    data class Custom(
        override val graphQLUrl: String,
        override val webUrl: String,
        override val apiKey: String
    ) : Environment(
        graphQLUrl = graphQLUrl,
        webUrl = webUrl,
        apiKey = apiKey
    )
}
