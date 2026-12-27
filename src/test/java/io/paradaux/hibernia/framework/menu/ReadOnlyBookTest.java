package io.paradaux.hibernia.framework.menu;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ReadOnlyBookTest {
    @BeforeAll
    static void bootstrapMinecraft() {
        try (var mods = mockStatic(LoadingModList.class)) {
            var empty = mock(LoadingModList.class);
            mods.when(LoadingModList::get).thenReturn(empty);
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
        }
    }

    @Test
    void boundsNavigationAndNeverHandsOutTheVirtualBook() {
        var player = mock(Player.class);
        var content = new WrittenBookContent(Filterable.passThrough("Title"), "Author", 0,
                List.of(Filterable.passThrough(Component.literal("First")),
                        Filterable.passThrough(Component.literal("Second"))), true);
        var book = new ReadOnlyBook(1, content);
        player.containerMenu = book;
        assertFalse(book.clickMenuButton(player, 1));
        assertTrue(book.clickMenuButton(player, 2));
        assertEquals(1, book.getPage());
        assertFalse(book.clickMenuButton(player, 2));
        assertFalse(book.clickMenuButton(player, 102));
        assertTrue(book.clickMenuButton(player, 100));
        assertEquals(0, book.getPage());
        assertTrue(book.clickMenuButton(player, 3));
        verify(player).closeContainer();
        verify(player, never()).getInventory();
        assertFalse(book.getBook().isEmpty());
        player.containerMenu = null;
        assertFalse(book.clickMenuButton(player, 2));
    }
}
