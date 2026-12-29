import com.vibewallet.build.GenerateJooqFromFlywayTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.kotlinSpring)
    alias(libs.plugins.springBoot)
    alias(libs.plugins.ktlint)
}

group = "com.vibewallet"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)
        freeCompilerArgs.addAll(
            "-Xjsr305=strict",
        )
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(platform(libs.springBootBom))
    implementation(platform(libs.springModulithBom))

    implementation(libs.springBootStarterWebmvc)
    implementation(libs.springBootStarterActuator)
    implementation(libs.springBootStarterValidation)
    implementation(libs.springBootStarterJooq)
    implementation(libs.springBootStarterFlyway)
    implementation(libs.springModulithStarterCore)
    implementation(libs.springdocOpenapiWebmvcUi)
    implementation(libs.flywayDatabasePostgresql)
    implementation(libs.kotlinReflect)
    implementation(libs.jacksonModuleKotlin)

    runtimeOnly(libs.postgresqlDriver)

    testImplementation(platform(libs.springBootBom))
    testImplementation(platform(libs.springModulithBom))
    testImplementation(libs.springBootStarterTest)
    testImplementation(libs.springBootStarterWebmvcTest)
    testImplementation(libs.springBootTestcontainers)
    testImplementation(libs.springModulithStarterTest)
    testImplementation(libs.testcontainersJunitJupiter)
    testImplementation(libs.testcontainersPostgresql)
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

val generateJooq by tasks.registering(GenerateJooqFromFlywayTask::class) {
    group = "code generation"
    description = "Generates type-safe jOOQ DSL classes from Flyway migrations using PostgreSQL 18"
    migrationsDir.set(layout.projectDirectory.dir("src/main/resources/db/migration"))
    dockerImage.set("postgres:18-alpine")
    schemas.set(
        listOf(
            "identity",
            "owners",
            "kyc",
            "wallets",
            "ledger",
            "pricing",
            "operations",
            "settlement",
            "bank_stub",
            "audit",
        ),
    )
    targetPackage.set("vibewallet.jooq")
    outputDir.set(layout.buildDirectory.dir("generated/sources/jooq/main"))
}

sourceSets {
    main {
        kotlin.srcDir(generateJooq.flatMap { it.outputDir })
    }
}

ktlint {
    outputToConsole.set(true)
    ignoreFailures.set(false)
    filter {
        exclude { element ->
            element.file.path
                .replace('\\', '/')
                .contains("/generated/")
        }
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}
