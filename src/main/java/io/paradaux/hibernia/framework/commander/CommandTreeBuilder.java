package io.paradaux.hibernia.framework.commander;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.paradaux.hibernia.framework.commander.spi.ParameterResolver;
import io.paradaux.hibernia.framework.platform.HiberniaMod;
import io.paradaux.hibernia.framework.platform.PermissionChecker;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Builds the Brigadier command tree for a route and enforces registration-time
 * conflict guarantees.
 */
final class CommandTreeBuilder {

    @FunctionalInterface
    interface BindingExecutor {
        int execute(CommandContext<CommandSourceStack> context, RouteBinding binding);
    }

    private final HiberniaMod mod;
    private final PermissionChecker permissions;
    private final Function<Class<?>, ParameterResolver<?>> resolverLookup;
    private final BindingExecutor executor;
    private Map<String, SuggestionProvider<CommandSourceStack>> providers = Map.of();

    void configureSuggestions(Map<String, SuggestionProvider<CommandSourceStack>> providers) {
        this.providers = Map.copyOf(providers);
    }

    CommandTreeBuilder(HiberniaMod mod, PermissionChecker permissions,
                       Function<Class<?>, ParameterResolver<?>> resolverLookup,
                       BindingExecutor executor) {
        this.mod = mod;
        this.permissions = permissions;
        this.resolverLookup = resolverLookup;
        this.executor = executor;
    }

    private List<String> executablePathKeys(RouteBinding binding) {
        List<String> keys = new ArrayList<>();
        keys.add(pathKey(binding.path, binding.path.size()));
        for (int end = binding.path.size() - 1; end >= 0 && binding.path.get(end).optionalArg(); end--) {
            keys.add(pathKey(binding.path, end));
        }
        return keys;
    }

