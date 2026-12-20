package io.paradaux.hibernia.framework.commander.spi;

import net.minecraft.commands.CommandSourceStack;

/** Optional, non-blocking checks for route discovery. Handlers still enforce access at execution. */
public interface RouteVisibility {
    /** Return whether the sender may discover this route through help and command completion. */
    boolean visible(CommandSourceStack sender, String pattern);
}
