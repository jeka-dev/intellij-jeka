package dev.jeka.ide.intellij.extension.autocompletion;

import com.intellij.codeInsight.completion.CompletionResultSet;
import com.intellij.codeInsight.completion.CompletionSorter;
import com.intellij.codeInsight.completion.InsertHandler;
import com.intellij.codeInsight.completion.PrioritizedLookupElement;
import com.intellij.codeInsight.lookup.LookupElement;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.codeInsight.lookup.LookupElementWeigher;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.module.Module;
import dev.jeka.core.api.depmanagement.JkCoordinateSearch;
import dev.jeka.core.api.depmanagement.JkRepo;
import dev.jeka.core.api.depmanagement.JkRepoSet;
import dev.jeka.core.api.depmanagement.JkVersion;
import dev.jeka.core.api.utils.JkUtilsString;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.ModuleHelper;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.ExplorerTreeService;

import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.LinkedList;
import java.util.List;
import java.util.stream.Stream;

public class CompletionHelper {

    private static final Logger LOGGER = Logger.getInstance(ExplorerTreeService.class);


    /**
     * Deletes the rest of the coordinate after the inserted item, whether it is chosen with Enter or Tab.
     * Without it, completing in the middle of a coordinate keeps its tail, because IntelliJ's identifier
     * end stops at '-', '.' or ':'.
     */
    static final InsertHandler<LookupElement> REPLACE_COORDINATE_TAIL = (context, item) -> {
        Document document = context.getDocument();
        int tail = context.getTailOffset();
        int end = coordinateEnd(document.getCharsSequence(), tail);
        if (end > tail) {
            document.deleteString(tail, end);
        }
    };

    /** Returns the offset where the coordinate starting at or containing {@code from} ends. */
    static int coordinateEnd(CharSequence text, int from) {
        int i = from;
        while (i < text.length() && !Character.isWhitespace(text.charAt(i)) && text.charAt(i) != '"') {
            i++;
        }
        return i;
    }

    static List<LookupElementBuilder> replacingCoordinateTail(List<LookupElementBuilder> elements) {
        return elements.stream()
                .map(element -> element.withInsertHandler(REPLACE_COORDINATE_TAIL))
                .toList();
    }

    private static final String AT_POM = "@pom";

    /**
     * Returns {@code group:name:version@pom} when the prefix is a complete {@code group:name:version},
     * possibly followed by a partly typed {@code @pom}. Returns null otherwise.
     */
    static String atPomVariant(String prefix) {
        String base = prefix;
        int at = prefix.indexOf('@');
        if (at >= 0) {
            if (!AT_POM.startsWith(prefix.substring(at))) {
                return null;
            }
            base = prefix.substring(0, at);
        }
        String[] parts = base.split(":", -1);
        if (parts.length != 3 || Stream.of(parts).anyMatch(String::isBlank)) {
            return null;
        }
        return base + AT_POM;
    }

    /**
     * Finds the dependency suggestions for the given prefix, preceded by its {@code @pom} variant when it has one
     * and its version exists. A '@' can only start the {@code @pom} suffix, so no other suggestion is searched
     * in that case.
     */
    static List<LookupElementBuilder> findDependenciesVariantsWithAtPom(Module module, String prefix) {
        List<LookupElementBuilder> result = new LinkedList<>(prefix.contains("@")
                ? List.of()
                : findDependenciesVariants(module, prefix));
        String atPom = atPomVariant(prefix);
        if (atPom != null && versionExists(module, atPom.substring(0, atPom.length() - AT_POM.length()))) {
            result.add(0, LookupElementBuilder.create(atPom)
                    .withIcon(AllIcons.Nodes.PpLibFolder)
                    .withTailText("  Import as BOM", true));
        }
        return result;
    }

