import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.1.21"
}

group = "dolls"

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
    maxParallelForks = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 4)
    systemProperty("junit.jupiter.execution.parallel.enabled", "true")
    systemProperty("junit.jupiter.execution.parallel.mode.default", "concurrent")
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}

// Desktop tools: contact sheets, icons, sound previews.
val studio by sourceSets.creating {
    kotlin.srcDir("src/studio/kotlin")
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations["studioImplementation"].extendsFrom(configurations.implementation.get())

tasks.register<JavaExec>("studio") {
    classpath = studio.runtimeClasspath
    mainClass.set("dolls.studio.MainKt")
    workingDir = rootDir
    jvmArgs("-Djava.awt.headless=true")
}
