package io.paradaux.hibernia.framework.configurator;

import com.google.inject.Singleton;
import io.paradaux.hibernia.framework.configurator.annotations.ConfigurationComponent;
import io.paradaux.hibernia.framework.platform.HiberniaMod;
import org.reflections.Reflections;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

/**
 * NeoForge port of the framework configuration loader: scans
 * {@code @ConfigurationComponent} classes, injects their {@code @ConfigurationValue}
 * fields from the mod's {@code config.yml} (SnakeYAML-backed) and exposes an
 * atomically-swapped component snapshot.
 */
@Singleton
public class ConfigurationLoader {

    private final HiberniaMod mod;
    private final ConfigurationProcessor processor;
    private final List<Class<?>> componentClasses = new ArrayList<>();
    private volatile YamlConfig config;
    private volatile Map<Class<?>, Object> components = Map.of();

    public ConfigurationLoader(HiberniaMod mod) {
        this.mod = mod;
        this.processor = new ConfigurationProcessor(mod);
        mod.saveResourceIfAbsent("config.yml");
        this.config = readConfig();
    }

    private YamlConfig readConfig() {
        try {
            return YamlConfig.load(mod.dataPath("config.yml"));
        } catch (IOException | RuntimeException e) {
            mod.logger().log(Level.SEVERE, "Failed to load config.yml; using empty configuration", e);
            return YamlConfig.empty();
        }
    }

    /** Strictly parse config.yml from disk; throws with a descriptive message on failure. */
    public YamlConfig readConfigStrict() {
        try {
            return YamlConfig.load(mod.dataPath("config.yml"));
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException("Cannot reload config.yml: " + e.getMessage(), e);
        }
    }

    public YamlConfig config() {
        return config;
    }

    public ConfigurationProcessor processor() {
        return processor;
    }

    /** Swap the live config snapshot. Callers re-process existing components after this. */
    public void setConfig(YamlConfig newConfig) {
        this.config = newConfig;
    }

    /**
     * Scan a package for components. Development convenience only: under the
     * NeoForge transforming class loader Reflections cannot enumerate mod jar URLs,
     * so NeoForge mods should use {@link #loadComponent(Class)} (or
     * {@code HiberniaModule.Builder#configurationComponents}) instead.
     */
    public void scanPackage(String packageName) {
        Reflections reflections = new Reflections(packageName);
        Set<Class<?>> componentClasses = reflections.getTypesAnnotatedWith(ConfigurationComponent.class);
        for (Class<?> componentClass : componentClasses) {
            loadComponent(componentClass);
        }
    }

    /** Explicitly register and instantiate one {@code @ConfigurationComponent} class. */
    public void loadComponent(Class<?> componentClass) {
        try {
            Object instance = instantiate(componentClass);
            processor.process(instance, config);
            Map<Class<?>, Object> updated = new LinkedHashMap<>(components);
            updated.put(componentClass, instance);
            if (!this.componentClasses.contains(componentClass)) {
                this.componentClasses.add(componentClass);
            }
            this.components = Map.copyOf(updated);
        } catch (Exception e) {
            mod.logger().log(Level.SEVERE,
                    "Failed to instantiate component: " + componentClass.getName(), e);
        }
    }

    public <T> T getComponent(Class<T> componentClass) {
        Object component = components.get(componentClass);
        if (component == null) {
            throw new IllegalStateException("No @ConfigurationComponent loaded for "
                    + componentClass.getName() + " — check that scanPackage(...) covers its package"
                    + " and that it instantiated without errors (see startup log).");
        }
        return componentClass.cast(component);
    }

    public Map<Class<?>, Object> getComponents() {
        return components;
    }

    /**
     * Re-read config.yml and re-process every live component instance in place
     * (so references injected into services observe the fresh values).
     */
    public void reload() {
        YamlConfig fresh = readConfigStrict();
        this.config = fresh;
        for (Object instance : components.values()) {
            processor.process(instance, fresh);
        }
    }

    private Object instantiate(Class<?> componentClass) throws Exception {
        Constructor<?> constructor = componentClass.getDeclaredConstructor();
        constructor.setAccessible(true);
        return constructor.newInstance();
    }
}
