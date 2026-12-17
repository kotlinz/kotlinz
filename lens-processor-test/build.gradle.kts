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

tasks.compileTestKotlin {
    compilerOptions.allWarningsAsErrors.set(true)
}

dependencies {
    kspTest(project(":lens-processor"))
    testImplementation(project(":"))
    testImplementation("io.kotest:kotest-runner-junit5:6.2.7")
}

tasks.test {
    useJUnitPlatform()
}
