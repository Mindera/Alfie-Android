package com.mindera.alfie.buildconvention

import com.android.build.api.dsl.ApplicationDefaultConfig
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.GradleException
import org.gradle.api.Project
import java.util.Properties

private const val GRAPHQL_SUFFIX = "GraphQL"
private const val WEB_SUFFIX = "Web"
private const val API_KEY_SUFFIX = "ApiKey"
private const val LOCAL_PROPERTIES = "local.properties"

// The builds handed to testers and users, and the deployed BFFs they talk to. Every build has the debug
// menu's environment switch, so each of these builds needs both deployed BFFs' keys.
private val DISTRIBUTED_BUILD_TYPES = setOf(BuildType.BETA, BuildType.RELEASE)
private val DEPLOYED_ENVIRONMENTS = listOf(Environment.PreProd, Environment.Prod)

enum class Environment(
    val url: String,
    val buildType: BuildType,
    val webHost: String = "localhost:4000"
) {
    Dev(
        // Android emulator reaches the host machine via 10.0.2.2.
        // The local BFF serves on port 4000.
        // For a real device, use the Custom environment with your machine's LAN IP.
        url = "http://10.0.2.2:4000/graphql",
        buildType = BuildType.DEBUG
    ),
    PreProd(
        // TODO(ALFMOB-336): Replace with real PreProd BFF URL once confirmed by the BFF team.
        url = "https://api-preprod.alfie.com/graphql",
        buildType = BuildType.BETA
    ),
    Prod(
        // TODO(ALFMOB-336): Replace with real Prod BFF URL once confirmed by the BFF team.
        url = "https://api.alfie.com/graphql",
        buildType = BuildType.RELEASE
    );

    /** The build property that holds this environment's BFF API key: ALFIE_BFF_API_KEY_DEV, _PREPROD or _PROD. */
    val apiKeyProperty: String get() = "ALFIE_BFF_API_KEY_${name.uppercase()}"
}

/**
 * This environment's BFF API key, which never lives in source control. The first of these that sets
 * [Environment.apiKeyProperty] to a non-blank value wins: a Gradle property (`-P`, or
 * `~/.gradle/gradle.properties`), an environment variable, the root `local.properties`. Empty when
 * none does: the app then sends no key, which only a BFF started with `AUTH_DISABLED=true` accepts.
 */
fun Project.bffApiKey(environment: Environment): String {
    val property = environment.apiKeyProperty
    val localProperties = providers.fileContents(rootProject.layout.projectDirectory.file(LOCAL_PROPERTIES))
        .asText
        .map { text -> Properties().apply { load(text.reader()) }.getProperty(property).orEmpty() }
    return providers.gradleProperty(property).filter { it.isNotBlank() }
        .orElse(providers.environmentVariable(property).filter { it.isNotBlank() })
        .orElse(localProperties)
        .getOrElse("")
        .trim()
}

/** [value] as a Java string literal, for a `buildConfigField` of type `String`. */
fun javaStringLiteral(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

fun ApplicationDefaultConfig.setEnvironmentsFields(project: Project) {
    Environment.values().forEach {
        buildConfigField("String", "${it.name}$GRAPHQL_SUFFIX", javaStringLiteral(it.url))
        buildConfigField("String", "${it.name}$WEB_SUFFIX", javaStringLiteral("https://${it.webHost}"))
        buildConfigField("String", "${it.name}$API_KEY_SUFFIX", javaStringLiteral(project.bffApiKey(it)))
    }
}

/**
 * Fails a beta or release build when a deployed BFF's key is blank, rather than shipping an app that
 * BFF refuses with a 401 on every request. Debug and UI test builds still build without keys: they
 * talk to a local BFF, which can run with auth off.
 */
fun Project.requireBffApiKeysForDistributedBuilds() {
    val missing = DEPLOYED_ENVIRONMENTS.filter { bffApiKey(it).isBlank() }.map { it.apiKeyProperty }
    if (missing.isEmpty()) return
    extensions.getByType(ApplicationAndroidComponentsExtension::class.java).onVariants { variant ->
        if (DISTRIBUTED_BUILD_TYPES.none { it.buildName == variant.buildType }) return@onVariants
        val variantName = variant.name.replaceFirstChar { it.uppercase() }
        val check = tasks.register("check${variantName}BffApiKeys") {
            doLast {
                throw GradleException(
                    "A $variantName build needs the deployed BFFs' API keys. Not set: ${missing.joinToString()}. " +
                        "See the README, \"BFF API key\"."
                )
            }
        }
        tasks.matching { it.name == "pre${variantName}Build" }.configureEach { dependsOn(check) }
    }
}
