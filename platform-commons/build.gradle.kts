plugins {
    id("recanta.java-conventions")
    `java-test-fixtures`
}

dependencies {
    api(project(":contracts"))
    api("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    api("org.springframework.boot:spring-boot-starter-json")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("io.micrometer:micrometer-tracing")
    compileOnly("org.springframework.boot:spring-boot-starter-jdbc")
    compileOnly("org.springframework.boot:spring-boot-starter-security-oauth2-client")
    compileOnly("org.springframework.kafka:spring-kafka")
    compileOnly("software.amazon.awssdk:s3")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")

    testFixturesImplementation("org.springframework.boot:spring-boot-starter-test")
    testFixturesImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testFixturesImplementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server-test")
    testFixturesImplementation("org.yaml:snakeyaml")

    testImplementation("org.springframework:spring-tx")
    testImplementation("org.springframework.boot:spring-boot-starter-validation")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-jdbc")
    testImplementation("org.springframework.kafka:spring-kafka")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-kafka")
    testImplementation("org.flywaydb:flyway-core")
    testImplementation("org.flywaydb:flyway-database-postgresql")
    testImplementation("org.postgresql:postgresql")
}

// ServiceSchemasRowSecurityIT runs the migrations of every service.
tasks.withType<Test>().configureEach {
    inputs.files(fileTree(layout.settingsDirectory.dir("services")) { include("*/src/main/resources/db/migration/**") })
        .withPropertyName("serviceMigrations")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
