package io.paradaux.hibernia.framework.commander;

import com.google.inject.Inject;
import com.google.inject.Injector;
import com.google.inject.Singleton;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.paradaux.hibernia.framework.commander.annotations.*;
import io.paradaux.hibernia.framework.commander.resolvers.BigDecimalResolver;
import io.paradaux.hibernia.framework.commander.resolvers.BooleanResolver;
import io.paradaux.hibernia.framework.commander.resolvers.IntegerResolver;
import io.paradaux.hibernia.framework.commander.resolvers.LongResolver;
import io.paradaux.hibernia.framework.commander.resolvers.StringResolver;
import io.paradaux.hibernia.framework.commander.spi.CommandHandler;
import io.paradaux.hibernia.framework.commander.spi.ParameterResolver;
import io.paradaux.hibernia.framework.exceptions.BadCommandException;
import io.paradaux.hibernia.framework.exceptions.ConflictException;
import io.paradaux.hibernia.framework.exceptions.ExceedsLimitException;
import io.paradaux.hibernia.framework.exceptions.NoPermissionException;
import io.paradaux.hibernia.framework.exceptions.NotFoundException;
import io.paradaux.hibernia.framework.platform.HiberniaMod;
import io.paradaux.hibernia.framework.platform.HiberniaScheduler;
import io.paradaux.hibernia.framework.platform.PermissionChecker;
import lombok.extern.slf4j.Slf4j;
import net.kyori.adventure.text.Component;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Central manager for registering and dispatching framework commands on NeoForge.
 * Route annotations, validation, resolvers and error rendering are unchanged from
 * the Paper framework; registration hooks {@code RegisterCommandsEvent} and dispatch
 * uses Brigadier's {@link CommandSourceStack}.
 */
@Singleton
@Slf4j
public class CommandManager {

    public static final String KEY_NO_PERMISSION    = "hibernia.error.no-permission";
    public static final String KEY_INVALID_ARGUMENT = "hibernia.error.invalid-argument";
    public static final String KEY_BAD_COMMAND      = "hibernia.error.bad-command";
    public static final String KEY_NOT_FOUND        = "hibernia.error.not-found";
    public static final String KEY_CONFLICT         = "hibernia.error.conflict";
    public static final String KEY_EXCEEDS_LIMIT    = "hibernia.error.exceeds-limit";
    public static final String KEY_INTERNAL         = "hibernia.error.internal";

    private static final ParameterResolver<?> NO_RESOLVER = new ParameterResolver<>() {
        public Class<Object> type() { return Object.class; }
        public Optional<Object> resolve(String token, CommandSourceStack sender) { return Optional.empty(); }
    };

    private final HiberniaMod mod;
    private final HiberniaScheduler scheduler;
    private final PermissionChecker permissions;
    private final Set<CommandHandler> handlers;
    private final Map<Class<?>, ParameterResolver<?>> resolvers = new ConcurrentHashMap<>();
    private final Map<Class<?>, ParameterResolver<?>> resolverCache = new ConcurrentHashMap<>();

    private final RouteBinder routeBinder = new RouteBinder();
    private final CommandTreeBuilder treeBuilder;
    private final ErrorRenderer errorRenderer;

    private final Map<String, Long> routeCounts = new ConcurrentHashMap<>();
    private volatile List<RouteInfo> routeIndex = List.of();

    @Inject
    public CommandManager(HiberniaMod mod, Set<CommandHandler> handlers,
                          Set<ParameterResolver<?>> resolverSet, Injector injector,
                          HiberniaScheduler scheduler, PermissionChecker permissions) {
        this.mod = mod;
        this.scheduler = scheduler;
        this.permissions = permissions;
        this.handlers = handlers;
        resolverSet.forEach(r -> resolvers.put(r.type(), r));
        registerResolver(new StringResolver());
        registerResolver(new IntegerResolver());
        registerResolver(new LongResolver());
        registerResolver(new BigDecimalResolver());
        registerResolver(new BooleanResolver());

        this.treeBuilder = new CommandTreeBuilder(mod, permissions, this::resolverFor, this::executeBinding);
        this.errorRenderer = new ErrorRenderer(mod, injector, scheduler);
    }

