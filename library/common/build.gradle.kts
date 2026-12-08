plugins {
    alias(libs.plugins.android.library)
}

val statusBarFollowBuildAvailable = providers.gradleProperty("statusBarFollow").map(String::toBoolean).getOrElse(false)
val statusBarFollowServerBuildAvailable = providers.gradleProperty("statusBarFollowServer").map(String::toBoolean).getOrElse(false)

android {
    namespace = "com.sevtinge.hyperceiler.common"
    compileSdk = 37

    defaultConfig {
        minSdk = 35

        buildConfigField("String", "APP_MODULE_ID", "\"net.nateshome.hypertweaks\"")
        buildConfigField("boolean", "STATUS_BAR_FOLLOW_AVAILABLE", "true")
        buildConfigField("boolean", "STATUS_BAR_FOLLOW_SERVER_AVAILABLE", "true")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "STATUS_BAR_FOLLOW_AVAILABLE", "true")
            buildConfigField("boolean", "STATUS_BAR_FOLLOW_SERVER_AVAILABLE", statusBarFollowServerBuildAvailable.toString())
        }
        release {
            buildConfigField("boolean", "STATUS_BAR_FOLLOW_AVAILABLE", statusBarFollowBuildAvailable.toString())
            buildConfigField("boolean", "STATUS_BAR_FOLLOW_SERVER_AVAILABLE", statusBarFollowServerBuildAvailable.toString())
        }
        create("beta") {
            buildConfigField("boolean", "STATUS_BAR_FOLLOW_AVAILABLE", statusBarFollowBuildAvailable.toString())
            buildConfigField("boolean", "STATUS_BAR_FOLLOW_SERVER_AVAILABLE", statusBarFollowServerBuildAvailable.toString())
        }
        create("canary") {
            buildConfigField("boolean", "STATUS_BAR_FOLLOW_AVAILABLE", statusBarFollowBuildAvailable.toString())
            buildConfigField("boolean", "STATUS_BAR_FOLLOW_SERVER_AVAILABLE", statusBarFollowServerBuildAvailable.toString())
        }
    }
    lint {
        toolchain {
            languageVersion = JavaLanguageVersion.of(25)
        }
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

dependencies {
    // HYPERTWEAKS: Material 3 Expressive UI on stock AndroidX. Only the Miuix helpers that are not UI stay (core/theme).
    api(libs.material)
    // HYPERTWEAKS: ActivityEmbeddingController (is this activity a pane of Xiaomi Settings?)
    implementation(libs.androidx.window)
    api(libs.appcompat)
    api(libs.preference)
    api(libs.recyclerview)
    api(libs.fragment)
    api(libs.viewpager2)
    api(libs.swiperefreshlayout)
    api(libs.coordinatorlayout)
    api(libs.constraintlayout)
    api(libs.miuix.core)
    api(libs.miuix.theme)
    // libxposed API 102
    compileOnlyApi(libs.libxposed.api)
}
