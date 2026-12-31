package com.mindera.alfie.buildconvention

import com.android.build.api.dsl.ApplicationDefaultConfig
import org.gradle.api.Project
import java.util.Properties

private const val GRAPHQL_SUFFIX = "GraphQL"
private const val WEB_SUFFIX = "Web"
private const val LOCAL_PROPERTIES = "local.properties"

/**
 * The Web site Hosted sign-in returns to, on `https://<host>/app/sign-in/callback`, for every environment as
 * on iOS. The site's `/.well-known/assetlinks.json` verifies the App Link, and the BFF's
 * `CUSTOMER_LOGIN_REDIRECT_URIS` must list that link for the `android` channel.
 */
const val SIGN_IN_CALLBACK_HOST = "alfie-web.labs.mindera.com"

/** The build property that holds the Dev environment's BFF API key. */
private const val DEV_BFF_API_KEY_PROPERTY = "ALFIE_BFF_API_KEY_DEV"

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
        // TODO(ALFMOB-384): Replace with real PreProd BFF URL once confirmed by the BFF team.
        url = "https://api-preprod.alfie.com/graphql",
        buildType = BuildType.BETA
    ),
    Prod(
        // TODO(ALFMOB-384): Replace with real Prod BFF URL once confirmed by the BFF team.
        url = "https://api.alfie.com/graphql",
        buildType = BuildType.RELEASE
    );
}

/**
 * The Dev environment's BFF API key, which never lives in source control. The first of these that sets
 * [DEV_BFF_API_KEY_PROPERTY] to a non-blank value wins: a Gradle property (`-P`, or
 * `~/.gradle/gradle.properties`), an environment variable, the root `local.properties`. Empty when
 * none does: the app then sends no key, which only a BFF started with `AUTH_DISABLED=true` accepts.
 *
 * Only Dev has a key, as on iOS. PreProd and Prod send none until they're real deployed BFFs
 * (ALFMOB-384), so no build needs a key it can't get.
 */
fun Project.devBffApiKey(): String {
    val property = DEV_BFF_API_KEY_PROPERTY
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
    }
    buildConfigField("String", "DevApiKey", javaStringLiteral(project.devBffApiKey()))
}
