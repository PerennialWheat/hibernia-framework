// NEOFORGE PORT of HiberniaFramework: a Java 21 library compiled against
// NeoForge 21.1.x (Minecraft 1.21.1) instead of Paper. Upstream Paper-only
// packages (usher/curator/upgrade/PAPI/OfflinePlayer resolver) stay in the tree
// but are excluded from the NeoForge compilation until they are ported.
plugins {
    `java-library`
    id("net.neoforged.moddev") version "2.0.147"
}

group = "io.paradaux"
version = providers.gradleProperty("version")
    .orElse("1.5.0-neoforge-SNAPSHOT")
    .get()

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
    withSourcesJar()
}

tasks.withType<Jar>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

repositories {
    mavenCentral()
}

neoForge {
    version = "21.1.268"
}

dependencies {
    // DI — api, because the public surface exposes Guice types.
    api("com.google.inject:guice:7.0.0")

    // Adventure text types stay part of the framework's public Message API;
    // the NeoForge platform layer converts them to Minecraft Components.
    api("net.kyori:adventure-api:4.26.1")
    api("net.kyori:adventure-text-minimessage:4.26.1")
    implementation("net.kyori:adventure-text-serializer-plain:4.26.1")

    implementation("org.reflections:reflections:0.10.2")
    implementation("org.yaml:snakeyaml:2.2")

    compileOnly("org.projectlombok:lombok:1.18.34")
    annotationProcessor("org.projectlombok:lombok:1.18.34")
}

sourceSets {
    main {
        java {
            exclude(
                "io/paradaux/hibernia/framework/usher/**",
                "io/paradaux/hibernia/framework/curator/**",
                "io/paradaux/hibernia/framework/upgrade/**",
                "io/paradaux/hibernia/framework/i18n/PapiSupport.java",
                "io/paradaux/hibernia/framework/i18n/PlaceholderApiSupport.java",
                "io/paradaux/hibernia/framework/commander/resolvers/OfflinePlayerResolver.java",
                "io/paradaux/hibernia/framework/commander/SuggestionQueries.java",
            )
        }
    }
    test {
        java.setSrcDirs(emptyList<String>())
    }
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}
