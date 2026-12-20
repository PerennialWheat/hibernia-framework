package io.paradaux.hibernia.framework.configurator;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal Bukkit-free YAML configuration view with Bukkit-compatible path
 * accessors ({@code database.host}, sections, scalar coercion, string lists).
 */
public final class YamlConfig {

    private final Map<String, Object> section;

    private YamlConfig(Map<String, Object> section) {
        this.section = section;
    }

    public static YamlConfig empty() {
        return new YamlConfig(new LinkedHashMap<>());
    }

    public static YamlConfig load(Path file) throws IOException {
        LoaderOptions options = new LoaderOptions();
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Object loaded = yaml.load(reader);
            if (loaded == null) {
                return empty();
            }
            if (!(loaded instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("Top-level YAML document in " + file + " must be a mapping");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> normalized = (Map<String, Object>) normalize(map);
            return new YamlConfig(normalized);
        }
    }

    private static Object normalize(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> normalized = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() == null) continue;
                normalized.put(String.valueOf(entry.getKey()), normalize(entry.getValue()));
            }
            return normalized;
        }
        if (value instanceof List<?> list) {
            List<Object> normalized = new ArrayList<>(list.size());
            for (Object item : list) {
                normalized.add(normalize(item));
            }
            return normalized;
        }
        return value;
    }

    public boolean contains(String path) {
        return resolve(path) != null;
    }

    public Object get(String path) {
        return resolve(path);
    }

    public Object get(String path, Object defaultValue) {
        Object value = resolve(path);
        return value != null ? value : defaultValue;
    }

    private Object resolve(String path) {
        if (path == null || path.isEmpty()) {
            return section;
        }
        Object current = section;
        for (String part : path.split("\\.")) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(part);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    public String getString(String path) {
        return getString(path, null);
    }

    @SuppressWarnings("unchecked")
    public String getString(String path, String defaultValue) {
        Object value = resolve(path);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Map<?, ?> || value instanceof List<?>) {
            return defaultValue;
        }
        return String.valueOf(value);
    }

    public int getInt(String path) {
        return getInt(path, 0);
    }

    public int getInt(String path, int defaultValue) {
        Long value = asLong(resolve(path));
        return value == null ? defaultValue : value.intValue();
    }

    public long getLong(String path) {
        return getLong(path, 0L);
    }

    public long getLong(String path, long defaultValue) {
        Long value = asLong(resolve(path));
        return value == null ? defaultValue : value;
    }

    public double getDouble(String path) {
        return getDouble(path, 0.0d);
    }

    public double getDouble(String path, double defaultValue) {
        Double value = asDouble(resolve(path));
        return value == null ? defaultValue : value;
    }

    public boolean getBoolean(String path) {
        return getBoolean(path, false);
    }

    public boolean getBoolean(String path, boolean defaultValue) {
        Object value = resolve(path);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.doubleValue() != 0.0d;
        }
        if (value instanceof String string) {
            return Boolean.parseBoolean(string.trim());
        }
        return defaultValue;
    }

    public List<String> getStringList(String path) {
        Object value = resolve(path);
        if (!(value instanceof List<?> list)) {
            return Collections.emptyList();
        }
        List<String> result = new ArrayList<>(list.size());
        for (Object item : list) {
            if (item != null) {
                result.add(String.valueOf(item));
            }
        }
        return List.copyOf(result);
    }

    public YamlConfig getConfigurationSection(String path) {
        Object value = resolve(path);
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getKey() != null) {
                    copy.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            }
            return new YamlConfig(copy);
        }
        return null;
    }

    /** Direct child keys of this view (shallow), matching Bukkit's {@code getKeys(false)}. */
    public java.util.Set<String> getKeys(boolean deep) {
        if (!deep) {
            return Collections.unmodifiableSet(section.keySet());
        }
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
        collectKeys(section, "", keys);
        return keys;
    }

    private static void collectKeys(Map<String, Object> map, String prefix, java.util.Set<String> out) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            out.add(key);
            if (entry.getValue() instanceof Map<?, ?> nested) {
                @SuppressWarnings("unchecked")
                Map<String, Object> cast = (Map<String, Object>) nested;
                collectKeys(cast, key, out);
            }
        }
    }

    private static Long asLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String string) {
            try {
                return Long.parseLong(string.trim());
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        return null;
    }

    private static Double asDouble(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String string) {
            try {
                return Double.parseDouble(string.trim());
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        return null;
    }
}
