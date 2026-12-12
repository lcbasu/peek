import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

// Config comes from the environment (CI) or the gitignored local.properties (local). Nothing here
// is a secret except the optional debug-only CoinGecko key, which a release build never embeds.
val localProperties =
    Properties().apply {
        providers
            .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
            .asText.orNull
            ?.let { load(it.reader()) }
    }

fun setting(
    env: String,
    property: String,
): String =
    providers.environmentVariable(env).orNull?.takeIf { it.isNotBlank() }
        ?: localProperties.getProperty(property)?.trim().orEmpty()

/** A Java string literal for buildConfigField. */
fun literal(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

// The Cloudflare Worker that holds the CoinGecko key (worker/). Release builds must use it.
val workerUrl = setting("PEEK_WORKER_URL", "peek.workerUrl")

// Solana JSON-RPC for account kind, holdings and the Genesis Token check. Defaults to the Worker's
// /rpc route when a Worker is set, else the public mainnet endpoint.
val rpcUrl =
    setting("PEEK_RPC_URL", "peek.rpcUrl").ifBlank {
        if (workerUrl.isNotBlank()) workerUrl.trimEnd('/') + "/rpc" else "https://api.mainnet-beta.solana.com"
    }

// Debug only: call CoinGecko directly with your own key instead of a Worker.
val demoKey = setting("COINGECKO_DEMO_KEY", "coingecko.demoKey")
val proKey = setting("COINGECKO_PRO_KEY", "coingecko.proKey")

data class DataSource(
    val baseUrl: String,
    val keyHeader: String,
    val key: String,
)

val debugSource =
    when {
        workerUrl.isNotBlank() -> DataSource(workerUrl, "", "")
        proKey.isNotBlank() -> DataSource("https://pro-api.coingecko.com/api/v3", "x-cg-pro-api-key", proKey)
        demoKey.isNotBlank() -> DataSource("https://api.coingecko.com/api/v3", "x-cg-demo-api-key", demoKey)
        else -> DataSource("", "", "")
    }

val keystoreProperties =
    Properties().apply {
        providers
            .fileContents(rootProject.layout.projectDirectory.file("keystore.properties"))
            .asText.orNull
            ?.let { load(it.reader()) }
    }
val releaseSigningReady = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !keystoreProperties.getProperty(it).isNullOrBlank() }

android {
    namespace = "io.github.lcbasu.peek"
    // 37, as the Solana Mobile template sets it (its AndroidX lines need it). targetSdk stays at 36.
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.lcbasu.peek"
        // Android 10: the floor the landing page promises.
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "RPC_URL", literal(rpcUrl))
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_BASE_URL", literal(debugSource.baseUrl))
            buildConfigField("String", "API_KEY_HEADER", literal(debugSource.keyHeader))
            buildConfigField("String", "API_KEY", literal(debugSource.key))
        }
        release {
            // The key lives only in the Worker: a release APK never carries one.
            buildConfigField("String", "API_BASE_URL", literal(workerUrl))
            buildConfigField("String", "API_KEY_HEADER", literal(""))
            buildConfigField("String", "API_KEY", literal(""))
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// A release without a Worker URL would ship an app that cannot fetch anything: fail fast and say why.
val checkReleaseConfig =
    tasks.register("checkReleaseConfig") {
        val worker = workerUrl
        doLast {
            if (worker.isBlank()) {
                throw GradleException(
                    "Release needs the Worker URL: set PEEK_WORKER_URL or peek.workerUrl in local.properties " +
                        "(see README, Run it yourself).",
                )
            }
        }
    }
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkReleaseConfig) }

ktlint {
    version.set(libs.versions.ktlint)
    android.set(true)
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.seeker.connect)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.okhttp.mockwebserver)
}
