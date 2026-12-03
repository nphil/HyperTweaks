plugins {
    id("java-library")
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

// The Android modules consume this library through D8, so keep the bytecode at Java 17.
tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

dependencies {
    implementation(libs.gson)
    // The hooked process parses the stored bundle with the framework's own org.json (no Gson start-up cost there).
    compileOnly("org.json:json:20240303")
    testImplementation("org.json:json:20240303")
    testImplementation(libs.junit)
}

tasks.test {
    useJUnit()
    testLogging {
        events("failed", "passed", "skipped")
        showStandardStreams = false
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
