plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Pure Kotlin on purpose, like :optics.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    explicitApi()
    compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 }
}

dependencies {
    api(project(":optics"))
    testImplementation(libs.junit)
}
