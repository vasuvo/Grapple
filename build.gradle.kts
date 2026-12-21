plugins {
    java
    // Adds `./gradlew runServer`: downloads Paper and boots a local test server with this plugin installed.
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

group = "io.terslenk"
version = "1.3.0-fishing.1"

// Oldest Minecraft version we compile against. Compiling against the oldest supported API keeps
// us from accidentally calling methods that don't exist on older servers.
val paperApiVersion = "1.21.4-R0.1-SNAPSHOT"
// Version booted by `./gradlew runServer` for manual testing (the primary target server version).
val testServerVersion = "26.3"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")

    // Unit tests run the pure-math classes (physics, rope curve) against real Bukkit Vector types.
    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        // Paper 1.21.4 requires Java 21. Targeting 21 keeps the jar loadable on every supported
        // server, regardless of which (newer) JDK runs the build.
        options.release.set(21)
        options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial", "-parameters"))
    }

    processResources {
        // Injects the Gradle version into plugin.yml so there is a single source of truth.
        val props = mapOf("version" to project.version)
        inputs.properties(props)
        filteringCharset = "UTF-8"
        filesMatching("plugin.yml") { expand(props) }
    }

    jar {
        archiveBaseName.set("Grapple")
        from("LICENSE")
    }

    test {
        useJUnitPlatform()
    }

    runServer {
        minecraftVersion(testServerVersion)
    }
}

// --- Compatibility check against the newest supported API ------------------------------------
// The jar is built against the oldest API (see paperApiVersion) so it loads everywhere, but that
// can't catch methods that newer versions removed. This task compiles the same sources against
// the newest API too, failing the build on removals and reporting deprecations.
val compatApiVersion = "26.3.build.255-stable"
val compatApi = configurations.create("compatApi")
dependencies { compatApi("io.papermc.paper:paper-api:$compatApiVersion") }

val compileCompat = tasks.register<JavaCompile>("compileCompat") {
    description = "Compiles the plugin against Paper API $compatApiVersion to catch API removals."
    group = "verification"
    source = sourceSets.main.get().java
    classpath = compatApi
    destinationDirectory.set(layout.buildDirectory.dir("compat-classes"))
    options.encoding = "UTF-8"
    options.release.set(25) // 26.x API jars are Java 25 class files
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial,-classfile"))
}
tasks.check { dependsOn(compileCompat) }
