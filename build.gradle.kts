plugins {
    kotlin("jvm") version "2.2.21" apply false
    kotlin("plugin.jpa") version "2.2.21" apply false
    id("com.google.devtools.ksp") version "2.3.15" apply false
}

// Versions the library is built and tested against.
// Spring Boot 3.5 = Spring Data JPA 3.5 + Hibernate 6.6, the most common line in production today.
extra["springBootVersion"] = "3.5.16"
extra["querydslVersion"] = "7.8"

subprojects {
    group = "io.github.querydslkotlindsl"
    version = "0.1.0-SNAPSHOT"

    apply(plugin = "org.jetbrains.kotlin.jvm")

    extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension> {
        jvmToolchain(17)
        compilerOptions {
            freeCompilerArgs.add("-Xjsr305=strict")
        }
    }

    tasks.withType<Test> {
        useJUnitPlatform()
        testLogging {
            events("passed", "failed", "skipped")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}
