plugins {
    kotlin("jvm")
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    compileOnly("com.google.devtools.ksp:symbol-processing-api:2.3.15")
}
