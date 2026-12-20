package io.paradaux.hibernia.framework.commander;

import net.minecraft.commands.CommandSourceStack;

/**
 * Metadata describing one registered command route, exposed via
 * {@link CommandManager#routeIndex()} so consumers can build help output from
 * the routes the framework actually registered.
 */
public record RouteInfo(String root, String pattern, String description, String permission, boolean async,
                        boolean alias, java.util.function.Predicate<CommandSourceStack> visibility) {
    /** Construct a route without additional visibility requirements. */
    public RouteInfo(String root, String pattern, String description, String permission, boolean async, boolean alias) {
        this(root, pattern, description, permission, async, alias, sender -> true);
    }

    /** Construct a primary route with the original five-argument API. */
    public RouteInfo(String root, String pattern, String description, String permission, boolean async) {
        this(root, pattern, description, permission, async, false);
    }
}
