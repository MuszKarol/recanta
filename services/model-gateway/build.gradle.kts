plugins {
    id("recanta.spring-service")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-restclient")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation(libs.archunit.junit5)
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server-test")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation(testFixtures(project(":platform-commons")))
}

// RepositoryModelAccessTest checks the deployment files and the dependencies of every service.
tasks.withType<Test>().configureEach {
    inputs.files(
        fileTree(layout.settingsDirectory.dir("deploy")) { include("services/*.yaml", "environments/**", "compose/compose.yaml") },
        fileTree(layout.settingsDirectory.dir("services")) { include("*/build.gradle.kts") },
    )
        .withPropertyName("repositoryFiles")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
