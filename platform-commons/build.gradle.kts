plugins {
    id("recanta.java-conventions")
}

dependencies {
    api("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    api("org.springframework.boot:spring-boot-starter-json")
    api(project(":contracts"))
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("io.micrometer:micrometer-tracing")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")
}
