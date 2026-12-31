import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
    alias(libs.plugins.ktlint)
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

// Gradle 9.1.0 bundles embedded Kotlin 2.2.0, which caps bytecode target at JVM 24.
// Main backend sources compile separately with Kotlin 2.4.21 targeting JDK 25.
tasks.withType<JavaCompile>().configureEach {
    options.release.set(24)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_24)
    }
}

repositories {
    mavenCentral()
}

// Versions come from ../gradle/libs.versions.toml (without importing Spring Boot BOM,
// because Boot 4.2.1 pins Kotlin 2.4.21 stdlib which embedded Kotlin 2.2.0 cannot read).
dependencies {
    implementation(libs.jooqCodegen)
    implementation(libs.flywayCore)
    implementation(libs.flywayDatabasePostgresqlCodegen)
    implementation(libs.postgresqlDriverCodegen)
    implementation(libs.testcontainersPostgresqlCodegen)
}

// The backend always resolves this JAR before running its tasks.
tasks.named("jar") {
    dependsOn(tasks.named("ktlintCheck"))
}
