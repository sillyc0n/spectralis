plugins {
    alias(libs.plugins.kotlin.jvm)
}

// Pure Kotlin on purpose: no Android, UI, puzzle or lesson code may be reachable from here.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    explicitApi()
    compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 }
}

dependencies {
    testImplementation(libs.junit)
}
