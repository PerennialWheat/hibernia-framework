package io.paradaux.hibernia.framework.upgrade;

import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.representer.Representer;

import java.io.StringReader;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.Map;

/** Merge bundled settings at the YAML node level to retain comments and quoted scalars. */
public final class YamlDefaultsMerger {

    private YamlDefaultsMerger() {
    }

    /** Add missing keys only. Leave existing values (including nulls and lists) intact. */
    public static String merge(String onDiskYaml, String jarYaml) {
        LoaderOptions load = new LoaderOptions();
        load.setProcessComments(true);
        load.setAllowDuplicateKeys(false);
        DumperOptions dump = new DumperOptions();
        dump.setProcessComments(true);
        dump.setSplitLines(false);
        if (onDiskYaml.contains("\r\n")) {
            dump.setLineBreak(DumperOptions.LineBreak.WIN);
        }
        Yaml yaml = new Yaml(new SafeConstructor(load), new Representer(dump), dump, load);
        Node disk = yaml.compose(new StringReader(onDiskYaml));
        Node defaults = yaml.compose(new StringReader(jarYaml));
        if (!(defaults instanceof MappingNode source)) {
            return onDiskYaml;
        }
        if (disk == null) {
            yaml.load(jarYaml);
            return onDiskYaml + jarYaml;
        }
        if (!(disk instanceof MappingNode target) || !addMissing(target, source)) {
            return onDiskYaml;
        }
        StringWriter out = new StringWriter();
        yaml.serialize(target, out);
        String result = out.toString();
        yaml.load(result);
        return result;
    }

    private static boolean addMissing(MappingNode target, MappingNode source) {
        // Never change a shared anchor through one of its aliases.
        if (target.getAnchor() != null || target.isMerged()) {
            return false;
        }
        Map<String, Node> existing = new LinkedHashMap<>();
        for (var entry : target.getValue()) {
            existing.put(key(entry.getKeyNode()), entry.getValueNode());
        }
        boolean changed = false;
        for (var entry : source.getValue()) {
            Node current = existing.get(key(entry.getKeyNode()));
            if (current == null) {
                target.getValue().add(entry);
                changed = true;
            } else if (current instanceof MappingNode section && entry.getValueNode() instanceof MappingNode nested) {
                changed |= addMissing(section, nested);
            }
        }
        return changed;
    }

    private static String key(Node node) {
        if (node instanceof ScalarNode scalar && !Tag.MERGE.equals(node.getTag())) {
            return scalar.getValue();
        }
        throw new IllegalArgumentException("Expected a scalar configuration key");
    }
}
