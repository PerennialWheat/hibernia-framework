package io.paradaux.hibernia.framework.platform;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.net.URI;
import java.util.Locale;

/** Converts Adventure components (used by the framework's Message API) to Minecraft components. */
public final class MinecraftText {

    private MinecraftText() {}

    public static net.minecraft.network.chat.Component toMinecraft(Component component) {
        return convert(component, net.minecraft.network.chat.Style.EMPTY);
    }

    private static net.minecraft.network.chat.Component convert(
            Component component, net.minecraft.network.chat.Style inherited) {
        net.minecraft.network.chat.Style style = applyStyle(inherited, component.style());
        String content;
        if (component instanceof TextComponent text) {
            content = text.content();
        } else {
            content = PlainTextComponentSerializer.plainText().serialize(component);
        }
        MutableComponent result = net.minecraft.network.chat.Component.literal(content).setStyle(style);
        for (Component child : component.children()) {
            result.append(convert(child, style));
        }
        return result;
    }

    private static net.minecraft.network.chat.Style applyStyle(
            net.minecraft.network.chat.Style base, Style style) {
        net.minecraft.network.chat.Style result = base;
        TextColor color = style.color();
        if (color != null) {
            result = result.withColor(net.minecraft.network.chat.TextColor.fromRgb(color.value()));
        }
        result = decoration(result, style, TextDecoration.BOLD);
        result = decoration(result, style, TextDecoration.ITALIC);
        result = decoration(result, style, TextDecoration.UNDERLINED);
        result = decoration(result, style, TextDecoration.STRIKETHROUGH);
        result = decoration(result, style, TextDecoration.OBFUSCATED);
        if (style.insertion() != null) {
            result = result.withInsertion(style.insertion());
        }
        ClickEvent click = style.clickEvent();
        if (click != null) {
            net.minecraft.network.chat.ClickEvent.Action action = clickAction(click);
            if (action != null) {
                result = result.withClickEvent(new net.minecraft.network.chat.ClickEvent(action, click.value()));
            }
        }
        HoverEvent<?> hover = style.hoverEvent();
        if (hover != null && hover.value() instanceof Component hoverText) {
            result = result.withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                    net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, toMinecraft(hoverText)));
        }
        return result;
    }

    private static net.minecraft.network.chat.Style decoration(
            net.minecraft.network.chat.Style style, Style adventureStyle, TextDecoration decoration) {
        return switch (adventureStyle.decoration(decoration)) {
            case TRUE -> switch (decoration) {
                case BOLD -> style.withBold(true);
                case ITALIC -> style.withItalic(true);
                case UNDERLINED -> style.withUnderlined(true);
                case STRIKETHROUGH -> style.withStrikethrough(true);
                case OBFUSCATED -> style.withObfuscated(true);
            };
            case FALSE -> switch (decoration) {
                case BOLD -> style.withBold(false);
                case ITALIC -> style.withItalic(false);
                case UNDERLINED -> style.withUnderlined(false);
                case STRIKETHROUGH -> style.withStrikethrough(false);
                case OBFUSCATED -> style.withObfuscated(false);
            };
            case NOT_SET -> style;
        };
    }

    private static net.minecraft.network.chat.ClickEvent.Action clickAction(ClickEvent event) {
        return switch (event.action()) {
            case OPEN_URL -> net.minecraft.network.chat.ClickEvent.Action.OPEN_URL;
            case RUN_COMMAND -> net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND;
            case SUGGEST_COMMAND -> net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND;
            case COPY_TO_CLIPBOARD -> net.minecraft.network.chat.ClickEvent.Action.COPY_TO_CLIPBOARD;
            case CHANGE_PAGE -> net.minecraft.network.chat.ClickEvent.Action.CHANGE_PAGE;
            case OPEN_FILE -> net.minecraft.network.chat.ClickEvent.Action.OPEN_FILE;
            default -> null;
        };
    }

    public static void sendNow(CommandSourceStack target, Component message) {
        target.sendSystemMessage(toMinecraft(message));
    }

    public static void sendNow(ServerPlayer target, Component message) {
        target.sendSystemMessage(toMinecraft(message));
    }

    public static Locale localeOf(CommandSourceStack source) {
        ServerPlayer player = source.getPlayer();
        return player != null ? localeOf(player) : Locale.ROOT;
    }

    public static Locale localeOf(ServerPlayer player) {
        String language = player.clientInformation().language();
        if (language == null || language.isBlank()) {
            return Locale.ROOT;
        }
        String[] parts = language.split("_");
        if (parts.length >= 2) {
            return Locale.of(parts[0].toLowerCase(Locale.ROOT), parts[1].toUpperCase(Locale.ROOT));
        }
        return Locale.of(parts[0].toLowerCase(Locale.ROOT));
    }

    /** Kept so callers can build a clickable URL event without touching Adventure's constructors. */
    public static ClickEvent openUrl(String url) {
        return ClickEvent.openUrl(URI.create(url).toString());
    }
}
