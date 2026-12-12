plugins {
    kotlin("plugin.jpa")
    id("com.google.devtools.ksp")
}

val springBootVersion: String by rootProject.extra
val querydslVersion: String by rootProject.extra

dependencies {
    api(project(":core"))
    compileOnly(platform("org.springframework.boot:spring-boot-dependencies:$springBootVersion"))
    compileOnly("io.github.openfeign.querydsl:querydsl-jpa:$querydslVersion")
    compileOnly("org.springframework.data:spring-data-jpa")
    compileOnly("jakarta.persistence:jakarta.persistence-api")

    testImplementation(platform("org.springframework.boot:spring-boot-dependencies:$springBootVersion"))
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("io.github.openfeign.querydsl:querydsl-jpa:$querydslVersion")
    testImplementation(kotlin("test"))
    testImplementation(kotlin("reflect"))
    kspTest("io.github.openfeign.querydsl:querydsl-ksp-codegen:$querydslVersion")
    testRuntimeOnly("com.h2database:h2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
