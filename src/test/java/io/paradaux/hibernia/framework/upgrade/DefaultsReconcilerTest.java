package io.paradaux.hibernia.framework.upgrade;

import io.paradaux.hibernia.framework.platform.HiberniaMod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DefaultsReconcilerTest {

    @Test
    void skipsWhenOnDiskFileMissing(@TempDir Path dir) throws Exception {
        DefaultsReconciler.reconcileFile(dir.toFile(), "messages.properties",
                "a=1\n", DefaultsReconciler.Kind.PROPERTIES);
        assertFalse(Files.exists(dir.resolve("messages.properties")),
                "first install: must not create the file (framework writes it fresh)");
    }

    @Test
    void skipsWhenJarDefaultNull(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("messages.properties");
        Files.writeString(file, "a=1\n");
        DefaultsReconciler.reconcileFile(dir.toFile(), "messages.properties",
                null, DefaultsReconciler.Kind.PROPERTIES);
        assertEquals("a=1\n", Files.readString(file));
    }

    @Test
    void mergesAndWritesWhenChanged(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("messages.properties");
        Files.writeString(file, "a=1\n");
        DefaultsReconciler.reconcileFile(dir.toFile(), "messages.properties",
                "a=1\nb=2\n", DefaultsReconciler.Kind.PROPERTIES);
        String result = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(result.contains("a=1"));
        assertTrue(result.contains("b=2"));
    }

    @Test
    void doesNotRewriteWhenUnchanged(@TempDir Path dir) throws Exception {
        File file = dir.resolve("messages.properties").toFile();
        Files.writeString(file.toPath(), "a=1\nb=2\n");
        long before = file.lastModified();
        DefaultsReconciler.reconcileFile(dir.toFile(), "messages.properties",
                "a=1\nb=2\n", DefaultsReconciler.Kind.PROPERTIES);
        assertEquals("a=1\nb=2\n", Files.readString(file.toPath()));
        assertEquals(before, file.lastModified(), "unchanged content must not be rewritten");
    }

    @Test
    void mergesYamlConfig(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("config.yml");
        Files.writeString(file, "a: 1\n");
        DefaultsReconciler.reconcileFile(dir.toFile(), "config.yml",
                "a: 1\nb: 2\n", DefaultsReconciler.Kind.YAML);
        String result = Files.readString(file);
        assertTrue(result.contains("a:"));
        assertTrue(result.contains("b:"));
    }

    @Test
    void sameVersionUsesChangedBundleButRespectsDeletionsBetweenUpgrades(@TempDir Path dir) throws Exception {
        HiberniaMod mod = mock(HiberniaMod.class);
        when(mod.dataDirectory()).thenReturn(dir);
        when(mod.version()).thenReturn("1.0.0-neoforge");
        String defaults = "tax: 0\nrate: 1\n";
        when(mod.openBundledResource("config.yml")).thenAnswer(invocation ->
                new ByteArrayInputStream(defaults.getBytes(StandardCharsets.UTF_8)));
        Path file = dir.resolve("config.yml");
        Files.writeString(file, "tax: 5\n");
        DefaultsReconciler.reconcile(mod);
        assertEquals("tax: 5\nrate: 1\n", Files.readString(file));
        Files.writeString(file, "tax: 5\n");
        DefaultsReconciler.reconcile(mod);
        assertEquals("tax: 5\n", Files.readString(file));
        when(mod.openBundledResource("config.yml")).thenReturn(new ByteArrayInputStream(
                (defaults + "new-key: 2\n").getBytes(StandardCharsets.UTF_8)));
        DefaultsReconciler.reconcile(mod);
        assertEquals("tax: 5\nrate: 1\nnew-key: 2\n", Files.readString(file));
    }

    @Test
    void invalidConfigIsNotReplacedOrMarkedUpgraded(@TempDir Path dir) throws Exception {
        HiberniaMod mod = mock(HiberniaMod.class);
        when(mod.dataDirectory()).thenReturn(dir);
        when(mod.openBundledResource("config.yml")).thenReturn(
                new ByteArrayInputStream("added: 1\n".getBytes(StandardCharsets.UTF_8)));
        Path file = Files.writeString(dir.resolve("config.yml"), "invalid: [\n");
        DefaultsReconciler.reconcile(mod);
        assertEquals("invalid: [\n", Files.readString(file));
        assertFalse(Files.exists(dir.resolve(DefaultsReconciler.STATE_FILE)));
    }
}
