package io.paradaux.hibernia.framework.configurator;

import io.paradaux.hibernia.framework.configurator.annotations.ConfigurationValue;
import io.paradaux.hibernia.framework.platform.HiberniaMod;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;

public class ConfigurationProcessor {

    private final HiberniaMod mod;

    public ConfigurationProcessor(HiberniaMod mod) {
        this.mod = mod;
    }

    /** Process all annotated fields in the target object against the supplied config snapshot. */
    public void process(Object target, YamlConfig config) {
        Class<?> clazz = target.getClass();
        Field[] fields = clazz.getDeclaredFields();

        Arrays.stream(fields)
                .filter(field -> field.isAnnotationPresent(ConfigurationValue.class))
                .forEach(field -> {
                    ConfigurationValue annotation = field.getAnnotation(ConfigurationValue.class);
                    String path = annotation.path();
                    String defaultValue = annotation.defaultValue();

                    try {
                        boolean accessible = field.trySetAccessible();
                        if (!accessible) {
                            mod.logger().warning("Cannot access field: " + field.getName() + " - skipping");
                            return;
                        }
                        if (Modifier.isFinal(field.getModifiers())) {
                            mod.logger().warning("Cannot inject config into final field: " + field.getName());
                            return;
                        }
                        Object value = getConfigValue(config, path, defaultValue, field.getType());
                        if (value != null) {
                            field.set(target, value);
                        }
                    } catch (Exception e) {
                        mod.logger().log(Level.WARNING,
                                "Failed to inject config value '" + path + "' into "
                                        + clazz.getSimpleName() + "." + field.getName() + ": " + e.getMessage(), e);
                    }
                });
    }

    @SuppressWarnings("unchecked")
    private Object getConfigValue(YamlConfig config, String path, String defaultValue, Class<?> type) {
        if (!config.contains(path) && defaultValue.isEmpty()) {
            mod.logger().warning("Configuration path not found: " + path);
            return null;
        }

        if (type == String.class) {
            return config.getString(path, defaultValue);
        } else if (type == int.class || type == Integer.class) {
            return config.contains(path) ? config.getInt(path) : Integer.parseInt(defaultValue);
        } else if (type == boolean.class || type == Boolean.class) {
            return config.contains(path) ? config.getBoolean(path) : Boolean.parseBoolean(defaultValue);
        } else if (type == double.class || type == Double.class) {
            return config.contains(path) ? config.getDouble(path) : Double.parseDouble(defaultValue);
        } else if (type == float.class || type == Float.class) {
            return config.contains(path) ? (float) config.getDouble(path) : Float.parseFloat(defaultValue);
        } else if (type == long.class || type == Long.class) {
            return config.contains(path) ? config.getLong(path) : Long.parseLong(defaultValue);
        } else if (type == BigDecimal.class) {
            return parseBigDecimal(config, path, defaultValue);
        } else if (type == List.class) {
            return config.getStringList(path);
        } else if (type.isEnum()) {
            String value = config.getString(path, defaultValue);
            try {
                return Enum.valueOf((Class<Enum>) type, value);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Invalid value '" + value + "' for " + path
                        + "; expected one of " + Arrays.toString(type.getEnumConstants()));
            }
        }
        return config.get(path);
    }

    private BigDecimal parseBigDecimal(YamlConfig config, String path, String defaultValue) {
        String raw;
        if (config.contains(path)) {
            Object value = config.get(path);
            raw = value == null ? defaultValue : value.toString();
        } else {
            raw = defaultValue;
        }
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid BigDecimal value '" + raw + "' for " + path);
        }
    }
}
