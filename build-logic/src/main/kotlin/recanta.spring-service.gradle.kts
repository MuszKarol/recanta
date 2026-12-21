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

springBoot {
    buildInfo()
}

jib {
    from {
        // no shell or package manager; about 170 MB smaller than eclipse-temurin:25-jre
        image = "gcr.io/distroless/java25-debian13:nonroot"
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