    @Inject(optional = true)
    void configureSuggestions(@com.google.inject.name.Named("hibernia.suggestions")
                              Map<String, SuggestionProvider<CommandSourceStack>> providers) {
        treeBuilder.configureSuggestions(providers);
    }

    /**
     * Hook the NeoForge command-registration event. The command tree is built when
     * the server constructs its dispatcher, so handlers only need to be in the
     * injector before that event fires.
     */
    public void registerAll() {
        NeoForge.EVENT_BUS.addListener(this::onRegisterCommands);
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        Map<String, RootSpec> roots = new LinkedHashMap<>();
        List<RouteInfo> index = new ArrayList<>();

        List<CommandHandler> ordered = handlers.stream()
                .sorted(Comparator.comparing(h -> h.getClass().getName()))
                .toList();

        for (CommandHandler handler : ordered) {
            try {
                registerHandler(roots, index, handler);
            } catch (Exception e) {
                mod.logger().log(Level.SEVERE,
                        "Skipping command handler " + handler.getClass().getName() + ": " + e.getMessage(), e);
            }
        }

        for (RootSpec spec : roots.values()) {
            if (!spec.openAccess && !spec.classPerms.isEmpty()) {
                Set<String> perms = Set.copyOf(spec.classPerms);
                spec.builder.requires(src -> perms.stream().anyMatch(p -> permissions.has(src, p)));
            }
            event.getDispatcher().register(spec.builder);
        }

        this.routeIndex = List.copyOf(index);
    }

    public Map<String, Long> routeUsage() {
        return Map.copyOf(routeCounts);
    }

    public List<RouteInfo> routeIndex() {
        return routeIndex;
    }

    private void registerHandler(Map<String, RootSpec> roots, List<RouteInfo> index, CommandHandler handler) {
        Class<?> clazz = handler.getClass();
        Command cmdAnn = clazz.getAnnotation(Command.class);
        if (cmdAnn == null) {
            mod.logger().warning("CommandHandler " + clazz.getName()
                    + " is bound but has no @Command annotation; nothing to register.");
            return;
        }

        String classPerm = Optional.ofNullable(clazz.getAnnotation(Permission.class))
                .map(Permission::value).orElse(null);

        List<Method> routeMethods = Arrays.stream(clazz.getDeclaredMethods())
                .filter(m -> m.getAnnotationsByType(Route.class).length > 0)
                .sorted(Comparator.comparing(Method::toGenericString))
                .toList();
        if (routeMethods.isEmpty()) {
            mod.logger().warning("@Command class " + clazz.getName() + " declares no @Route methods.");
            return;
        }

        List<RouteBinding> bindings = new ArrayList<>();
        for (Method method : routeMethods) {
            for (Route route : method.getAnnotationsByType(Route.class)) {
                bindings.add(routeBinder.bind(handler, method, route, classPerm));
            }
        }

        for (String rootLabel : cmdAnn.value()) {
            RootSpec spec = roots.computeIfAbsent(rootLabel.toLowerCase(Locale.ROOT),
                    k -> new RootSpec(Commands.literal(k)));
            if (classPerm == null) {
                spec.openAccess = true;
            } else {
                spec.classPerms.add(classPerm);
            }
            if (spec.description.isEmpty() && !cmdAnn.description().isEmpty()) {
                spec.description = cmdAnn.description();
            }

            Map<String, String> staged = new LinkedHashMap<>();
            Map<String, ArgKind> stagedKinds = new LinkedHashMap<>();
            for (RouteBinding b : bindings) {
                treeBuilder.checkConflicts(spec, staged, stagedKinds, b, rootLabel);
            }
            spec.routesSeen.putAll(staged);
            spec.argKinds.putAll(stagedKinds);

            Set<Method> shown = new HashSet<>();
            for (RouteBinding b : bindings) {
                treeBuilder.warnOnAmbiguousSiblings(spec, b, rootLabel);
                if (b.path.isEmpty()) {
                    spec.builder.executes(ctx -> executeBinding(ctx, b));
                } else {
                    treeBuilder.addSegments(spec.builder, b, 0, classPerm, spec.descendants, cmdAnn.value());
                }
                index.add(new RouteInfo(rootLabel, b.rawPattern, b.description, b.permission, b.async, !shown.add(b.method),
                        sender -> b.visible(sender, classPerm, permissions)));
            }
        }
    }

