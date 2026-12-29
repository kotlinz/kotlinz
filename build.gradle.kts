plugins {
    kotlin("jvm") version "2.5.0"
    alias(libs.plugins.ksp) apply false
    jacoco
    `maven-publish`
    id("pl.allegro.tech.build.axion-release") version "1.21.5"
    id("org.jetbrains.dokka") version "2.3.1"
    id("com.diffplug.spotless") version "8.12.0"
}

scmVersion {
    tag {
        prefix.set("")
    }
}

group = "com.github.kotlinz"
version = scmVersion.version

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(17)
}

val mavenConsumerDir = ".github/tests/maven-consumer"

spotless {
    format("kotlinWhitespace") {
        target("src/**/*.kt", "*.gradle.kts", "lens-processor*/src/**/*.kt", "lens-processor*/*.gradle.kts", "$mavenConsumerDir/*.kt")
        trimTrailingWhitespace()
        endWithNewline()
    }
}

tasks.compileKotlin {
    compilerOptions.allWarningsAsErrors.set(true)
}

tasks.compileTestKotlin {
    compilerOptions.allWarningsAsErrors.set(true)
    compilerOptions.freeCompilerArgs.add("-Xwarning-level=UNCHECKED_CAST:warning")
}

java {
    withSourcesJar()
}

val ktlint = configurations.create("ktlint") {
    isCanBeConsumed = false
}

dependencies {
    testImplementation(libs.kotest.runner.junit5)
    testImplementation(libs.kotest.assertions.core)
    ktlint("io.github.ktlint.core:ktlint-cli:2.0.0")
}

// ktlint skips hidden directories when expanding globs from the repository root.
val lintMavenConsumer = tasks.register<JavaExec>("lintMavenConsumer") {
    classpath = ktlint
    mainClass.set("io.github.ktlint.core.Main")
    workingDir(mavenConsumerDir)
    args("*.kt")
}

val lintKotlin = tasks.register<JavaExec>("lintKotlin") {
    group = "verification"
    description = "Checks Kotlin source and Gradle scripts with ktlint."
    classpath = ktlint
    mainClass.set("io.github.ktlint.core.Main")
    args("src/**/*.kt", "*.gradle.kts", "lens-processor*/src/**/*.kt", "lens-processor*/*.gradle.kts")
    dependsOn(lintMavenConsumer)
}

jacoco {
    toolVersion = "0.8.16"
}

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = "0.83".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(lintKotlin, tasks.jacocoTestCoverageVerification, ":lens-processor-test:test")
}

val lensProcessorJar = evaluationDependsOn(":lens-processor").tasks.named<Jar>("jar")

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])
            artifact(lensProcessorJar) {
                classifier = "lens-processor"
            }
        }
    }
}

dokka {
    moduleName.set("kotlinz")
    dokkaSourceSets.main {
        includes.from("Module.md")
        sourceLink {
            localDirectory.set(file("src/main/kotlin"))
            remoteUrl("https://github.com/kotlinz/kotlinz/tree/master/src/main/kotlin")
            remoteLineSuffix.set("#L")
        }
    }
}
