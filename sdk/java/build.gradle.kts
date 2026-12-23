plugins {
    `java-library`
    `maven-publish`
}

group = "io.github.muszkarol.recanta"
version = providers.gradleProperty("recantaVersion").getOrElse("0.1.0-SNAPSHOT")
base.archivesName = "recanta-sdk"

val libs = versionCatalogs.named("libs")

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.findVersion("java").get().requiredVersion)
    }
    withSourcesJar()
    withJavadocJar()
}

dependencies {
    api(libs.findLibrary("jackson-databind").get())
    compileOnly(libs.findLibrary("jspecify").get())

    testImplementation(platform(libs.findLibrary("junit-bom").get()))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation(libs.findLibrary("assertj-core").get())
    testCompileOnly(libs.findLibrary("jspecify").get())
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-options", "-Werror"))
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).addBooleanOption("Xdoclint:none", true)
}

tasks.test {
    useJUnitPlatform {
        excludeTags("extended")
    }
}

// Security and many-case tests: run on demand with ./gradlew extendedTest, never in CI.
val extendedTest by tasks.registering(Test::class) {
    description = "Runs the tests tagged extended."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform {
        includeTags("extended")
    }
}

publishing {
    publications {
        create<MavenPublication>("sdk") {
            artifactId = "recanta-sdk"
            from(components["java"])
            pom {
                name = "Recanta SDK"
                description = "Client for agents that use Recanta: knowledge search, answer reporting and revocations"
                url = "https://github.com/MuszKarol/recanta"
                licenses {
                    license {
                        name = "MIT License"
                        url = "https://opensource.org/license/mit"
                    }
                }
                scm {
                    url = "https://github.com/MuszKarol/recanta"
                }
            }
        }
    }
}
