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
        image = "eclipse-temurin:25-jre"
    }
    to {
        image = "ghcr.io/muszkarol/recanta/${project.name}"
        tags = setOf(project.version.toString())
    }
    container {
        user = "1000:1000"
        jvmFlags = listOf("-XX:MaxRAMPercentage=75", "-XX:+UseZGC")
        ports = listOf("8080")
    }
}

tasks.matching { it.name.startsWith("jib") }.configureEach {
    notCompatibleWithConfigurationCache("Jib reads the project model at execution time")
}
