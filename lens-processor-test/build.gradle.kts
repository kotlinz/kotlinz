plugins {
    kotlin("jvm")
    id("com.google.devtools.ksp")
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(17)
    if (providers.gradleProperty("includeInvalidMarkers").isPresent) {
        sourceSets.test { kotlin.srcDir("src/invalid/kotlin") }
    }
}

tasks.compileTestKotlin {
    compilerOptions.allWarningsAsErrors.set(true)
}

dependencies {
    kspTest(project(":lens-processor"))
    testImplementation(project(":"))
    testImplementation(libs.kotest.runner.junit5)
}

tasks.test {
    useJUnitPlatform()
}
