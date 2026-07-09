plugins {
    kotlin("jvm") version "2.0.20"
    id("com.github.johnrengelman.shadow") version "8.1.1"
    application
}

group = "com.ivan"
version = "1.0.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.xerial:sqlite-jdbc:3.46.1.0")
    implementation("com.microsoft.onnxruntime:onnxruntime:1.22.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.0")
    implementation("com.google.code.gson:gson:2.10.1")
    testImplementation(kotlin("test"))
}

application {
    mainClass.set("com.ivan.memoryplugin.MainKt")
}

tasks.jar {
    manifest {
        attributes["Main-Class"] = "com.ivan.memoryplugin.MainKt"
    }
}

tasks.shadowJar {
    archiveFileName.set("memory-plugin-fat.jar")
    mergeServiceFiles()
}

tasks.build {
    dependsOn(tasks.shadowJar)
}
