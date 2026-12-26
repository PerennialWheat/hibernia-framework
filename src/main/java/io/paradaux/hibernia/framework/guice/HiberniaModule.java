package io.paradaux.hibernia.framework.guice;

import com.google.inject.AbstractModule;
import com.google.inject.TypeLiteral;
import com.google.inject.multibindings.Multibinder;
import com.google.inject.name.Names;
import io.paradaux.hibernia.framework.commander.spi.CommandHandler;
import io.paradaux.hibernia.framework.commander.spi.ParameterResolver;
import io.paradaux.hibernia.framework.configurator.ConfigurationLoader;
import io.paradaux.hibernia.framework.i18n.Message;
import io.paradaux.hibernia.framework.platform.HiberniaMod;
import io.paradaux.hibernia.framework.platform.HiberniaScheduler;
import io.paradaux.hibernia.framework.platform.PermissionChecker;
import io.paradaux.hibernia.framework.upgrade.DefaultsReconciler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Framework-owned Guice module for NeoForge mods: binds the {@link HiberniaMod}
 * handle, {@link ConfigurationLoader} plus every discovered
 * {@code @ConfigurationComponent}, {@link Message}, scheduler, permission checker
 * and the command/resolver/listener multibinders.
 *
 * <p>Typical bootstrap:</p>
 * <pre>
 * HiberniaModule hibernia = HiberniaModule.forMod(mod)
 *         .scanConfiguration("net.example.myplugin.model.config")
 *         .handlers(EconomyCommands.class, AdminCommands.class)
 *         .resolvers(FirmPlayerResolver.class)
 *         .listeners(JoinListener.class)
 *         .defaultPermissions(Set.of("treasury.balance", "treasury.pay"))
 *         .build();
 * </pre>
 */
public final class HiberniaModule extends AbstractModule {

    private final HiberniaMod mod;
    private final ConfigurationLoader configurationLoader;
    private final List<Class<? extends CommandHandler>> handlers;
    private final List<Class<? extends ParameterResolver<?>>> resolvers;
    private final List<Class<?>> listeners;
    private final boolean bindMessage;
    private final PermissionChecker permissionChecker;

    private HiberniaModule(Builder builder) {
        this.mod = builder.mod;
        this.handlers = List.copyOf(builder.handlers);
        this.resolvers = List.copyOf(builder.resolvers);
        this.listeners = List.copyOf(builder.listeners);
        this.bindMessage = builder.bindMessage;
        this.permissionChecker = builder.permissionChecker != null
                ? builder.permissionChecker
                : PermissionChecker.defaults(builder.defaultPermissions);

        if (builder.reconcileDefaults) {
            DefaultsReconciler.reconcile(mod);
        }
        this.configurationLoader = new ConfigurationLoader(mod);
        builder.configurationPackages.forEach(configurationLoader::scanPackage);
        builder.configurationComponents.forEach(configurationLoader::loadComponent);
    }

    public static Builder forMod(HiberniaMod mod) {
        return new Builder(mod);
    }

    public HiberniaMod mod() {
        return mod;
    }

    public ConfigurationLoader configurationLoader() {
        return configurationLoader;
    }

    public <T> T configuration(Class<T> componentClass) {
        return configurationLoader.getComponent(componentClass);
    }

    @Override
    protected void configure() {
        bind(HiberniaMod.class).toInstance(mod);
        bind(ConfigurationLoader.class).toInstance(configurationLoader);

        for (Map.Entry<Class<?>, Object> entry : configurationLoader.getComponents().entrySet()) {
            bindComponent(entry.getKey(), entry.getValue());
        }

        if (bindMessage) {
            bind(Message.class).asEagerSingleton();
        }

        bind(HiberniaScheduler.class).in(com.google.inject.Singleton.class);
        bind(PermissionChecker.class).toInstance(permissionChecker);

        Multibinder<CommandHandler> handlerBinder = Multibinder.newSetBinder(binder(), CommandHandler.class);
        handlers.forEach(h -> handlerBinder.addBinding().to(h));

        Multibinder<ParameterResolver<?>> resolverBinder =
                Multibinder.newSetBinder(binder(), new TypeLiteral<ParameterResolver<?>>() {});
        resolvers.forEach(r -> resolverBinder.addBinding().to(r));

        @SuppressWarnings("unchecked")
        Class<Object>[] listenerClasses = listeners.toArray(new Class[0]);
        Multibinder<Object> listenerBinder =
                Multibinder.newSetBinder(binder(), Object.class, Names.named("hibernia.listeners"));
        for (Class<Object> listenerClass : listenerClasses) {
            listenerBinder.addBinding().to(listenerClass);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> void bindComponent(Class<T> key, Object value) {
        bind(key).toInstance((T) value);
    }

    /** Fluent configuration for {@link HiberniaModule}. */
    public static final class Builder {
        private final HiberniaMod mod;
        private final List<String> configurationPackages = new ArrayList<>();
        private final List<Class<?>> configurationComponents = new ArrayList<>();
        private final List<Class<? extends CommandHandler>> handlers = new ArrayList<>();
        private final List<Class<? extends ParameterResolver<?>>> resolvers = new ArrayList<>();
        private final List<Class<?>> listeners = new ArrayList<>();
        private final Set<String> defaultPermissions = new java.util.LinkedHashSet<>();
        private PermissionChecker permissionChecker;
        private boolean bindMessage = true;
        private boolean reconcileDefaults = true;

        private Builder(HiberniaMod mod) {
            this.mod = Objects.requireNonNull(mod, "mod");
        }

        public Builder scanConfiguration(String packageName) {
            configurationPackages.add(Objects.requireNonNull(packageName, "packageName"));
            return this;
        }

        /** Explicitly register {@code @ConfigurationComponent} classes (works under NeoForge's class loader). */
        public Builder configurationComponents(Class<?>... classes) {
            configurationComponents.addAll(List.of(classes));
            return this;
        }

        @SafeVarargs
        public final Builder handlers(Class<? extends CommandHandler>... classes) {
            handlers.addAll(List.of(classes));
            return this;
        }

        @SafeVarargs
        public final Builder resolvers(Class<? extends ParameterResolver<?>>... classes) {
            resolvers.addAll(List.of(classes));
            return this;
        }

        /** NeoForge listener classes (methods annotated with {@code @SubscribeEvent}) to register. */
        @SafeVarargs
        public final Builder listeners(Class<?>... classes) {
            listeners.addAll(List.of(classes));
            return this;
        }

        /** Permission nodes that non-op players hold by default (the old plugin.yml default:true nodes). */
        public Builder defaultPermissions(String... permissions) {
            defaultPermissions.addAll(List.of(permissions));
            return this;
        }

        public Builder permissions(PermissionChecker checker) {
            this.permissionChecker = Objects.requireNonNull(checker);
            return this;
        }

        /** Skip on-disk defaults upgrades for mods that manage their own settings. */
        public Builder withoutDefaultsReconciliation() {
            reconcileDefaults = false;
            return this;
        }

        public Builder withoutMessages() {
            this.bindMessage = false;
            return this;
        }

        public HiberniaModule build() {
            return new HiberniaModule(this);
        }
    }
}
