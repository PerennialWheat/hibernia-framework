package io.paradaux.hibernia.framework.commander;

import io.paradaux.hibernia.framework.commander.annotations.Async;
import io.paradaux.hibernia.framework.platform.PermissionChecker;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

import java.lang.reflect.Method;
import java.util.List;

/**
 * A validated binding of a handler method to a route: its parsed path, bound
 * parameters, effective permission, description and async flag.
 */
class RouteBinding {
    final Object instance;
    final Method method;
    final List<Segment> path;
    final List<Param> params;
    final String permission;
    final String description;
    final String rawPattern;
    final boolean async;

    RouteBinding(Object instance, Method method, List<Segment> path, List<Param> params,
                 String permission, String description, String rawPattern) {
        this.instance = instance;
        this.method = method;
        this.path = path;
        this.params = params;
        this.permission = permission;
        this.description = description;
        this.rawPattern = rawPattern;
        this.method.setAccessible(true);
        this.async = method.isAnnotationPresent(Async.class);
    }

    static boolean senderTypeMatches(Class<?> type, CommandSourceStack sender) {
        if (type.isInstance(sender)) {
            return true;
        }
        return (type == ServerPlayer.class || type.isAssignableFrom(ServerPlayer.class))
                && sender.getPlayer() != null;
    }

    boolean visible(CommandSourceStack sender, String classPermission, PermissionChecker permissions) {
        return (classPermission == null || permissions.has(sender, classPermission))
                && (permission == null || permissions.has(sender, permission))
                && params.stream().noneMatch(p -> p.sender && !senderTypeMatches(p.type, sender))
                && (!(instance instanceof io.paradaux.hibernia.framework.commander.spi.RouteVisibility guard)
                    || guard.visible(sender, rawPattern));
    }

    /** Human-readable identifier for diagnostics (conflict messages, error logging). */
    String describe() {
        return method.getDeclaringClass().getSimpleName() + "#" + method.getName()
                + " (route '" + rawPattern + "')";
    }
}
