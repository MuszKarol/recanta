plugins {
    `java-library`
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

tasks.withType<Test>().configureEach {
    jvmArgs("-XX:+EnableDynamicAgentLoading", "-Xshare:off")
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
