package dev.jeka.ide.intellij.extension.depcheck;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The versions declared in the [version] section of jeka.project.deps files, as JeKa's {@code JkDependenciesTxt}
 * reads them: a coordinate declared as pom ({@code @pom} or {@code ::pom:}) imports a BOM, any other one sets
 * the version of its module, whose name may end with a '*' wildcard.
 *
 * @param modules          the module ids whose version is set
 * @param wildcardPrefixes the module id prefixes of wildcard entries, e.g. {@code org.foo:} for {@code org.foo:*}
 * @param boms             the imported BOMs
 * @param uncertain        true when an entry can't be read, e.g. because of a {@code ${...}} placeholder,
 *                         so that it may set any version
 */
record DeclaredVersions(Set<String> modules, List<String> wildcardPrefixes, List<Bom> boms, boolean uncertain) {

    private static final String AT_POM = "@pom";

    record Bom(String moduleId, String version) {
    }

    static DeclaredVersions parse(String depsFileText) {
        Set<String> modules = new HashSet<>();
        List<String> wildcardPrefixes = new ArrayList<>();
        List<Bom> boms = new ArrayList<>();
        boolean uncertain = false;
        for (DepsFileEntries.Entry entry : DepsFileEntries.of(depsFileText)) {
            String text = entry.text();
            if (!entry.inVersionSection() || text.startsWith("!") || text.startsWith("-")) {
                continue;
            }
            if (text.contains("${")) {
                uncertain = true;
                continue;
            }
            boolean atPom = text.endsWith(AT_POM);
            String base = atPom ? text.substring(0, text.length() - AT_POM.length()) : text;
            String[] parts = base.split(":", -1);
            if (parts.length < 3) {  // Rejected by JeKa
                continue;
            }
            String moduleId = parts[0] + ":" + parts[1];
            String version = parts[parts.length - 1];
            boolean pom = atPom || (parts.length == 5 && parts[3].equalsIgnoreCase("pom"));
            if (pom) {
                if (version.isBlank()) {
                    uncertain = true;
                } else {
                    boms.add(new Bom(moduleId, version));
                }
            } else if (parts[1].endsWith("*")) {
                wildcardPrefixes.add(moduleId.substring(0, moduleId.indexOf('*')));
            } else {
                modules.add(moduleId);
            }
        }
        return new DeclaredVersions(modules, wildcardPrefixes, boms, uncertain);
    }

    DeclaredVersions and(DeclaredVersions other) {
        Set<String> allModules = new HashSet<>(modules);
        allModules.addAll(other.modules);
        List<String> allPrefixes = new ArrayList<>(wildcardPrefixes);
        allPrefixes.addAll(other.wildcardPrefixes);
        List<Bom> allBoms = new ArrayList<>(boms);
        allBoms.addAll(other.boms);
        return new DeclaredVersions(allModules, allPrefixes, allBoms, uncertain || other.uncertain);
    }

    /**
     * Returns true when the version of the given module is set by a module or wildcard entry.
     */
    boolean sets(String moduleId) {
        return modules.contains(moduleId) || wildcardPrefixes.stream().anyMatch(moduleId::startsWith);
    }
}