    private static String pathKey(List<Segment> path, int end) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < end; i++) {
            Segment s = path.get(i);
            if (i > 0) sb.append(' ');
            sb.append(s.literal() ? "lit:" + s.token() : "arg:" + s.token());
        }
        return sb.toString();
    }

    void checkConflicts(RootSpec spec, Map<String, String> staged, Map<String, ArgKind> stagedKinds,
                        RouteBinding binding, String rootLabel) {
        String where = binding.describe();
        for (String key : executablePathKeys(binding)) {
            String existing = spec.routesSeen.getOrDefault(key, staged.get(key));
            if (existing != null) {
                throw new IllegalStateException("Route conflict under /" + rootLabel + ": " + where
                        + " and " + existing + " both execute at '" + (key.isEmpty() ? "(root)" : key) + "'");
            }
            staged.put(key, where);
        }
        for (int i = 0; i < binding.path.size(); i++) {
            Segment seg = binding.path.get(i);
            if (seg.literal()) continue;
            Param param = RouteBinder.findParamByName(binding.params, seg.token());
            ArgKind kind = argKindOf(param);
            String nodeKey = pathKey(binding.path, i) + " arg:" + seg.token();
            ArgKind existing = spec.argKinds.getOrDefault(nodeKey, stagedKinds.get(nodeKey));
            if (existing != null && existing != kind) {
                throw new IllegalStateException("Argument type conflict under /" + rootLabel + ": <" + seg.token()
                        + "> at '" + pathKey(binding.path, i) + "' is declared both as " + existing + " and as "
                        + kind + " (" + where + ")");
            }
            stagedKinds.put(nodeKey, kind);
        }
    }

    void warnOnAmbiguousSiblings(RootSpec spec, RouteBinding binding, String rootLabel) {
        for (int i = 0; i < binding.path.size(); i++) {
            Segment seg = binding.path.get(i);
            if (seg.literal()) continue;
            String parentKey = pathKey(binding.path, i);
            String existing = spec.argChildAt.putIfAbsent(parentKey, seg.token());
            if (existing != null && !existing.equals(seg.token())) {
                mod.logger().warning("Ambiguous routes under /" + rootLabel + ": arguments <" + existing
                        + "> and <" + seg.token() + "> are siblings at '"
                        + (parentKey.isEmpty() ? "(root)" : parentKey)
                        + "'. Brigadier will parse input with whichever registered first.");
            }
        }
    }

    void addSegments(ArgumentBuilder<CommandSourceStack, ?> parent,
                     RouteBinding binding, int depth, String classPerm) {
        addSegments(parent, binding, depth, classPerm, new HashMap<>(), new String[0]);
    }

    void addSegments(ArgumentBuilder<CommandSourceStack, ?> parent, RouteBinding binding, int depth,
                     String classPerm, Map<String, List<Predicate<CommandSourceStack>>> descendants, String[] roots) {
        if (depth >= binding.path.size()) {
            parent.executes(ctx -> executor.execute(ctx, binding));
            return;
        }

        Segment segment = binding.path.get(depth);

        if (segment.optionalArg() && parent.getCommand() == null) {
            parent.executes(ctx -> executor.execute(ctx, binding));
        }

        List<Predicate<CommandSourceStack>> routes = descendants.computeIfAbsent(
                pathKey(binding.path, depth + 1), ignored -> new ArrayList<>());
        routes.add(sender -> binding.visible(sender, classPerm, permissions));
        Predicate<CommandSourceStack> visible = src -> routes.stream().anyMatch(r -> r.test(src));

        ArgumentBuilder<CommandSourceStack, ?> child;
        if (segment.literal()) {
            child = Commands.literal(segment.token());
        } else {
            Param param = RouteBinder.findParamByName(binding.params, segment.token());
            RequiredArgumentBuilder<CommandSourceStack, ?> argBuilder =
                    createArgumentBuilder(segment.token(), param);
            String suffix = binding.path.subList(0, depth + 1).stream()
                    .map(s -> s.literal() ? s.token() : "<" + s.token() + ">")
                    .collect(Collectors.joining(" "));
            SuggestionProvider<CommandSourceStack> provider = Arrays.stream(roots)
                    .map(root -> providers.get(root + " " + suffix))
                    .filter(Objects::nonNull).findFirst()
                    .orElseGet(() -> createArgumentSuggestionProvider(param));
            argBuilder.suggests((ctx, builder) -> visible.test(ctx.getSource())
                    ? provider.getSuggestions(ctx, builder) : builder.buildFuture());
            child = argBuilder;
        }

        child.requires(visible);
        if (depth == binding.path.size() - 1) {
            child.executes(ctx -> executor.execute(ctx, binding));
        } else {
            addSegments(child, binding, depth + 1, classPerm, descendants, roots);
        }
        parent.then(child);
    }

    RequiredArgumentBuilder<CommandSourceStack, ?> createArgumentBuilder(String name, Param param) {
        if (param.type == Integer.class || param.type == int.class) {
            return Commands.argument(name, IntegerArgumentType.integer());
        } else if (param.type == Long.class || param.type == long.class) {
            return Commands.argument(name, LongArgumentType.longArg());
        } else if (param.greedy) {
            return Commands.argument(name, StringArgumentType.greedyString());
        } else if (param.type == BigDecimal.class) {
            // A plain word keeps the command tree serializable to vanilla clients; BigDecimalResolver
            // still does the amount parsing and friendly validation on the server.
            return Commands.argument(name, StringArgumentType.word());
        } else {
            return Commands.argument(name, StringArgumentType.word());
        }
    }

    private static ArgKind argKindOf(Param param) {
        if (param.type == Integer.class || param.type == int.class) return ArgKind.INTEGER;
        if (param.type == Long.class || param.type == long.class) return ArgKind.LONG;
        if (param.greedy) return ArgKind.GREEDY;
        if (param.type == BigDecimal.class) return ArgKind.BIG_DECIMAL;
        return ArgKind.WORD;
    }

    SuggestionProvider<CommandSourceStack> createArgumentSuggestionProvider(Param param) {
        return (context, builder) -> {
            CommandSourceStack sender = context.getSource();
            String input = builder.getRemaining();

            @SuppressWarnings("unchecked")
            ParameterResolver<Object> resolver = (ParameterResolver<Object>) resolverLookup.apply(param.type);

            List<String> suggestions = (resolver != null)
                    ? resolver.suggestions(input, sender)
                    : List.of();

            if (suggestions.isEmpty() && (providers.isEmpty() || resolver != null)) {
                builder.suggest(param.optional ? "[" + param.name + "]" : "<" + param.name + ">");
            } else {
                for (String s : suggestions) builder.suggest(s);
            }
            return builder.buildFuture();
        };
    }
}
