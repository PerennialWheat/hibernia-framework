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
    addModdingDependenciesTo(sourceSets.test.get())
}

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testImplementation("org.mockito:mockito-core:5.14.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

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
        // Preserve Paper fixtures upstream. New tests compile by default.
        java.exclude(
            "**/SuggestionQueriesTest.java",
            "**/DialogViewTest.java",
            "**/DefaultsReconcilerTest.java",
            "**/PropertiesDefaultsMergerEdgeTest.java",
            "**/PropertiesDefaultsMergerTest.java",
            "io/paradaux/hibernia/framework/commander/CommandManagerRegistrationTest.java",
            "io/paradaux/hibernia/framework/commander/CommandManagerResolverTest.java",
            "io/paradaux/hibernia/framework/commander/CommandManagerTest.java",
            "io/paradaux/hibernia/framework/commander/CommandTreeBuilderTest.java",
            "io/paradaux/hibernia/framework/commander/ErrorRendererTest.java",
            "io/paradaux/hibernia/framework/commander/HelpGeneratorTest.java",
            "io/paradaux/hibernia/framework/commander/resolvers/BigDecimalResolverTest.java",
            "io/paradaux/hibernia/framework/commander/resolvers/IntegerResolverTest.java",
            "io/paradaux/hibernia/framework/commander/resolvers/OfflinePlayerResolverTest.java",
            "io/paradaux/hibernia/framework/commander/resolvers/StringResolverTest.java",
            "io/paradaux/hibernia/framework/commander/RouteBinderTest.java",
            "io/paradaux/hibernia/framework/configurator/ConfigurationLoaderReloadTest.java",
            "io/paradaux/hibernia/framework/configurator/ConfigurationLoaderTest.java",
            "io/paradaux/hibernia/framework/configurator/ConfigurationProcessorEdgeTest.java",
            "io/paradaux/hibernia/framework/configurator/ConfigurationProcessorTest.java",
            "io/paradaux/hibernia/framework/curator/FindResultsMenuExample.java",
            "io/paradaux/hibernia/framework/curator/MenuInventorySafetyTest.java",
            "io/paradaux/hibernia/framework/curator/MenuManagerTest.java",
            "io/paradaux/hibernia/framework/curator/MenuViewTest.java",
            "io/paradaux/hibernia/framework/guice/HiberniaModuleCoverageTest.java",
            "io/paradaux/hibernia/framework/guice/HiberniaModuleTest.java",
            "io/paradaux/hibernia/framework/i18n/MessageCoverageTest.java",
            "io/paradaux/hibernia/framework/i18n/MessageTagArgumentTest.java",
            "io/paradaux/hibernia/framework/i18n/MessageTest.java",
            "io/paradaux/hibernia/framework/upgrade/DefaultsReconcilerEdgeTest.java",
            "io/paradaux/hibernia/framework/upgrade/DefaultsReconcilerPluginTest.java",
            "io/paradaux/hibernia/framework/upgrade/YamlDefaultsMergerEdgeTest.java",
            "io/paradaux/hibernia/framework/upgrade/YamlDefaultsMergerTest.java",
            "io/paradaux/hibernia/framework/usher/binders/BuiltinInputBindersTest.java",
            "io/paradaux/hibernia/framework/usher/ClickEvents.java",
            "io/paradaux/hibernia/framework/usher/DialogClickRoutingTest.java",
            "io/paradaux/hibernia/framework/usher/DialogManagerCoverageTest.java",
            "io/paradaux/hibernia/framework/usher/DialogManagerTest.java",
            "io/paradaux/hibernia/framework/usher/DialogViewBuilderCoverageTest.java",
            "io/paradaux/hibernia/framework/usher/UsherValueTypesTest.java",
        )
    }
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.test { useJUnitPlatform() }
