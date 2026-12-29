plugins {
    java
    id("com.gradleup.shadow") version "9.6.1"
}

group = "net.mx1d"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") {
        name = "papermc"
    }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.4.1.build.94-beta")
    implementation("com.zaxxer:HikariCP:7.1.0") {
        exclude("org.slf4j")
    }

    testImplementation("io.papermc.paper:paper-api:26.3.build.272-stable")
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v26.3:4.134.1")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("com.mysql:mysql-connector-j:9.2.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks.jar {
    enabled = false
}

tasks.shadowJar {
    archiveClassifier.set("")
    relocate("com.zaxxer.hikari", "net.mx1d.treasurehunt.libs.hikari")
    exclude("META-INF/maven/**", "META-INF/versions/**")
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.compileJava {
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
}

tasks.processResources {
    val props = mapOf("version" to version)
    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("paper-plugin.yml") {
        expand(props)
    }
}
