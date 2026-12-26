package io.paradaux.hibernia.framework.platform;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.logging.Logger;

/**
 * NeoForge replacement for the Paper {@code JavaPlugin} handle: the framework
 * only needs the mod's identity, data directory, logger and class loader.
 */
public final class HiberniaMod {

    private final String modId;
    private final String version;
    private final Path dataDirectory;
    private final Logger logger;
    private final ClassLoader classLoader;

    public HiberniaMod(String modId, String version, Path dataDirectory, Logger logger) {
        this.modId = Objects.requireNonNull(modId, "modId");
        this.version = Objects.requireNonNull(version, "version");
        this.dataDirectory = Objects.requireNonNull(dataDirectory, "dataDirectory");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.classLoader = classLoaderOf();
    }

    public static HiberniaMod of(String modId, String version, Path dataDirectory) {
        return new HiberniaMod(modId, version, dataDirectory, Logger.getLogger(modId));
    }

    private ClassLoader classLoaderOf() {
        ClassLoader cl = HiberniaMod.class.getClassLoader();
        return cl != null ? cl : ClassLoader.getSystemClassLoader();
    }

    public String modId() {
        return modId;
    }

    public String version() {
        return version;
    }

    public Path dataDirectory() {
        return dataDirectory;
    }

    public Path dataPath(String fileName) {
        return dataDirectory.resolve(fileName);
    }

    public Logger logger() {
        return logger;
    }

    public ClassLoader classLoader() {
        return classLoader;
    }

    /** Copy a bundled resource into the mod's data directory if it is not there yet. */
    public void saveResourceIfAbsent(String fileName) {
        Path target = dataPath(fileName);
        if (Files.exists(target)) {
            return;
        }
        try (InputStream in = openBundledResource(fileName)) {
            if (in == null) {
                throw new IllegalStateException("Bundled resource not found: " + fileName);
            }
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write " + target, e);
        }
    }

    /**
     * Resolve a resource from this mod's own jar. Multiple mods ship root-level
     * {@code config.yml}/{@code messages.properties}; the shared transforming classloader
     * would otherwise return whichever mod happens to be first on the classpath.
     */
    public InputStream openBundledResource(String fileName) throws IOException {
        try {
            var modList = net.neoforged.fml.ModList.get();
            if (modList != null) {
                var modFile = modList.getModFileById(modId);
                if (modFile != null) {
                    Path bundled = modFile.getFile().findResource(fileName);
                    if (bundled != null && Files.exists(bundled)) {
                        return Files.newInputStream(bundled);
                    }
                    return null; // Other mods can supply unrelated files of the same name.
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
            // Fall back to the classloader outside a NeoForge runtime.
        }
        return classLoader.getResourceAsStream(fileName);
    }
}
