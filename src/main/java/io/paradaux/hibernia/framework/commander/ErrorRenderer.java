package io.paradaux.hibernia.framework.commander;

import com.google.inject.Injector;
import com.google.inject.Key;
import io.paradaux.hibernia.framework.exceptions.BadCommandException;
import io.paradaux.hibernia.framework.exceptions.ConflictException;
import io.paradaux.hibernia.framework.exceptions.ExceedsLimitException;
import io.paradaux.hibernia.framework.exceptions.KeyedException;
import io.paradaux.hibernia.framework.exceptions.NoPermissionException;
import io.paradaux.hibernia.framework.exceptions.NotFoundException;
import io.paradaux.hibernia.framework.i18n.Message;
import io.paradaux.hibernia.framework.platform.HiberniaMod;
import io.paradaux.hibernia.framework.platform.HiberniaScheduler;
import io.paradaux.hibernia.framework.platform.MinecraftText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.minecraft.commands.CommandSourceStack;

import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;

/**
 * Renders command errors to the sender, mapping the framework's semantic
 * exceptions to {@code hibernia.error.*} keys and the sender's locale.
 */
public final class ErrorRenderer {

    private static final String DEFAULT_NO_PERMISSION = "<red>You don't have permission to do that.</red>";
    private static final String DEFAULT_WITH_MESSAGE  = "<red>{message}</red>";
    private static final String DEFAULT_INTERNAL      = "<red>An internal error occurred. Please contact an administrator.</red>";

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private final HiberniaMod mod;
    private final Injector injector;
    private final HiberniaScheduler scheduler;

    private volatile Message message;
    private volatile boolean messageResolved;

    public ErrorRenderer(HiberniaMod mod, Injector injector, HiberniaScheduler scheduler) {
        this.mod = mod;
        this.injector = injector;
        this.scheduler = scheduler;
    }

    void noPermission(CommandSourceStack sender) {
        sendError(sender, CommandManager.KEY_NO_PERMISSION, DEFAULT_NO_PERMISSION, Map.of());
    }

    void invalidArgument(CommandSourceStack sender, Throwable cause) {
        sendError(sender, CommandManager.KEY_INVALID_ARGUMENT, DEFAULT_WITH_MESSAGE,
                Map.of("message", messageOf(cause, "Invalid arguments.")));
    }

    void internalError(CommandSourceStack sender) {
        sendError(sender, CommandManager.KEY_INTERNAL, DEFAULT_INTERNAL, Map.of());
    }

    public void handleInvocationFailure(CommandSourceStack sender, Throwable t, String describe) {
        if (t instanceof NoPermissionException) {
            renderException(sender, t, CommandManager.KEY_NO_PERMISSION, DEFAULT_NO_PERMISSION, Map.of());
        } else if (t instanceof BadCommandException) {
            renderException(sender, t, CommandManager.KEY_BAD_COMMAND, DEFAULT_WITH_MESSAGE,
                    Map.of("message", messageOf(t, "Invalid command.")));
        } else if (t instanceof NotFoundException) {
            renderException(sender, t, CommandManager.KEY_NOT_FOUND, DEFAULT_WITH_MESSAGE,
                    Map.of("message", messageOf(t, "Not found.")));
        } else if (t instanceof ConflictException) {
            renderException(sender, t, CommandManager.KEY_CONFLICT, DEFAULT_WITH_MESSAGE,
                    Map.of("message", messageOf(t, "That conflicts with something that already exists.")));
        } else if (t instanceof ExceedsLimitException) {
            renderException(sender, t, CommandManager.KEY_EXCEEDS_LIMIT, DEFAULT_WITH_MESSAGE,
                    Map.of("message", messageOf(t, "That exceeds a limit.")));
        } else {
            sendError(sender, CommandManager.KEY_INTERNAL, DEFAULT_INTERNAL, Map.of());
            mod.logger().log(Level.SEVERE, "Unhandled exception in " + describe, t);
        }
    }

    private void renderException(CommandSourceStack sender, Throwable t, String frameworkKey,
                                 String frameworkFallback, Map<String, ?> frameworkValues) {
        Message msg = resolveMessage();
        String exKey = t.getMessage();
        if (msg != null && exKey != null && !exKey.isBlank() && msg.has(sender, exKey)) {
            Map<String, ?> placeholders = (t instanceof KeyedException ke) ? ke.placeholders() : Map.of();
            deliver(sender, msg.componentOr(sender, exKey, exKey, placeholders));
            return;
        }
        sendError(sender, frameworkKey, frameworkFallback, frameworkValues);
    }

    private static String messageOf(Throwable t, String fallback) {
        String m = t.getMessage();
        return (m == null || m.isBlank()) ? fallback : m;
    }

    private void sendError(CommandSourceStack sender, String key, String fallbackPattern, Map<String, ?> values) {
        Message msg = resolveMessage();
        Component component;
        if (msg != null) {
            component = msg.componentOr(sender, key, fallbackPattern, values);
        } else {
            String pattern = fallbackPattern;
            for (Map.Entry<String, ?> e : values.entrySet()) {
                pattern = pattern.replace("{" + e.getKey() + "}",
                        MINI.escapeTags(Objects.toString(e.getValue())));
            }
            component = MINI.deserialize(pattern);
        }
        safeMsg(sender, component);
    }

    private Message resolveMessage() {
        if (!messageResolved) {
            messageResolved = true;
            if (injector != null) {
                var binding = injector.getExistingBinding(Key.get(Message.class));
                if (binding != null) {
                    message = binding.getProvider().get();
                }
            }
        }
        return message;
    }

    private void deliver(CommandSourceStack sender, Component component) {
        safeMsg(sender, component);
    }

    void safeMsg(CommandSourceStack sender, Component msg) {
        if (scheduler.isMainThread()) {
            MinecraftText.sendNow(sender, msg);
        } else {
            scheduler.runSync(() -> MinecraftText.sendNow(sender, msg));
        }
    }
}
