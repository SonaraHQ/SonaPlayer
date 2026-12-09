@file:Suppress("UnstableApiUsage")

import com.vanniktech.maven.publish.MavenPublishBaseExtension

plugins {
    id("de.undercouch.download") version "5.7.0"
    alias(libs.plugins.maven.publish.base) apply false
}

val (gitVersion, release) = versionFromGit()
logger.lifecycle("Version: $gitVersion (release: $release)")

allprojects {
    // JitPack serves the artifacts under this group and its own version, and the POMs have to point at the same
    // coordinates for lavaplayer's dependencies on lava-common and the natives to resolve.
    group = "com.github.SonaraHQ.SonaPlayer"
    version = System.getenv("VERSION").takeIf { System.getenv("JITPACK") == "true" } ?: gitVersion

    repositories {
        mavenLocal()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

subprojects {
    if (project.name == "natives" || project.name == "extensions-project") {
        return@subprojects
    }

    apply<JavaPlugin>()
    apply<MavenPublishPlugin>()

    tasks.named<JavaCompile>("compileJava") {
        options.release = 11
    }

    afterEvaluate {
        plugins.withId(libs.plugins.maven.publish.base.get().pluginId) {
            configure<PublishingExtension> {
                val mavenUsername = findProperty("MAVEN_USERNAME") as String?
                val mavenPassword = findProperty("MAVEN_PASSWORD") as String?
                if (!mavenUsername.isNullOrEmpty() && !mavenPassword.isNullOrEmpty()) {
                    repositories {
                        val snapshots = "https://maven.lavalink.dev/snapshots"
                        val releases = "https://maven.lavalink.dev/releases"

                        maven(if (release) releases else snapshots) {
                            credentials {
                                username = mavenUsername
                                password = mavenPassword
                            }
                        }
                    }
                } else {
                    logger.lifecycle("Not publishing to maven.lavalink.dev because credentials are not set")
                }
            }

            configure<MavenPublishBaseExtension> {
                coordinates(group.toString(), project.the<BasePluginExtension>().archivesName.get(), version.toString())
                val mavenCentralUsername = findProperty("mavenCentralUsername") as String?
                val mavenCentralPassword = findProperty("mavenCentralPassword") as String?
                if (!mavenCentralUsername.isNullOrEmpty() && !mavenCentralPassword.isNullOrEmpty()) {
                    publishToMavenCentral(false)
                    if (release) {
                        signAllPublications()
                    }
                } else {
                    logger.lifecycle("Not publishing to OSSRH due to missing credentials")
                }

                pom {
                    name = "SonaPlayer"
                    description = "A Lavaplayer fork maintained by SonaraHQ, based on the Lavalink fork"
                    url = "https://github.com/SonaraHQ/SonaPlayer"

                    licenses {
                        license {
                            name = "The Apache License, Version 2.0"
                            url = "https://github.com/SonaraHQ/SonaPlayer/blob/main/LICENSE"
                        }
                    }

                    developers {
                        developer {
                            id = "freyacodes"
                            name = "Freya Arbjerg"
                            url = "https://www.arbjerg.dev"
                        }
                    }

                    scm {
                        url = "https://github.com/SonaraHQ/SonaPlayer/"
                        connection = "scm:git:git://github.com/SonaraHQ/SonaPlayer.git"
                        developerConnection = "scm:git:ssh://git@github.com/SonaraHQ/SonaPlayer.git"
                    }
                }
            }
        }
    }
}

fun versionFromGit(): Pair<String, Boolean> {
    val head = providers.exec { commandLine("git", "rev-parse", "HEAD") }.standardOutput.asText.get().trim()
    val headTag = providers.exec { commandLine("git", "tag", "--points-at", "HEAD") }.standardOutput.asText.get()
        .lineSequence()
        .firstOrNull { it.isNotBlank() }

    val clean = System.getenv("CI") != null || providers.exec { commandLine("git", "status", "--porcelain") }.standardOutput.asText.get().isBlank()
    if (!clean) {
        logger.lifecycle("Git state is dirty, version is a snapshot.")
    }

    return if (headTag != null && clean) headTag.trim() to true else "$head-SNAPSHOT" to false
}
