package io.paradaux.hibernia.framework.i18n;

import io.paradaux.hibernia.framework.platform.HiberniaMod;
import io.paradaux.hibernia.framework.platform.HiberniaScheduler;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MessageUpgradeTest {
    @Test
    void newDefaultsAndLocalOverridesSurviveReload(@TempDir Path dir) throws Exception {
        var mod = mock(HiberniaMod.class);
        when(mod.dataDirectory()).thenReturn(dir);
        when(mod.openBundledResource("messages.properties")).thenAnswer(call ->
                new ByteArrayInputStream("new.key=New\nold.key=Old\n".getBytes(StandardCharsets.UTF_8)));
        var file = dir.resolve("messages.properties");
        Files.writeString(file, "old.key=Custom\n");
        var message = new Message(mod, mock(HiberniaScheduler.class));
        assertEquals("New", message.format("new.key"));
        assertEquals("Custom", message.format("old.key"));
        Files.writeString(file, "old.key=Edited\n");
        message.reload();
        assertEquals("New", message.format("new.key"));
        assertEquals("Edited", message.format("old.key"));
        assertEquals("old.key=Edited\n", Files.readString(file));
    }
}
