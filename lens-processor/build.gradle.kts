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
    compileOnly("com.google.devtools.ksp:symbol-processing-api:2.3.15")
}
