// Same code as :querydsl, for Spring Boot 2 (javax.persistence) and QueryDSL 5. See gradle/javax-copy.gradle.kts.
plugins {
    kotlin("plugin.jpa")
    kotlin("kapt")
}

extra["javaxSourceModule"] = "querydsl"
// Test sources only: KSP makes Kotlin Q classes (QBook.Companion.book), querydsl-apt makes Java ones (QBook.book).
extra["javaxReplacements"] = mapOf("QBook.Companion.book" to "QBook.book")
apply(from = rootProject.file("gradle/javax-copy.gradle.kts"))

val springBoot2Version: String by rootProject.extra
val querydsl5Version: String by rootProject.extra

dependencies {
    api(project(":core"))
    compileOnly(platform("org.springframework.boot:spring-boot-dependencies:$springBoot2Version"))
    compileOnly("com.querydsl:querydsl-jpa:$querydsl5Version")
    compileOnly("org.springframework.data:spring-data-jpa")

    testImplementation(platform("org.springframework.boot:spring-boot-dependencies:$springBoot2Version"))
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("com.querydsl:querydsl-jpa:$querydsl5Version")
    testImplementation("io.kotest:kotest-extensions-spring:6.2.7")
    testImplementation(kotlin("reflect"))
    kaptTest("com.querydsl:querydsl-apt:$querydsl5Version:jpa")
    kaptTest("javax.persistence:javax.persistence-api:2.2")
    testRuntimeOnly("com.h2database:h2")
}
