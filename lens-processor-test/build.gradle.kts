plugins {
    kotlin("jvm")
    id("com.google.devtools.ksp")
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    kspTest(project(":lens-processor"))
    testImplementation(rootProject)
    testImplementation("io.kotest:kotest-runner-junit5:6.2.7")
}

tasks.test {
    useJUnitPlatform()
}
