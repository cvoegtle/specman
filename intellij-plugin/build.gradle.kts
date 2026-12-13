import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    id("java")
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

val specmanVersion = providers.gradleProperty("specmanVersion").getOrElse("1.6.0")
val platformVersion = providers.gradleProperty("platformVersion").getOrElse("2026.2")
val localIdePath = providers.gradleProperty("localIdePath").orNull

group = "de.specman"
version = specmanVersion

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

repositories {
    mavenLocal()
    maven {
        name = "specman-local-repo"
        url = uri(rootProject.projectDir.resolve("../local-maven-repository"))
    }
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    implementation("de.specman:specman:$specmanVersion") {
        // Unused in Specman runtime (pulls ~30 MB of JRuby)
        exclude(group = "org.asciidoctor")
        // Replace Specman's old Jackson 2.9.9 with 2.20.1 below (compatible with IntelliJ 2026.2+ Jackson 3 annotations)
        exclude(group = "com.fasterxml.jackson.core")
        // Provided by IntelliJ Platform
        exclude(group = "org.jetbrains", module = "annotations")
    }
    implementation("com.fasterxml.jackson.core:jackson-databind:2.20.1")

    intellijPlatform {
        if (!localIdePath.isNullOrBlank()) {
            local(localIdePath)
        } else {
            intellijIdea(platformVersion)
        }
        pluginVerifier()
        testFramework(TestFrameworkType.Platform)
    }

    testImplementation("junit:junit:4.13.2")
}

intellijPlatform {
    buildSearchableOptions = false

    pluginConfiguration {
        id = "de.specman.editor"
        name = "Specman"
        version = specmanVersion
        description = """
            Full-featured visual editor for Specman (.nsd) structured software specifications
            (structograms / actograms) directly inside IntelliJ-based IDEs.
            Supports change tracking with color-coded change sets, PlantUML (ELK) and Classman
            embedded diagrams, cross-file specman:// links, PDF export, and seamless VFS sync
            with Git, the built-in Text tab, and AI coding agents.
        """.trimIndent()

        vendor {
            name = "Specman"
        }

        ideaVersion {
            sinceBuild = "262"
            untilBuild = provider { null }
        }
    }

    pluginVerification {
        ides {
            if (!localIdePath.isNullOrBlank()) {
                local(localIdePath)
            } else {
                recommended()
            }
        }
    }
}

tasks {
    register<Exec>("installSpecmanCore") {
        description = "Builds and installs the root Specman Maven artifact into the local Maven repository."
        group = "build setup"
        workingDir = rootProject.projectDir.resolve("..")
        val mvnExecutable = providers.gradleProperty("mvnExecutable").getOrElse("mvn")
        commandLine(mvnExecutable, "install", "-DskipTests")
    }

    withType<JavaCompile> {
        options.encoding = "UTF-8"
        options.release.set(25)
    }
}