    // The suggestions are capped at the newest versions, so the full version list is queried.
    private static boolean versionExists(Module module, String coordinate) {
        int lastColon = coordinate.lastIndexOf(':');
        String moduleId = coordinate.substring(0, lastColon);
        String version = coordinate.substring(lastColon + 1);
        try {
            Path rootDir = ModuleHelper.getModuleDirPath(module);
            return JkExternalToolApi.getDownloadRepos(rootDir).findVersionsOf(moduleId).contains(version);
        } catch (RuntimeException e) {
            LOGGER.debug("Fail to fetch versions of " + moduleId, e);
            return false;
        }
    }

    static String trimmedPrefix(String fullText, int pos) {
        String separators = " \n";
        return prefix(fullText, pos, separators).trim();
    }

    static String trimmedFullLine(String fullText, int pos) {
        String separators = "\n";
        return prefix(fullText, pos, separators);
    }

    private static String prefix(String fullText, int pos, String separators) {
        int i = pos;
        for (; i >= 0; i--) {
            char c = fullText.charAt(i);
            if (separators.contains(Character.toString(c))) {
                break;
            }
        }
        return fullText.substring(Math.max(0, i), pos + 1);
    }

    static String lastCharOfPreviousLine(String fullText, int pos) {
        int i = pos;
        for (; i >= 0; i--) {
            char c = fullText.charAt(i);
            if ("\n".contains(Character.toString(c))) {
                break;
            }
        }
        if (i <= 0) {
            return "";
        }
        return fullText.substring(i-1, i);
    }

    static List<LookupElementBuilder> findVersions(Module module, String item)  {
        Path rootDir = ModuleHelper.getModuleDirPath(module);
        JkRepoSet repoSet = JkExternalToolApi.getDownloadRepos(rootDir);
        final List<String> suggests = repoSet.findVersionsOf(item);
        List<String> container = suggests.stream()
                .sorted(JkVersion.VERSION_COMPARATOR.reversed())
                .toList();
        List<LookupElementBuilder> result = new LinkedList<>();
        for (String fullResult : container ) {
            LookupElementBuilder lookupElementBuilder = LookupElementBuilder
                    .create(fullResult)
                    .withIcon(AllIcons.Nodes.PpLibFolder);
            result.add(lookupElementBuilder);
        }
        return result;
    }

    /**
     * Sorts versions from the newest. Maven metadata lists them in publication order, so that the patch
     * releases of older lines come after newer versions.
     */
    static List<String> newestFirst(List<String> versions) {
        return versions.stream().sorted(JkVersion.VERSION_COMPARATOR.reversed()).toList();
    }

    static List<LookupElementBuilder> findDependenciesVariants(Module module, String item) {
        Path rootDir = ModuleHelper.getModuleDirPath(module);
        JkRepoSet repoSet = JkExternalToolApi.getDownloadRepos(rootDir);
        List<String> suggests = new LinkedList<>();
        if (JkUtilsString.isBlank(item)) {
            suggests = popularGroups();
        } else {
            boolean versionSearch = isVersionSearch(item);
            for (JkRepo repo : repoSet.getRepos()) {
                try {
                    if (versionSearch) {
                        String moduleId = extractModuleId(item);
                        String base = versionSearchBase(item);
                        suggests = newestFirst(repo.findVersionsOf(moduleId)).stream()
                                .map(version -> base + version)
                                .toList();
                    } else {
                        suggests = JkCoordinateSearch.of(repo)
                                .setTimeout(10000)
                                .setGroupOrNameCriteria(item)
                                .search();
                    }
                    if (!suggests.isEmpty()) {
                        break;
                    }
                } catch (Exception e) {
                    LOGGER.debug("Fail to fetch dependencies for autocompletion proposal of " + item, e);
                }
            }

        }
        if (JkUtilsString.countOccurrence(item, ':') >= 2 && suggests.size() > 60) {  //limit versions count to 60
            suggests = suggests.subList(0, 60);
        }
        List<LookupElementBuilder> result = new LinkedList<>();
        for (String suggest : suggests) {
            LookupElementBuilder lookupElementBuilder = LookupElementBuilder
                    .create(suggest)
                    .withIcon(AllIcons.Nodes.PpLibFolder);
            result.add(lookupElementBuilder);
        }
        return result;
    }

