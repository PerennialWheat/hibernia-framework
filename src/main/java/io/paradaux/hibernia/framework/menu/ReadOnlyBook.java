package io.paradaux.hibernia.framework.menu;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

/** A private lectern with no world block, inventory transfers or physical book. */
public final class ReadOnlyBook extends LecternMenu {
    private final int pages;

    public static void open(ServerPlayer player, String title, String author, List<Component> pages) {
        if (player.hasDisconnected() || !player.isAlive() || pages.isEmpty()) return;
        var content = new WrittenBookContent(Filterable.passThrough(title), author, 0,
                pages.stream().map(Filterable::passThrough).toList(), true);
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new ReadOnlyBook(id, content),
                Component.literal(title)));
    }

    ReadOnlyBook(int id, WrittenBookContent content) {
        super(id);
        pages = content.pages().size();
        var book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, content);
        getSlot(0).set(book);
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        if (player.containerMenu != this) return false;
        // The vanilla screen always draws "Take Book" for builders. Treat it as Done.
        if (button == BUTTON_TAKE_BOOK) {
            player.closeContainer();
            return true;
        }
        int page = switch (button) {
            case BUTTON_PREV_PAGE -> getPage() - 1;
            case BUTTON_NEXT_PAGE -> getPage() + 1;
            default -> button - BUTTON_PAGE_JUMP_RANGE_START;
        };
        if (page < 0 || page >= pages) return false;
        setData(0, page);
        return true;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        sendAllDataToRemote();
    }
}
