package io.kotest.provided

import io.kotest.core.config.AbstractProjectConfig
import io.kotest.extensions.spring.SpringExtension
import io.kotest.extensions.spring.SpringTestLifecycleMode

/** Spring test context per spec, transaction per test (so @DataJpaTest rolls back after each test). */
class ProjectConfig : AbstractProjectConfig() {
    override val extensions = listOf(SpringExtension(SpringTestLifecycleMode.Test))
}
