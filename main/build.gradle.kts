import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavadocJar

plugins {
    `java-library`
    groovy
    alias(libs.plugins.maven.publish.base)
}

base {
    archivesName = "lavaplayer"
}

dependencies {
    api(projects.common)
    implementation(projects.nativesPublish)
    implementation(libs.rhino.engine)
    implementation(libs.slf4j)

    api(libs.httpclient)
    implementation(libs.commons.io)

    api(libs.jackson.core)
    api(libs.jackson.databind)

    implementation(libs.jsoup)
    implementation(libs.base64)
    implementation(libs.json)

    implementation(libs.intellij.annotations)

    testImplementation(libs.groovy)
    testImplementation(libs.spock.core)
    testImplementation(libs.logback.classic)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks {
    test {
        useJUnitPlatform()
    }

    val updateVersion = register("updateVersion") {
        val output = layout.buildDirectory.file("resources/main/com/sedmelluq/discord/lavaplayer/tools/version.txt")
        inputs.property("version", version)
        outputs.file(output)

        doLast {
            output.get().asFile.writeText(version.toString())
        }
    }

    classes {
        dependsOn(updateVersion)
    }
}

mavenPublishing {
    configure(JavaLibrary(JavadocJar.Javadoc()))
}
