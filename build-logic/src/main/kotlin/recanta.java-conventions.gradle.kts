plugins {
    `java-library`
    jacoco
}

val libs = versionCatalogs.named("libs")

group = "io.github.muszkarol.recanta"
version = providers.gradleProperty("recantaVersion").getOrElse("0.1.0-SNAPSHOT")

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.findVersion("java").get().requiredVersion)
    }
}

dependencies {
    api(platform(libs.findLibrary("spring-boot-bom").get()))
    api(platform(libs.findLibrary("spring-ai-bom").get()))
    api(platform(libs.findLibrary("testcontainers-bom").get()))
    api(platform(libs.findLibrary("awssdk-bom").get()))
    annotationProcessor(platform(libs.findLibrary("spring-boot-bom").get()))
    compileOnly("org.jspecify:jspecify")
    testCompileOnly("org.jspecify:jspecify")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

dependencies {
    constraints {
        for (alias in listOf("lz4-java", "snappy-java", "guava")) {
            implementation(libs.findLibrary(alias).get()) { because("older versions have known vulnerabilities") }
        }
    }
}

// Libraries that pull Jackson 3.2.x win the version conflict against Boot's 3.1.x; lift them to a patched 3.2.
val jacksonPatched = libs.findVersion("jackson-patched").get().requiredVersion
fun patchOf(version: String) = version.split('.').getOrNull(2)?.toIntOrNull() ?: Int.MAX_VALUE
configurations.configureEach {
    resolutionStrategy.eachDependency {
        val requestedVersion = requested.version.orEmpty()
        if (requested.group == "tools.jackson.core" && requestedVersion.startsWith("3.2.")
            && patchOf(requestedVersion) < patchOf(jacksonPatched)) {
            useVersion(jacksonPatched)
            because("Jackson 3.2.x before $jacksonPatched has known vulnerabilities")
        }
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-parameters", "-Xlint:all,-processing,-serial,-this-escape", "-Werror"))
}

tasks.named<Test>("test") {
    useJUnitPlatform {
        excludeTags("extended")
        if (!providers.gradleProperty("integration").isPresent) {
            excludeTags("integration")
        }
    }
}

// Security, integration and many-case tests: run on demand with ./gradlew extendedTest, never by check or CI.
val extendedTest by tasks.registering(Test::class) {
    description = "Runs the tests tagged extended."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform {
        includeTags("extended")
    }
    shouldRunAfter(tasks.named("test"))
}

// Coverage is opt-in: ./gradlew test extendedTest jacocoTestReport -Pcoverage
val coverage = providers.gradleProperty("coverage").isPresent
jacoco {
    toolVersion = libs.findVersion("jacoco").get().requiredVersion
}
tasks.named<JacocoReport>("jacocoTestReport") {
    executionData.setFrom(fileTree(layout.buildDirectory.dir("jacoco")).include("*.exec"))
    reports {
        html.required = true
        xml.required = true
    }
}

tasks.withType<Test>().configureEach {
    extensions.configure<JacocoTaskExtension> {
        isEnabled = coverage
    }
    jvmArgs("-XX:+EnableDynamicAgentLoading", "-Xshare:off")
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
