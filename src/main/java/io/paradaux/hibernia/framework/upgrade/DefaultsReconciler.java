package io.paradaux.hibernia.framework.upgrade;

import io.paradaux.hibernia.framework.platform.HiberniaMod;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Reconciles an operator's on-disk {@code config.yml} and {@code messages.properties}
 * against the freshly shipped jar defaults when a plugin is upgraded (PAR-251).
 *
 * <p>HiberniaFramework deliberately never overwrites operator files, so keys a new
 * release adds would otherwise never reach an operator who already had the file.
 * This additively fills in the missing keys — adding what the jar declares but the
 * disk lacks, and never touching existing operator values or operator-added keys
 * (see {@link PropertiesDefaultsMerger} / {@link YamlDefaultsMerger}).</p>
 *
 * <p><strong>Ordering.</strong> {@link #reconcile(HiberniaMod)} must run in the
 * framework bootstrap <em>before</em> {@code Message} and {@code ConfigurationLoader}
 * read their files, so they load the freshly merged content. {@code HiberniaModule}
 * invokes it first thing in its constructor.</p>
 *
 * <p><strong>Version gate.</strong> The reconcile is additive and idempotent, so it
 * could safely run every boot; it is gated on a change of version or bundled content (recorded
 * in {@code .hibernia-version} in the data folder) purely to avoid needless rewrites
 * and to give a clean "an upgrade happened" signal. A key the operator deliberately
 * deleted will reappear on the next upgrade — that matches the "fill in missing
 * defaults" intent.</p>
 */
@Slf4j
public final class DefaultsReconciler {

    static final String STATE_FILE = ".hibernia-version";

    private DefaultsReconciler() {
    }

    /** Run the version-gated reconcile for {@code plugin}. Never throws — failures are logged. */
    public static void reconcile(HiberniaMod plugin) {
        File dataFolder = plugin.dataDirectory().toFile();
        try {
            String messages = resource(plugin, "messages.properties");
            String config = resource(plugin, "config.yml");
            // NeoForge builds may ship different defaults under the same mod version.
            String current = plugin.version() + ":" + UUID.nameUUIDFromBytes(
                    (messages + "\0" + config).getBytes(StandardCharsets.UTF_8));
            if (current.equals(readRecordedVersion(dataFolder))) {
                return;
            }
            reconcileFile(dataFolder, "messages.properties", messages, Kind.PROPERTIES);
            reconcileFile(dataFolder, "config.yml", config, Kind.YAML);
            writeRecordedVersion(dataFolder, current);
        } catch (Exception e) {
            // Avoid logging YAML excerpts containing credentials. Retry on next startup.
            log.warn("Could not reconcile defaults for {} ({})", plugin.modId(), e.getClass().getSimpleName());
        }
    }

    enum Kind { PROPERTIES, YAML }

    /**
     * Merge {@code jarDefault} into the on-disk {@code fileName} under {@code dataFolder},
     * writing back only when content changed. No-ops when the operator has no file yet
     * (first install — the framework writes the default fresh) or the jar bundles no
     * such resource.
     */
    static void reconcileFile(File dataFolder, String fileName, String jarDefault, Kind kind) throws IOException {
        if (jarDefault == null) {
            return; // plugin ships no bundled default for this file
        }
        File onDisk = new File(dataFolder, fileName);
        if (!onDisk.isFile()) {
            return; // first install: nothing to reconcile yet
        }
        if (Files.isSymbolicLink(onDisk.toPath())) {
            return;
        }
        String current = Files.readString(onDisk.toPath(), StandardCharsets.UTF_8);
        String merged = switch (kind) {
            case PROPERTIES -> PropertiesDefaultsMerger.merge(current, jarDefault);
            case YAML -> YamlDefaultsMerger.merge(current, jarDefault);
        };
        if (!merged.equals(current)) {
            replace(onDisk.toPath(), merged);
            log.info("Reconciled new default keys into {}", fileName);
        }
    }

    private static void replace(Path file, String merged) throws IOException {
        Path temp = Files.createTempFile(file.getParent(), ".defaults-", ".tmp");
        try {
            Files.copy(file, temp, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.COPY_ATTRIBUTES);
            Files.writeString(temp, merged, StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static String resource(HiberniaMod plugin, String name) throws IOException {
        try (InputStream in = plugin.openBundledResource(name)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String readRecordedVersion(File dataFolder) {
        Path state = new File(dataFolder, STATE_FILE).toPath();
        if (!Files.isRegularFile(state)) {
            return null;
        }
        try {
            return Files.readString(state, StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            return null;
        }
    }

    private static void writeRecordedVersion(File dataFolder, String version) {
        if (version == null) {
            return;
        }
        try {
            if (!dataFolder.isDirectory() && !dataFolder.mkdirs()) {
                return;
            }
            Files.writeString(new File(dataFolder, STATE_FILE).toPath(), version, StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("Could not record plugin version marker: {}", e.getMessage());
        }
    }
}
