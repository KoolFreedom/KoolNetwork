plugins {
    id("java")
    id("com.gradleup.shadow") version "9.3.1"
}

group = "eu.koolfreedom"
version = "1.0"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("com.velocitypowered:velocity-api:4.2.1-SNAPSHOT")
    annotationProcessor("com.velocitypowered:velocity-api:4.2.1-SNAPSHOT")
    implementation("org.yaml:snakeyaml:2.2")
}

tasks {
    shadowJar {
        archiveFileName.set("KoolNetwork-${project.version}.jar")
        relocate("org.yaml.snakeyaml", "eu.koolfreedom.network.libs.snakeyaml")
    }

    build {
        dependsOn(shadowJar)
    }
}