    private int executeBinding(CommandContext<CommandSourceStack> context, RouteBinding binding) {
        CommandSourceStack sender = context.getSource();

        if (binding.permission != null && !permissions.has(sender, binding.permission)) {
            errorRenderer.noPermission(sender);
            return 0;
        }

        Runnable task = () -> {
            try {
                Object[] invokeArgs = extractArguments(context, binding, sender);
                routeCounts.merge(binding.describe(), 1L, Long::sum);
                binding.method.invoke(binding.instance, invokeArgs);
            } catch (IllegalArgumentException iae) {
                errorRenderer.invalidArgument(sender, iae);
            } catch (InvocationTargetException ite) {
                errorRenderer.handleInvocationFailure(sender, ite.getTargetException(), binding.describe());
            } catch (Exception e) {
                errorRenderer.internalError(sender);
                mod.logger().log(Level.SEVERE,
                        "Command dispatch failed for " + binding.describe(), e);
            }
        };

        if (binding.async) {
            scheduler.runAsync(task);
        } else {
            task.run();
        }

        return 1;
    }

    private Object[] extractArguments(CommandContext<CommandSourceStack> context, RouteBinding binding,
                                      CommandSourceStack sender) throws Exception {
        List<Object> values = new ArrayList<>();

        for (Param param : binding.params) {
            if (param.sender) {
                values.add(injectSender(param.type, sender));
            } else {
                String argName = null;
                for (Segment seg : binding.path) {
                    if (!seg.literal() && seg.token().equals(param.name)) {
                        argName = seg.token();
                        break;
                    }
                }

                if (argName != null) {
                    try {
                        Object rawValue = context.getArgument(argName, Object.class);

                        if (!param.sanitize && param.type == String.class) {
                            String stringValue = rawValue.toString();
                            if (stringValue.isBlank()) {
                                throw new IllegalArgumentException("Invalid " + param.name + ": blank value");
                            }
                            values.add(stringValue);
                        } else {
                            @SuppressWarnings("unchecked")
                            ParameterResolver<Object> resolver = (ParameterResolver<Object>) resolverFor(param.type);

                            if (resolver != null) {
                                String stringValue = rawValue.toString();
                                values.add(resolver.resolve(stringValue, sender)
                                        .orElseThrow(() -> new IllegalArgumentException("Invalid " + param.name + ": " + stringValue)));
                            } else if (param.type == Integer.class || param.type == int.class
                                    || param.type == Long.class || param.type == long.class) {
                                values.add(rawValue);
                            } else {
                                values.add(rawValue.toString());
                            }
                        }
                    } catch (IllegalArgumentException e) {
                        if (param.optional) {
                            values.add(resolveDefault(param, sender));
                        } else {
                            throw e;
                        }
                    }
                } else if (param.optional) {
                    values.add(resolveDefault(param, sender));
                } else {
                    throw new IllegalArgumentException("Missing required argument: " + param.name);
                }
            }
        }

        return values.toArray();
    }

    private void registerResolver(ParameterResolver<?> r) {
        resolvers.putIfAbsent(r.type(), r);
    }

    private ParameterResolver<?> resolverFor(Class<?> type) {
        ParameterResolver<?> cached = resolverCache.computeIfAbsent(type, this::computeResolver);
        return cached == NO_RESOLVER ? null : cached;
    }

