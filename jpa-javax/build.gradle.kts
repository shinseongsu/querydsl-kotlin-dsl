// Same code as :jpa, for Spring Boot 2 (javax.persistence). See gradle/javax-copy.gradle.kts.
plugins {
    kotlin("plugin.jpa")
}

extra["javaxSourceModule"] = "jpa"
apply(from = rootProject.file("gradle/javax-copy.gradle.kts"))

val springBoot2Version: String by rootProject.extra

dependencies {
    api(project(":core"))
    compileOnly(platform("org.springframework.boot:spring-boot-dependencies:$springBoot2Version"))
    compileOnly("org.springframework.data:spring-data-jpa")
    compileOnly("javax.persistence:javax.persistence-api")

    testImplementation(platform("org.springframework.boot:spring-boot-dependencies:$springBoot2Version"))
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("io.kotest:kotest-extensions-spring:6.2.7")
    testImplementation(kotlin("reflect"))
    testRuntimeOnly("com.h2database:h2")
}
