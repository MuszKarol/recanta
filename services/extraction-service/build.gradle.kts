plugins {
    id("recanta.spring-service")
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-kafka")
    implementation("software.amazon.awssdk:s3")
    implementation(libs.tika.core)
    implementation(libs.tika.parsers)
    implementation(libs.tika.langdetect)
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation(testFixtures(project(":platform-commons")))
    testImplementation("org.apache.pdfbox:pdfbox")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.flywaydb:flyway-core")
    testImplementation("org.flywaydb:flyway-database-postgresql")
    testImplementation("org.postgresql:postgresql")
}

// OCR needs Tesseract in the image: CI builds docker/Dockerfile and passes it as extractionBaseImage.
jib {
    from {
        image = providers.gradleProperty("extractionBaseImage").getOrElse("eclipse-temurin:25-jre")
    }
}