    private ParameterResolver<?> computeResolver(Class<?> type) {
        ParameterResolver<?> direct = resolvers.get(type);
        if (direct != null) return direct;

        Class<?> wrapper = primitiveWrapper(type);
        if (wrapper != null) {
            ParameterResolver<?> wrapped = resolvers.get(wrapper);
            if (wrapped != null) return wrapped;
        }

        ParameterResolver<?> best = null;
        Class<?> bestKey = null;
        for (Map.Entry<Class<?>, ParameterResolver<?>> entry : resolvers.entrySet()) {
            Class<?> key = entry.getKey();
            if (key.isAssignableFrom(type) && (bestKey == null || bestKey.isAssignableFrom(key))) {
                best = entry.getValue();
                bestKey = key;
            }
        }
        return best != null ? best : NO_RESOLVER;
    }

    @SuppressWarnings("unchecked")
    private Object resolveDefault(Param param, CommandSourceStack sender) throws Exception {
        Class<?> type = param.type;
        String defaultValue = param.defaultValue == null ? null : param.defaultValue.toString();

        if (OptionalArg.SENDER.equals(defaultValue)) {
            if (RouteBinding.senderTypeMatches(type, sender)) {
                return type.isInstance(sender) ? type.cast(sender) : sender.getPlayer();
            }
            throw new IllegalArgumentException(
                    "This command can only default to the sender when run by a " + type.getSimpleName()
                            + "; specify <" + param.name + "> explicitly");
        }
        if (defaultValue == null || (defaultValue.isEmpty() && type != String.class)) {
            return type == String.class ? defaultValue : null;
        }
        if (type == String.class) {
            return defaultValue;
        }

        ParameterResolver<Object> resolver = (ParameterResolver<Object>) resolverFor(type);
        if (resolver != null) {
            return resolver.resolve(defaultValue, sender).orElseThrow(() ->
                    new IllegalArgumentException("Invalid default for " + param.name + ": " + defaultValue));
        }
        try {
            if (type == Integer.class || type == int.class) return Integer.parseInt(defaultValue);
            if (type == Long.class || type == long.class)   return Long.parseLong(defaultValue);
            if (type == Double.class || type == double.class) return Double.parseDouble(defaultValue);
            if (type == Boolean.class || type == boolean.class) return Boolean.parseBoolean(defaultValue);
        } catch (NumberFormatException ignored) {
        }
        return defaultValue;
    }

    private static Class<?> primitiveWrapper(Class<?> primitive) {
        if (!primitive.isPrimitive()) return null;
        if (primitive == boolean.class) return Boolean.class;
        if (primitive == int.class)     return Integer.class;
        if (primitive == long.class)    return Long.class;
        if (primitive == double.class)  return Double.class;
        if (primitive == float.class)   return Float.class;
        if (primitive == short.class)   return Short.class;
        if (primitive == byte.class)    return Byte.class;
        if (primitive == char.class)    return Character.class;
        return null;
    }

    private Object injectSender(Class<?> type, CommandSourceStack sender) {
        if (type.isInstance(sender)) {
            return type.cast(sender);
        }
        if (type == ServerPlayer.class || type.isAssignableFrom(ServerPlayer.class)) {
            ServerPlayer player = sender.getPlayer();
            if (player != null) {
                return player;
            }
        }
        throw new IllegalArgumentException("Sender must be " + type.getSimpleName());
    }

    private RouteBinding bindRoute(Object instance, Method m, Route r, String classPerm) {
        return routeBinder.bind(instance, m, r, classPerm);
    }

    private Param findParamByName(List<Param> params, String name) {
        return RouteBinder.findParamByName(params, name);
    }

    private void addSegments(ArgumentBuilder<CommandSourceStack, ?> parent,
                             RouteBinding binding, int depth, String classPerm) {
        treeBuilder.addSegments(parent, binding, depth, classPerm);
    }

    private RequiredArgumentBuilder<CommandSourceStack, ?> createArgumentBuilder(String name, Param param) {
        return treeBuilder.createArgumentBuilder(name, param);
    }

    private SuggestionProvider<CommandSourceStack> createArgumentSuggestionProvider(Param param) {
        return treeBuilder.createArgumentSuggestionProvider(param);
    }

    private void safeMsg(CommandSourceStack sender, Component msg) {
        errorRenderer.safeMsg(sender, msg);
    }
}
