import com.mindera.alfie.buildconvention.AppConfig
import com.mindera.alfie.buildconvention.SIGN_IN_CALLBACK_HOST

plugins {
    alias(buildConvention.plugins.feature)
}

android {
    namespace = AppConfig.applicationId + ".feature.account"

    defaultConfig {
        manifestPlaceholders["sign_in_callback_host"] = SIGN_IN_CALLBACK_HOST
    }

    // The App Link tests read the merged manifest.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}
