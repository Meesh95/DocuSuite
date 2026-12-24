import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val appIdProp = providers.gradleProperty("DOCUSUITE_APP_ID").getOrElse("com.docusuite.app")
val appVersionCode = providers.gradleProperty("DOCUSUITE_VERSION_CODE").getOrElse("1").toInt()
val appVersionName = providers.gradleProperty("DOCUSUITE_VERSION_NAME").getOrElse("0.1.0-alpha")
val compileSdkProp = providers.gradleProperty("DOCUSUITE_COMPILE_SDK").getOrElse("36").toInt()
val targetSdkProp = providers.gradleProperty("DOCUSUITE_TARGET_SDK").getOrElse("36").toInt()
val minSdkProp = providers.gradleProperty("DOCUSUITE_MIN_SDK").getOrElse("26").toInt()

// Load release signing credentials securely from untracked keystore.properties or env vars.
// Never commit real credentials or private keys to Git.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}
val releaseStorePath = System.getenv("DOCUSUITE_KEYSTORE_PATH") ?: keystoreProps.getProperty("DOCUSUITE_KEYSTORE_PATH")
val releaseStorePassword = System.getenv("DOCUSUITE_KEYSTORE_PASSWORD") ?: keystoreProps.getProperty("DOCUSUITE_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("DOCUSUITE_KEY_ALIAS") ?: keystoreProps.getProperty("DOCUSUITE_KEY_ALIAS")
val releaseKeyPassword = System.getenv("DOCUSUITE_KEY_PASSWORD") ?: keystoreProps.getProperty("DOCUSUITE_KEY_PASSWORD")
val hasReleaseSigning = !releaseStorePath.isNullOrBlank() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.docusuite.app"
    compileSdk = compileSdkProp

    defaultConfig {
        applicationId = appIdProp
        minSdk = minSdkProp
        targetSdk = targetSdkProp
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            isDebuggable = true
        }
        create("staging") {
            initWith(getByName("release"))
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            matchingFallbacks += listOf("release")
            isMinifyEnabled = true
            isShrinkResources = true
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
        }
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:error"))
    implementation(project(":core:security"))
    implementation(project(":core:file"))
    implementation(project(":core:design"))
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":conversion:core"))
    implementation(project(":conversion:image"))
    implementation(project(":conversion:pdf"))
    implementation(project(":conversion:text"))
    implementation(project(":conversion:office"))
    implementation(project(":conversion:archive"))
    implementation(project(":feature:home"))
    implementation(project(":feature:tools"))
    implementation(project(":feature:files"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:pdf"))
    implementation(project(":feature:image"))
    implementation(project(":feature:document"))
    implementation(project(":feature:scanner"))
    implementation(project(":feature:utilities"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
