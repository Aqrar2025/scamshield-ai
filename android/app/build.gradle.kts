plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Signing material is only ever read from the environment (CI secrets or your own shell).
val storePath: String? = System.getenv("SCAMSHIELD_KEYSTORE")
// From the Firebase console. It is not in the repository; the build works without it, only with no push messages.
val firebase = file("google-services.json").exists()
if (firebase) apply(plugin = "com.google.gms.google-services")

android {
    namespace = "com.scamshield.ai"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.scamshield.ai"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = "3.8.0"
        // For the file on the website: phones use ARM chips, and the x86 parts are only for emulators. Without them the download is half the size.
        if (System.getenv("PHONES_ONLY") == "1") ndk { abiFilters += setOf("arm64-v8a", "armeabi-v7a") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The ScamShield server on Neon (docs/NEON.md). Not a secret: it needs no key. SCAMSHIELD_API_URL builds the app for another one.
        buildConfigField("String", "DEFAULT_API_URL", "\"${System.getenv("SCAMSHIELD_API_URL") ?: "https://br-raspy-dream-bro1ttlu-api.compute.c-6.ap-southeast-1.aws.neon.tech/"}\"")
        // Shown in the terms and the privacy policy. Set it before any public release, e.g. SCAMSHIELD_CONTACT="Name, name@example.my".
        buildConfigField("String", "CONTACT", "\"${System.getenv("SCAMSHIELD_CONTACT")?.replace("\"", "'") ?: ""}\"")
        buildConfigField("boolean", "PUSH", "$firebase")
        // The website. It takes the answers to "Was this right?", people sign in on it, and its download page is the only page an update notice can open.
        val site = System.getenv("SCAMSHIELD_SITE_URL") ?: "https://scamshield-ai-seven-sable.vercel.app/"
        buildConfigField("String", "SITE_URL", "\"$site\"")
        buildConfigField("String", "RELEASE_URL", "\"${site}download\"")
    }
    signingConfigs {
        if (storePath != null) create("release") {
            storeFile = file(storePath)
            storePassword = System.getenv("SCAMSHIELD_STORE_PASSWORD")
            keyAlias = System.getenv("SCAMSHIELD_KEY_ALIAS")
            keyPassword = System.getenv("SCAMSHIELD_KEY_PASSWORD")
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug"; versionNameSuffix = "-debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { localeFilters += listOf("en", "ms") }
    packaging {
        resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES")
        // The larger model runs on 64-bit phones only (Strong.kt), so its engine is left out for the others. Compressed, all of them make the download less than half the size.
        jniLibs { useLegacyPackaging = true; excludes += setOf("lib/armeabi-v7a/libonnxruntime*.so", "lib/x86/libonnxruntime*.so") }
    }
    // The engine tests also run on a device, because Android uses a different regular expression engine from the JVM.
    sourceSets.getByName("androidTest") { java.srcDir("../engine/src/test/kotlin"); resources.srcDirs("../../shared", "../../shared/mmbert") }
    testOptions { unitTests.isReturnDefaultValues = true; animationsDisabled = true }
    lint { warningsAsErrors = false; abortOnError = true; disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable") }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":engine"))
    implementation(libs.androidx.core); implementation(libs.androidx.appcompat); implementation(libs.androidx.splash); implementation(libs.androidx.browser); implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom)); implementation(libs.compose.ui); implementation(libs.compose.material3); implementation(libs.compose.icons); implementation(libs.compose.tooling.preview)
    debugImplementation(libs.compose.tooling); debugImplementation(libs.compose.test.manifest)
    implementation(libs.lifecycle.compose); implementation(libs.lifecycle.viewmodel); implementation(libs.navigation.compose)
    implementation(libs.room.runtime); implementation(libs.room.ktx); ksp(libs.room.compiler)
    implementation(libs.datastore); implementation(libs.work.runtime)
    implementation(libs.hilt.android); ksp(libs.hilt.compiler); implementation(libs.hiltx.navigation); implementation(libs.hiltx.work); ksp(libs.hiltx.compiler)
    implementation(libs.camera.core); implementation(libs.camera.camera2); implementation(libs.camera.lifecycle); implementation(libs.camera.view)
    implementation(platform(libs.firebase.bom)); implementation(libs.firebase.messaging)
    implementation(libs.onnxruntime)
    implementation(libs.mlkit.barcode); implementation(libs.mlkit.text); implementation(libs.biometric)
    implementation(libs.credentials); implementation(libs.credentials.play); implementation(libs.googleid)
    // Stripe's own card form, so that card numbers never pass through our code
    implementation(libs.stripe)
    implementation(libs.retrofit); implementation(libs.retrofit.serialization); implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json); implementation(libs.kotlinx.coroutines.android); implementation(libs.kotlinx.coroutines.play)

    testImplementation(libs.junit); testImplementation(libs.kotlinx.coroutines.test); testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(platform(libs.compose.bom)); androidTestImplementation(libs.compose.test.junit); androidTestImplementation(libs.androidx.test.ext)
    androidTestImplementation(libs.androidx.test.runner); androidTestImplementation(libs.androidx.test.rules); androidTestImplementation(libs.espresso)
    androidTestImplementation(libs.navigation.testing); androidTestImplementation(libs.kotlinx.coroutines.test); androidTestImplementation(libs.okhttp.mockwebserver)
}
