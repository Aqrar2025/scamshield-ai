plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

// The rule file and the trained model come from /shared, the same files the backend reads.
val sharedDir = rootProject.file("../shared")
sourceSets {
    main { resources.srcDir(sharedDir); resources.srcDir(sharedDir.resolve("mmbert")); resources.include("pieces.txt", "detection.json", "model.json", "practice.json", "guide.json") }
    test { resources.srcDir(sharedDir); resources.srcDir(sharedDir.resolve("mmbert")); resources.include("parity.json", "piece_cases.json") }
}
dependencies {
    api(libs.kotlinx.serialization.json)
    implementation(libs.libphonenumber)
    testImplementation(libs.junit)
}
