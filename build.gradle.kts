import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

plugins {
    kotlin("jvm") version "2.2.21" apply false
    kotlin("kapt") version "2.2.21" apply false
    kotlin("plugin.jpa") version "2.2.21" apply false
    kotlin("plugin.spring") version "2.2.21" apply false
    id("com.google.devtools.ksp") version "2.3.15" apply false
    id("org.springframework.boot") version "3.5.16" apply false
    id("com.vanniktech.maven.publish") version "0.37.0" apply false
}

// Versions the library is built and tested against.
// jakarta modules: Spring Boot 3.5 (Spring Data JPA 3.5, Hibernate 6.6) + QueryDSL OpenFeign 7.8
// javax modules:   Spring Boot 2.7 (Spring Data JPA 2.7, Hibernate 5.6) + QueryDSL 5.1
extra["springBootVersion"] = "3.5.16"
extra["querydslVersion"] = "7.8"
extra["springBoot2Version"] = "2.7.18"
extra["querydsl5Version"] = "5.1.0"

val kotestVersion = "6.2.7"

// Modules that must run on Spring Boot 2 (Java 8) as well. Everything else targets Java 17.
val java8Modules = setOf("core", "jpa-javax", "querydsl-javax")

// Published modules and their artifactIds. group and version come from gradle.properties
// (a release passes -Pversion=x.y.z).
val publishedArtifacts = mapOf(
    "core" to "querydsl-kotlin-dsl-core",
    "querydsl" to "querydsl-kotlin-dsl",
    "querydsl-javax" to "querydsl-kotlin-dsl-javax",
    "jpa" to "querydsl-kotlin-dsl-jpa",
    "jpa-javax" to "querydsl-kotlin-dsl-jpa-javax",
)

subprojects {
    apply(plugin = "org.jetbrains.kotlin.jvm")

    extensions.configure<KotlinJvmProjectExtension> {
        jvmToolchain(17)
        compilerOptions {
            freeCompilerArgs.add("-Xjsr305=strict")
        }
    }
    // Only the published code needs Java 8. Tests run on JDK 17 (Kotest itself is built for Java 11).
    if (name in java8Modules) {
        tasks.named<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>("compileKotlin") {
            compilerOptions.jvmTarget.set(JvmTarget.JVM_1_8)
        }
        tasks.named<JavaCompile>("compileJava") {
            options.release.set(8)
        }
    }

    dependencies {
        "testImplementation"("io.kotest:kotest-runner-junit5:$kotestVersion")
        "testImplementation"("io.kotest:kotest-assertions-core:$kotestVersion")
    }

    tasks.withType<Test> {
        useJUnitPlatform()
        testLogging {
            events("passed", "failed", "skipped")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }
}

configure(subprojects.filter { it.name in publishedArtifacts }) {
    apply(plugin = "com.vanniktech.maven.publish")

    extensions.configure<com.vanniktech.maven.publish.MavenPublishBaseExtension> {
        coordinates(group.toString(), publishedArtifacts.getValue(name), version.toString())
        publishToMavenCentral(automaticRelease = true)
        if (providers.gradleProperty("signingInMemoryKey").isPresent) signAllPublications()

        pom {
            name.set(publishedArtifacts.getValue(project.name))
            description.set("Write QueryDSL queries with a Kotlin DSL, without Q-classes.")
            url.set("https://github.com/shinseongsu/querydsl-kotlin-dsl")
            inceptionYear.set("2026")
            licenses {
                license {
                    name.set("The Apache License, Version 2.0")
                    url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                    distribution.set("repo")
                }
            }
            developers {
                developer {
                    id.set("shinseongsu")
                    name.set("shinseongsu")
                    url.set("https://github.com/shinseongsu")
                }
            }
            scm {
                url.set("https://github.com/shinseongsu/querydsl-kotlin-dsl")
                connection.set("scm:git:git://github.com/shinseongsu/querydsl-kotlin-dsl.git")
                developerConnection.set("scm:git:ssh://git@github.com/shinseongsu/querydsl-kotlin-dsl.git")
            }
        }
    }
}
