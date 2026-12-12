rootProject.name = "querydsl-kotlin-dsl"

include("core", "jpa", "querydsl", "jpa-javax", "querydsl-javax", "sample")

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}
