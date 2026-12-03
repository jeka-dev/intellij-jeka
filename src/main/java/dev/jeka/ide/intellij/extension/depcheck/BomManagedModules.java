package dev.jeka.ide.intellij.extension.depcheck;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Computes the modules whose version a BOM manages, from its POM: its dependencyManagement entries, those inherited
 * from its parent POMs and those of the BOMs it imports, with their {@code ${...}} properties interpolated.
 */
final class BomManagedModules {

    /**
     * Fetches the content of a POM, or returns null when it can't be found or fetched.
     */
    interface PomSource {
        String fetch(String group, String name, String version);
    }

    private static final int MAX_DEPTH = 20;

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)}");

    private record Pom(Map<String, String> properties, Set<String> managed) {
    }

    private BomManagedModules() {
    }

    /**
     * Returns the {@code group:name} of the modules managed by the given BOM, or null when it can't be told
     * because a POM could not be fetched or read.
     */
    static Set<String> resolve(String group, String name, String version, PomSource source) {
        Pom pom = resolve(group, name, version, source, 0, new HashMap<>());
        return pom == null ? null : pom.managed();
    }

    /**
     * Tells whether the given POM is a BOM: pom-packaged with a dependencyManagement section.
     */
    static boolean isBom(String pomXml) {
        Element root = parse(pomXml);
        return root != null && "pom".equals(childText(root, "packaging"))
                && child(root, "dependencyManagement") != null;
    }

    private static Pom resolve(String group, String name, String version, PomSource source, int depth,
                               Map<String, Optional<Pom>> memo) {
        String key = group + ":" + name + ":" + version;
        if (memo.containsKey(key)) {  // already resolved, or a cycle
            return memo.get(key).orElse(null);
        }
        if (depth > MAX_DEPTH) {
            return null;
        }
        memo.put(key, Optional.empty());
        Pom result = doResolve(group, name, version, source, depth, memo);
        memo.put(key, Optional.ofNullable(result));
        return result;
    }

    private static Pom doResolve(String group, String name, String version, PomSource source, int depth,
                                 Map<String, Optional<Pom>> memo) {
        String xml = source.fetch(group, name, version);
        Element root = xml == null ? null : parse(xml);
        if (root == null) {
            return null;
        }
        Map<String, String> properties = new HashMap<>();
        Set<String> managed = new LinkedHashSet<>();
        Element parent = child(root, "parent");
        if (parent != null) {
            Pom parentPom = resolve(childText(parent, "groupId"), childText(parent, "artifactId"),
                    childText(parent, "version"), source, depth + 1, memo);
            if (parentPom == null) {
                return null;
            }
            properties.putAll(parentPom.properties());
            managed.addAll(parentPom.managed());
        }
        Element propertiesElement = child(root, "properties");
        if (propertiesElement != null) {
            for (Element property : children(propertiesElement)) {
                properties.put(property.getTagName(), property.getTextContent().trim());
            }
        }
        properties.put("project.groupId", group);
        properties.put("project.artifactId", name);
        properties.put("project.version", version);

        Element dependencyManagement = child(root, "dependencyManagement");
        Element dependencies = dependencyManagement == null ? null : child(dependencyManagement, "dependencies");
        if (dependencies != null) {
            for (Element dependency : children(dependencies)) {
                String depGroup = interpolate(childText(dependency, "groupId"), properties);
                String depName = interpolate(childText(dependency, "artifactId"), properties);
                if (depGroup == null || depName == null) {
                    continue;
                }
                boolean importedBom = "import".equals(childText(dependency, "scope"))
                        && "pom".equals(childText(dependency, "type"));
                if (importedBom) {
                    String depVersion = interpolate(childText(dependency, "version"), properties);
                    Pom imported = depVersion == null ? null
                            : resolve(depGroup, depName, depVersion, source, depth + 1, memo);
                    if (imported == null) {
                        return null;
                    }
                    managed.addAll(imported.managed());
                } else {
                    managed.add(depGroup + ":" + depName);
                }
            }
        }
        return new Pom(properties, managed);
    }

    // Returns null when a placeholder can't be resolved.
    static String interpolate(String value, Map<String, String> properties) {
        if (value == null) {
            return null;
        }
        String result = value;
        for (int i = 0; i < 10 && result.contains("${"); i++) {
            Matcher matcher = PLACEHOLDER.matcher(result);
            StringBuilder sb = new StringBuilder();
            while (matcher.find()) {
                String replacement = properties.get(matcher.group(1));
                if (replacement == null) {
                    return null;
                }
                matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
            }
            matcher.appendTail(sb);
            result = sb.toString();
        }
        return result.contains("${") ? null : result;
    }

    private static Element parse(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            return builder.parse(new InputSource(new StringReader(xml))).getDocumentElement();
        } catch (Exception e) {
            return null;
        }
    }

    private static List<Element> children(Element element) {
        List<Element> result = new ArrayList<>();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            if (nodes.item(i).getNodeType() == Node.ELEMENT_NODE) {
                result.add((Element) nodes.item(i));
            }
        }
        return result;
    }

    private static Element child(Element element, String name) {
        return children(element).stream()
                .filter(child -> name.equals(child.getTagName()))
                .findFirst()
                .orElse(null);
    }

    private static String childText(Element element, String name) {
        Element child = child(element, name);
        return child == null ? null : child.getTextContent().trim();
    }
}
