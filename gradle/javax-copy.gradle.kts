// Applied by the *-javax modules. They have no sources of their own: they compile the sources of the
// jakarta module named by `javaxSourceModule`, with `jakarta.persistence` replaced by `javax.persistence`.
// Extra text replacements (only where Spring Boot 2 / QueryDSL 5 differ) come from `javaxReplacements`.

val sourceModule = rootProject.project(":${extra["javaxSourceModule"]}")
@Suppress("UNCHECKED_CAST")
val replacements = mapOf("jakarta.persistence" to "javax.persistence") +
    (extra.properties["javaxReplacements"] as Map<String, String>? ?: emptyMap())

for (set in listOf("main", "test")) {
    val target = layout.buildDirectory.dir("javax-src/$set")
    val copy = tasks.register<Sync>("copyJavax${set.replaceFirstChar(Char::uppercase)}Sources") {
        from(sourceModule.file("src/$set"))
        into(target)
        filter { line -> replacements.entries.fold(line) { acc, (from, to) -> acc.replace(from, to) } }
    }
    the<SourceSetContainer>().named(set) {
        java.srcDir(copy.map { target.get().dir("kotlin") })
        resources.srcDir(copy.map { target.get().dir("resources") })
    }
}
