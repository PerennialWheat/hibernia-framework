package io.paradaux.hibernia.framework.upgrade;

import io.paradaux.hibernia.framework.configurator.YamlConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YamlDefaultsMergerTest {

    @TempDir Path dir;

    private YamlConfig parse(String yaml) throws Exception {
        YamlConfig c = YamlConfig.load(Files.writeString(dir.resolve("config.yml"), yaml));
        return c;
    }

    @Test
    void addsMissingTopLevelKey() throws Exception {
        String onDisk = "greeting: Hello\n";
        String jar = "greeting: Hi\nfarewell: Bye\n";
        String merged = YamlDefaultsMerger.merge(onDisk, jar);
        YamlConfig c = parse(merged);
        assertEquals("Hello", c.getString("greeting"), "operator value preserved");
        assertEquals("Bye", c.getString("farewell"), "missing key added");
    }

    @Test
    void doesNotOverwritePopulatedOperatorValue() throws Exception {
        String onDisk = "max-players: 200\n";
        String jar = "max-players: 20\n";
        String merged = YamlDefaultsMerger.merge(onDisk, jar);
        assertSame(onDisk, merged, "no new keys → unchanged");
        assertEquals(200, parse(merged).getInt("max-players"));
    }

    @Test
    void addsMissingNestedSubtree() throws Exception {
        String onDisk = "economy:\n  starting-balance: 500\n";
        String jar = "economy:\n  starting-balance: 100\n  tax:\n    rate: 0.05\n    enabled: true\n";
        String merged = YamlDefaultsMerger.merge(onDisk, jar);
        YamlConfig c = parse(merged);
        assertEquals(500, c.getInt("economy.starting-balance"), "operator value preserved");
        assertEquals("0.05", c.getString("economy.tax.rate"));
        assertTrue(c.getBoolean("economy.tax.enabled"));
    }

    @Test
    void carriesCommentForNewKey() throws Exception {
        String onDisk = "a: 1\n";
        String jar = "a: 1\n# describes the new option\nb: 2\n";
        String merged = YamlDefaultsMerger.merge(onDisk, jar);
        assertTrue(merged.contains("describes the new option"), merged);
        assertEquals(2, parse(merged).getInt("b"));
    }

    @Test
    void idempotentWhenNoNewKeys() throws Exception {
        String onDisk = "a: 1\nb: 2\n";
        String jar = "a: 9\nb: 9\n";
        String merged = YamlDefaultsMerger.merge(onDisk, jar);
        assertSame(onDisk, merged);
        // Running again on already-merged content is also a no-op.
        String full = "a: 1\n";
        String once = YamlDefaultsMerger.merge(full, "a: 1\nc: 3\n");
        assertEquals(once, YamlDefaultsMerger.merge(once, "a: 1\nc: 3\n"));
    }

    @Test
    void preservesOperatorAddedKey() throws Exception {
        String onDisk = "a: 1\ncustom: keep-me\n";
        String jar = "a: 1\nnew: added\n";
        YamlConfig c = parse(YamlDefaultsMerger.merge(onDisk, jar));
        assertEquals("keep-me", c.getString("custom"));
        assertEquals("added", c.getString("new"));
    }

    @Test
    void preservesNumericTaxBandsListsCommentsAndCustomCredentials() throws Exception {
        String disk = "# keep this\npassword: 'true' # custom\ntax:\n  0: 5\nexcluded: [mine]\n";
        String defaults = "password: ''\ntax:\n  0: 0\n  500: 9\nexcluded: [other]\n";
        String merged = YamlDefaultsMerger.merge(disk, defaults);
        YamlConfig config = parse(merged);
        assertEquals("true", config.getString("password"));
        assertEquals(5, config.getInt("tax.0"));
        assertEquals(9, config.getInt("tax.500"));
        assertEquals(java.util.List.of("mine"), config.getStringList("excluded"));
        assertTrue(merged.contains("# keep this"));
        assertTrue(merged.contains("# custom"));
        assertSame(merged, YamlDefaultsMerger.merge(merged, defaults));
    }
}
