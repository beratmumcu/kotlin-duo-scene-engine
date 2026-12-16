plugins {
    kotlin("jvm") version "2.2.21"
    `java-library`
    `maven-publish`
}
group = "dev.beratmumcu"
version = "1.0.0"
repositories { mavenCentral() }
dependencies { testImplementation("junit:junit:4.13.2") }
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    withSourcesJar()
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
publishing {
    publications { create<MavenPublication>("library") { from(components["java"]) } }
}
tasks.register<JavaExec>("demo") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("dev.beratmumcu.duo.DemoKt")
}
