package com.elekeza.backend.config

import org.assertj.core.api.Assertions.assertThatCode
import org.junit.jupiter.api.Test
import org.yaml.snakeyaml.Yaml

/**
 * Config-integrity regression guard.
 *
 * Spring Boot loads profile YAML through `OriginTrackedYamlLoader`, whose
 * `OriginTrackingConstructor` extends SnakeYAML's `SafeConstructor`. That
 * constructor rejects duplicate mapping keys, so a duplicated top-level key in
 * any `application-*.yaml` makes the application fail to start on that profile.
 *
 * This was a real release blocker: `application-prod.yaml` contained two `app:`
 * blocks (the second only carrying `security.hsts-enabled`), so the production
 * profile — the one the Render blueprint activates — threw
 * `org.yaml.snakeyaml.constructor.DuplicateKeyException` during
 * `EnvironmentPostProcessor` and never booted. Neither the unit suite (dev/test
 * profile) nor the Docker profile exercised it.
 *
 * Parsing every profile file here means the next appended config block that
 * accidentally repeats a key fails fast in CI instead of at deploy time.
 */
class ApplicationConfigIntegrityTest {

    /** Every config document that can be activated by a profile. */
    private val profileConfigs = listOf(
        "application.yaml",
        "application-dev.yaml",
        "application-prod.yaml",
        "application-docker.yml",
        "application-test.yml",
    )

    @Test
    fun `every application config parses without duplicate keys`() {
        profileConfigs.forEach { name ->
            val path = "src/main/resources/$name"
            val file = java.io.File(path)
            // Run from the backend module directory (Gradle's working dir).
            val text = if (file.exists()) {
                file.readText(Charsets.UTF_8).removePrefix("\uFEFF")
            } else {
                javaClass.classLoader.getResourceAsStream(name)?.readBytes()?.toString(Charsets.UTF_8)
                    ?: error("config $name not found")
            }

            assertThatCode { Yaml().load<Any>(text) }
                .describedAs(
                    "%s must parse without duplicate keys — SnakeYAML throws " +
                        "DuplicateKeyException and the application cannot boot on that profile",
                    name,
                )
                .doesNotThrowAnyException()
        }
    }
}