    /**
     * Returns the result set for the given prefix, sorting its elements by their priority only (higher first),
     * so that the order given by the suggestions, such as versions from the newest, is kept.
     */
    static CompletionResultSet keepingOrder(CompletionResultSet resultSet, String prefix) {
        return keepingOrder(resultSet.withPrefixMatcher(prefix));
    }

    /**
     * Returns the result set, sorting its elements by their priority only (higher first).
     */
    static CompletionResultSet keepingOrder(CompletionResultSet resultSet) {
        CompletionSorter sorter = CompletionSorter.emptySorter().weigh(new LookupElementWeigher("jekaPriority") {
            @Override
            public Comparable<?> weigh(@NotNull LookupElement element) {
                PrioritizedLookupElement<?> prioritized = element.as(PrioritizedLookupElement.CLASS_CONDITION_KEY);
                return prioritized == null ? 0.0 : -prioritized.getPriority();
            }
        });
        return resultSet.withRelevanceSorter(sorter);
    }

    static void addElements(List<? extends LookupElement> result, List<? extends LookupElement> elements, int priority) {
        for (int i = 0; i < elements.size(); i++) {
            double finePriority = ((999d - i));
            double priorityDetail = priority + finePriority; // higher priority for first elements
            addElement(result, priorityDetail, elements.get(i));
        }
    }

    static List<LookupElementBuilder> prioritized(List<? extends LookupElement> elements, int priority) {
        List<LookupElementBuilder> result = new LinkedList<>();
        addElements(result, elements, priority);
        return result;
    }

    static void addElement(CompletionResultSet resultSet, int priority, LookupElement lookupElement) {
        resultSet.addElement(PrioritizedLookupElement.withPriority(lookupElement, priority));
    }

    static void addElement(List result, double priority, LookupElement lookupElement) {
        result.add(PrioritizedLookupElement.withPriority(lookupElement, priority));
    }

    static String cleanedPrefix(String fullLine, String prefix) {
        String propName = JkUtilsString.substringBeforeFirst(fullLine, "=");
        if (propName.isEmpty()) {
            return prefix;
        }
        boolean prefixStartsWithPropName =  prefix.startsWith(propName + "=") && !prefix.startsWith(" ");
        return  prefixStartsWithPropName ? JkUtilsString.substringAfterLast(prefix, propName + "=") : prefix;
    }

    private static List<String> popularGroups() {
        List<String> result = new LinkedList<>();
        result.add("dev.jeka:");
        Stream.of(
                "org.slf4j:",
                "com.google.guava:",
                "org.mockito:",
                "commons-io:",
                "ch.qos.logback:",
                "org.apache.commons:",
                "com.fasterxml.jackson.core:",
                "org.jetbrain.kotlin:",
                "com.google.code.gson:",
                "log4j:",
                "org.projectlombok:",
                "javax.servlet:",
                "org.assertj:",
                "commons-lang:",
                "org.springframework:",
                "commons-codec:",
                "org.junit.jupiter:",
                "org.junit.jupiter:junit-jupiter:",
                "org.junit.platform:junit-platform-launcher:",
                "commons-logging:",
                "org.springframework.boot:",
                "org.springframework.boot:spring-boot-dependencies::pom:",
                "com.h2database:",
                "org.junit:",
                "org.junit:junit-bom:"
        ).sorted().forEach(result::add);
        return result;
    }

    /**
     * Returns the part of a version search that precedes the version, e.g. {@code group:name:} for
     * {@code group:name:4.1}, so that a partly typed version is replaced rather than prepended.
     */
    static String versionSearchBase(String item) {
        return item.substring(0, item.lastIndexOf(':') + 1);
    }

    static boolean isVersionSearch(String item) {
        return JkUtilsString.countOccurrence(item, ':') >= 2;
    }

    private static String extractModuleId(String item) {
        int firstColonIndex = item.indexOf(':');
        int secondColonIndex = item.indexOf(':', firstColonIndex + 1);
        return item.substring(0, secondColonIndex);

    }
}
