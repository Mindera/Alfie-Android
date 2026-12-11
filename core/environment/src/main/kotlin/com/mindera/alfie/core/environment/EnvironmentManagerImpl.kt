package com.mindera.alfie.core.environment

import com.mindera.alfie.core.environment.model.BuildConfiguration
import com.mindera.alfie.core.environment.model.Environment
import com.mindera.alfie.core.environment.model.Environments
import com.mindera.alfie.data.datastore.DebugPreferencesProto.EnvironmentProto
import com.mindera.alfie.data.datastore.debug.DebugPreferencesDataSource
import com.mindera.alfie.debug.runner.DebugSuspendRunner
import javax.inject.Inject

private const val DEFAULT_CUSTOM_URL = "https://api-preview-000.localhost:4000/graphql"
private const val DEFAULT_WEB_URL = "https://www.alfie.com"

internal class EnvironmentManagerImpl @Inject constructor(
    private val debugPreferencesDataSource: DebugPreferencesDataSource,
    private val buildConfiguration: BuildConfiguration,
    private val debugRunner: DebugSuspendRunner
) : EnvironmentManager {

    override suspend fun current(): Environment = debugRunner(
        onRelease = { buildConfiguration.environments.prod },
        onDebug = {
            debugPreferencesDataSource.getEnvironment { environment, customUrl ->
                when (environment) {
                    EnvironmentProto.DEV,
                    EnvironmentProto.UNRECOGNIZED -> buildConfiguration.environments.dev
                    EnvironmentProto.PRE_PROD -> buildConfiguration.environments.preProd
                    EnvironmentProto.PROD -> buildConfiguration.environments.prod
                    EnvironmentProto.CUSTOM -> Environment.Custom(
                        graphQLUrl = customUrl.orEmpty(),
                        webUrl = DEFAULT_WEB_URL,
                        apiKey = customApiKey()
                    )
                }
            }
        }
    )

    override fun environments(): Environments = buildConfiguration.environments

    override suspend fun custom(): Environment.Custom = current() as? Environment.Custom
        ?: Environment.Custom(
            graphQLUrl = debugPreferencesDataSource.getCustomUrl()
                ?.takeIf { it.isNotBlank() }
                ?: DEFAULT_CUSTOM_URL,
            webUrl = DEFAULT_WEB_URL,
            apiKey = customApiKey()
        )

    // A Custom environment is a developer's own BFF, such as the local BFF on the machine's LAN IP, so
    // it takes the Dev key.
    private fun customApiKey() = buildConfiguration.environments.dev.apiKey

    override suspend fun update(environment: Environment) {
        debugPreferencesDataSource.updateEnvironment {
            when (environment) {
                is Environment.Dev -> EnvironmentProto.DEV
                is Environment.PreProd -> EnvironmentProto.PRE_PROD
                is Environment.Prod -> EnvironmentProto.PROD
                is Environment.Custom -> EnvironmentProto.CUSTOM
            }
        }
        if (environment is Environment.Custom) {
            debugPreferencesDataSource.updateCustomUrl(environment.graphQLUrl)
        }
    }
}
