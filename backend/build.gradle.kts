plugins {
	id("org.springframework.boot") version "3.2.4"
	id("io.spring.dependency-management") version "1.1.4"
	kotlin("jvm") version "1.9.23"
	kotlin("plugin.spring") version "1.9.23"
	kotlin("plugin.jpa") version "1.9.23"
	jacoco
}

group = "com.elekeza"
version = "0.0.1-SNAPSHOT"

java {
	sourceCompatibility = JavaVersion.VERSION_17
	targetCompatibility = JavaVersion.VERSION_17
}

repositories {
	mavenCentral()
}

// Database driver and migration tooling are pinned deliberately, because Spring
// Boot 3.2.4's BOM manages older versions (42.6.2 / 9.22.3) that are not
// certified against PostgreSQL 16. See
// docs/audit/ELEKEZA_JDBC_FLYWAY_UPGRADE.md for the verification behind these.
extra["postgresql.version"] = "42.7.14"
// Flyway 12+ removed FluentConfiguration.cleanOnValidationError, which Spring
// Boot 3.2.4's FlywayAutoConfiguration calls unconditionally, so 11.x is the
// newest line this Boot version can drive. See the audit report.
val flywayVersion = "11.20.3"
extra["flyway.version"] = flywayVersion

dependencies {
	// Spring Boot starters
	implementation("org.springframework.boot:spring-boot-starter-web")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-mail")
	implementation("org.springframework.boot:spring-boot-starter-webflux")

	// JSONB support for Hibernate 6
	implementation("io.hypersistence:hypersistence-utils-hibernate-63:3.7.3")

	// JWT
	implementation("io.jsonwebtoken:jjwt-api:0.12.5")
	runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.5")
	runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.5")

	// Document extraction
	implementation("org.apache.pdfbox:pdfbox:3.0.2")
	implementation("org.apache.poi:poi:5.2.5")
	implementation("org.apache.poi:poi-ooxml:5.2.5")
	implementation("org.apache.poi:poi-scratchpad:5.2.5")

	// CSV import (OpenCSV)
	implementation("com.opencsv:opencsv:5.9")

	// Rate limiting (Bucket4j)
	implementation("com.github.vladimir-bukhtoyarov:bucket4j-core:8.0.1")

	// S3-compatible object storage (Cloudflare R2)
	implementation("software.amazon.awssdk:s3:2.25.60")
	implementation("software.amazon.awssdk:url-connection-client:2.25.60")

	// Kotlin
	implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
	implementation("org.jetbrains.kotlin:kotlin-reflect")
	implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core")
	implementation("org.jetbrains.kotlinx:kotlinx-coroutines-reactor")

	// Logging
	implementation("net.logstash.logback:logstash-logback-encoder:7.4")

	// Databases
	runtimeOnly("org.postgresql:postgresql")
	runtimeOnly("com.h2database:h2")

	// Database migrations (Flyway) — required in production so the schema is
	// built from db/migration instead of Hibernate ddl-auto.
	// Flyway 10+ split per-database support into modules: flyway-core alone no
	// longer recognises PostgreSQL, so the PostgreSQL module must ship with it
	// on exactly the same version.
	implementation("org.flywaydb:flyway-core")
	implementation("org.flywaydb:flyway-database-postgresql:$flywayVersion")

	// Test
	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.springframework.security:spring-security-test")
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
	compilerOptions {
		freeCompilerArgs.add("-Xjsr305=strict")
		jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
	}
}

tasks.withType<Test> {
	useJUnitPlatform()
}

tasks.jacocoTestReport {
	reports {
		xml.required.set(true)
		html.required.set(true)
	}
}

springBoot {
	mainClass.set("com.elekeza.backend.ElekezaApplicationKt")
}
