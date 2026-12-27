package io.paradaux.hibernia.framework.menu;

import java.util.function.BiConsumer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Vanilla rename input. Clicking the result submits once. Escape cancels without running a callback. */
public final class TextPrompt extends AnvilMenu {
    private final BiConsumer<ServerPlayer, String> submit;
    private String value;
    private boolean closed;

    public static void open(ServerPlayer player, Component title, String initial, BiConsumer<ServerPlayer, String> submit) {
        var previous = player.containerMenu;
        player.server.tell(new TickTask(player.server.getTickCount(), () -> {
            if (player.hasDisconnected() || !player.isAlive() || player.containerMenu != previous) return;
            player.openMenu(new SimpleMenuProvider((id, inv, viewer) -> new TextPrompt(id, inv, initial, submit), title));
        }));
    }

    private TextPrompt(int id, Inventory inventory, String initial, BiConsumer<ServerPlayer, String> submit) {
        super(id, inventory, ContainerLevelAccess.NULL);
        this.submit = submit;
        value = initial;
        inputSlots.setItem(0, paper(initial));
    }

    private static ItemStack paper(String label) {
        ItemStack item = new ItemStack(Items.PAPER);
        item.set(DataComponents.CUSTOM_NAME, Component.literal(label));
        return item;
    }

    @Override
    public boolean setItemName(String name) {
        if (closed || name == null || name.length() > 50) return false;
        value = name.trim();
        createResult();
        return true;
    }

    @Override
    public void createResult() {
        resultSlots.setItem(0, paper(value == null || value.isEmpty() ? "Clear" : value));
        broadcastChanges();
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (closed || player.containerMenu != this) return;
        if (slot == 2 && type == ClickType.PICKUP && player instanceof ServerPlayer viewer) {
            closed = true;
            viewer.closeContainer();
            submit.accept(viewer, value);
        } else {
            sendAllDataToRemote();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public void removed(Player player) {
        closed = true;
        inputSlots.clearContent();
        resultSlots.clearContent();
        super.removed(player);
    }
}
