import org.cyclonedx.gradle.BaseCyclonedxTask

plugins {
    id("recanta.java-conventions")
    id("org.springframework.boot")
    id("com.google.cloud.tools.jib")
    id("org.cyclonedx.bom")
}

dependencies {
    implementation(project(":platform-commons"))
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("io.micrometer:micrometer-tracing-bridge-otel")
    implementation("io.micrometer:micrometer-registry-prometheus")
}

// The same commit always gives the same jar and image: no build time, no random SBOM id.
springBoot {
    buildInfo {
        excludes = setOf("time")
    }
}

tasks.withType<BaseCyclonedxTask>().configureEach {
    includeBomSerialNumber = false
    doLast {
        val bom = (this as BaseCyclonedxTask).jsonOutput.get().asFile
        if (bom.exists()) {
            bom.writeText(bom.readText().replace(Regex("\\s*\"timestamp\"\\s*:\\s*\"[^\"]*\","), ""))
        }
    }
}

val javaBase = providers.fileContents(isolated.rootProject.projectDirectory.file("deploy/java-base/Dockerfile"))
    .asText.map { it.lineSequence().first { line -> line.startsWith("FROM ") }.removePrefix("FROM ").trim() }

jib {
    from {
        // no shell or package manager; about 170 MB smaller than eclipse-temurin:25-jre
        setImage(javaBase)
    }
    to {
        image = "ghcr.io/muszkarol/recanta/${project.name}"
        tags = setOf(project.version.toString())
    }
    container {
        user = "1000:1000"
        // ZGC at 75% outgrew a 768 MiB limit under load; G1 at 60% idles at about 280 MiB and returns memory
        jvmFlags = listOf(
            "-XX:+UseG1GC",
            "-XX:MaxRAMPercentage=60",
            "-XX:G1PeriodicGCInterval=30000",
            "-XX:+ExitOnOutOfMemoryError",
        )
        ports = listOf("8080")
    }
}

tasks.matching { it.name.startsWith("jib") }.configureEach {
    notCompatibleWithConfigurationCache("Jib reads the project model at execution time")
}
