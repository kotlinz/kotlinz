plugins {
    kotlin("jvm")
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(17)
}

tasks.compileKotlin {
    compilerOptions.allWarningsAsErrors.set(true)
}

dependencies {
    compileOnly(libs.ksp.api)
}
