plugins {
    id("recanta.java-conventions")
}

dependencies {
    testImplementation(libs.avro)
    testImplementation("tools.jackson.core:jackson-databind")
}
