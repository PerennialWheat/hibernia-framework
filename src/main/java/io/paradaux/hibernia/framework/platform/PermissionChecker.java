package io.paradaux.hibernia.framework.platform;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;

/**
 * Bridges the framework's string permissions (the old plugin.yml nodes) onto
 * NeoForge's op/command-level model. Console and command blocks are governed by
 * their vanilla command permission level; players are allowed when they are op
 * (level 2+) or when the node is configured as default-true.
 */
@FunctionalInterface
public interface PermissionChecker {

    boolean has(CommandSourceStack source, String permission);

    PermissionChecker ALLOW_ALL = (source, permission) -> true;

    static PermissionChecker defaults(Set<String> defaultTruePermissions) {
        Set<String> defaultTrue = Set.copyOf(defaultTruePermissions);
        return (source, permission) -> {
            if (permission == null || permission.isBlank()) {
                return true;
            }
            if (source.getPlayer() == null) {
                return source.hasPermission(2);
            }
            if (source.hasPermission(2)) {
                return true;
            }
            return defaultTrue.contains(permission);
        };
    }
}
