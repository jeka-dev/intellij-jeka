import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.models.ProductRelease

fun properties(key: String) = project.findProperty(key).toString()

plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.14.0"
    id("org.jetbrains.changelog") version "2.5.0"
    id("io.freefair.lombok") version "9.2.0"
}

group = "dev.jeka.ide"
version = properties("pluginVersion")

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)  // IntelliJ 2026.3 (263) platform is compiled for Java 25
    }
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    //implementation(files("C:\\Users\\jerom\\IdeaProjects\\jeka\\dev.jeka.core\\jeka-output\\distrib\\bin\\dev.jeka.jeka-core.jar"))
    implementation(files("/Users/jerome/IdeaProjects/jeka/core/jeka-output/distrib/bin/dev.jeka.jeka-core.jar"))
    // implementation("dev.jeka:jeka-core:0.11.65")
    testImplementation(platform("org.junit:junit-bom:5.12.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("junit:junit:4.13.2")  // needed by the IntelliJ test framework to start tests

    intellijPlatform {
        intellijIdea("263.8311.100")
        bundledPlugin("com.intellij.java")
        bundledPlugin("org.jetbrains.kotlin")
    }

}

intellijPlatform {

    pluginConfiguration {
        ideaVersion {
            sinceBuild = "263"
        }
    }

    pluginVerification {

        ides {
            create(IntelliJPlatformType.IntellijIdea, "263.8311.100")
            recommended()
            select {
                types = listOf(IntelliJPlatformType.IntellijIdea)
                channels = listOf(ProductRelease.Channel.RELEASE)
                sinceBuild = "263"
            }
        }
    }
}

tasks {

    test {
        useJUnitPlatform()
    }

}
