package dev.jeka.ide.intellij.extension.autocompletion;

import com.google.common.base.Strings;
import com.intellij.codeInsight.completion.*;
import com.intellij.codeInsight.lookup.LookupElement;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleUtil;
import com.intellij.patterns.ElementPattern;
import com.intellij.patterns.PatternCondition;
import com.intellij.patterns.PlatformPatterns;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.util.ProcessingContext;
import dev.jeka.core.api.depmanagement.JkRepoSet;
import dev.jeka.core.api.utils.JkUtilsString;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.JdksHelper;
import dev.jeka.ide.intellij.common.ModuleHelper;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import dev.jeka.ide.intellij.common.PsiHelper;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.BeanNode;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;

// see https://www.plugin-dev.com/intellij/custom-language/code-completion/
public class JekaPropertiesContributor extends CompletionContributor {

    public static final ElementPattern<PsiElement> JEKA_PROPERTY_FILE_PATTERN =
            PlatformPatterns.psiElement(PsiElement.class)
                .with(new PatternCondition<>("") {
                    @Override
                    public boolean accepts(@NotNull PsiElement psiElement, ProcessingContext context) {
                        PsiFile psiFile = psiElement.getContainingFile();
                        if (psiFile == null) {
                            return false;
                        }
                        return psiFile.getName().equals(JkConstants.PROPERTIES_FILE);
                    }
                });

    JekaPropertiesContributor() {
        extend(CompletionType.BASIC, JEKA_PROPERTY_FILE_PATTERN, new PropertyCompletionProvider());
    }

    private static class PropertyCompletionProvider extends CompletionProvider {

        private final Map<String, List<Entry>> keySuggests = new LinkedHashMap<>();

        private final Map<String, Function<Module, List<String>>> valueSuggests = new LinkedHashMap<>();

        @Override
        protected void addCompletions(@NotNull CompletionParameters parameters, @NotNull ProcessingContext context,
                                      @NotNull CompletionResultSet result) {

            if (parameters.isAutoPopup()) {
                return;  // only perform auto-completion on explicit crt+space
            }

            // Psi element of the cursor. Can be propertyKey, equals symbol or propertyValue
            PropertyContext propertyContext = new PropertyContext(parameters);
            int index = 1000;
            init(propertyContext.module);
            if (propertyContext.isCursorOnKey()) {
                handlePropertyKeySuggest(result, index, propertyContext);
            } else {
                handlePropertyValueSuggest(result, parameters, propertyContext);
            }
        }

        private void handlePropertyKeySuggest(@NotNull CompletionResultSet result, int index, PropertyContext propertyContext) {

            // Add suggest for top-level keys as jeka.java.version
            for (Entry entry : keySuggests.getOrDefault("", new LinkedList<>())) {
                CompletionHelper.addElement(result, index, LookupElementBuilder.create(entry.name)
                        .withTailText(entry.desc));
                index--;
            }

            // Add suggest for first level keys as jeka.repos...
            for (String keyPrefix : keySuggests.keySet()) {
                if (keyPrefix.isEmpty()) {
                    continue;
                }
                CompletionHelper.addElement(result, index, LookupElementBuilder.create(keyPrefix)
                        .withPresentableText(keyPrefix + "..."));
                index--;
            }

            // add key suggest as 'jeka.repos.download='
            for (String keyPrefix : keySuggests.keySet()) {
                if (propertyContext.getItemFullText().trim().startsWith(keyPrefix)) {
                    for (Entry entry : keySuggests.getOrDefault(keyPrefix, new LinkedList<>())) {
                        CompletionHelper.addElement(result, index, LookupElementBuilder.create(entry.name)
                                .withTailText(entry.desc));
                        index--;
                    }
                }
            }

            // add key suggest for KBeans as '@project.compilation.xxx='
            ModuleLookups moduleLookups = ModuleLookups.of(propertyContext.module);
            List<LookupElementBuilder> suggests = new LinkedList<>(moduleLookups.getKBeanLookups(false));
            if (propertyContext.prefix.trim().length() >= 2) {
                suggests.addAll(moduleLookups.getAllFieldsLookup());
            }

            String sanPrefix = propertyContext.prefix.contains(".") ?
                    JkUtilsString.substringBeforeLast(propertyContext.prefix, ".") : propertyContext.prefix;

            // add key suggests for multi-value keys
            suggests.addAll(moduleLookups.getMultivalueKeySuggests(propertyContext.prefix));

            // Add key suggest after multi-values
            suggests.addAll(moduleLookups.getSuggestPropAfterMultivalueKey(sanPrefix));

            ApplicationManager.getApplication().executeOnPooledThread(() -> {
                for (int i = 0; i < suggests.size(); i++) {
                    int priority = suggests.size() - i;
                    LookupElement prioritized = PrioritizedLookupElement.withPriority(suggests.get(i), priority);
                    result.withPrefixMatcher(propertyContext.prefix).addElement(prioritized);
                }
                result.stopHere();
            });

        }

        private void init(Module module) {
            suggestKey("", "jeka.version=", "Version of JeKa to use for this base dir");
            suggestKey("", "jeka.distrib.location=", "File system location of the JeKa distrib to use");
            suggestKey("", "jeka.kbean.default=", "KBean to use when omitting KBean prefixes");
            suggestKey("", "jeka.java.version=", "Java version to compile build and regular (e.g. 8, 11, 14, 17,...)");
            suggestKey("", "jeka.java.distrib=", "Java distrib (e.g. corretto, temurin, graalvm, ...)");
            suggestKey("", "jeka.kotlin.version=", "Kotlin version to compile build and regular code");
            suggestKey("", "jeka.classpath=", "Space separated list of dependencies to add to classpath");
            suggestKey("", "jeka.program.build=", "JeKa command to automatically build the project when direct execution is requested.");
            suggestKey("", "jeka.jdk.xx=", "Path of the JDK to use for version XX. Example : jeka.jdk.17=/software/jdks/corretto-17.0.5");
            suggestKey("", "_jeka.child-bases=", "Indicate where to find child modules in a multi-modules project");
            suggestKey("jeka.cmd.", "_append=", "append the following text to all commands defined here. Typically used to add plugins in classpath or logging parameters");
            suggestKey("jeka.cmd.", "[xxx]=", "Define a command shortcut, callable using 'jeka :xxx'");
            suggestKey("jeka.repos.", "download=", "Comma separated repository urls (or repo reference) to download artefacts (default is Maven central).");
            suggestKey("jeka.repos.", "download.username=", "Username credential to connect to download repo.");
            suggestKey("jeka.repos.", "download.password=", "Password credential to connect to download repo.");
            suggestKey("jeka.repos.", "download.headers.[httpHeaderName]=", "HTTP header to include in request towards the repo");
            suggestKey("jeka.repos.", "publish=", "Comma separated repository urls for publish repos.");
            suggestKey("jeka.repos.", "publish.username=", "Username credential to connect to publish repo.");
            suggestKey("jeka.repos.", "publish.password=", "Password credential to connect to publish repo.");
            suggestKey("jeka.repos.", "publish.headers.[httpHeaderName]=", "HTTP header to include in request towards the repo");
            suggestKey("jeka.repos.", "[repoName]=", "Comma separated of repository names to be used as a set for the named repo.");
            suggestKey("jeka.repos.", "[repoName].username=", "Username credential to connect to repo.");
            suggestKey("jeka.repos.", "[repoName].password=", "Password credential to connect to repo.");
            suggestKey("jeka.repos.", "[repoName].headers.[httpHeaderName]=", "HTTP header to include in request towards the repo.");
            suggestKey("", "jeka.ide.skip-sync=", "Don't force ide synchronization when opening project with Intellij");

            suggestKey("sonar.", "host.url=", "The Sonarqube url to send analysis data.");
            suggestKey("sonar.", "token=", "The authorisation token for send analysis data.");
            suggestKey("sonar.", "verbose=", "If the scanner logs should be verbose.");
            suggestKey("sonar.", "log.level=", "Log level for the scanner (INFO, TRACE, DEBUG).");
            suggestKey("sonar.", "working.directory", "The working directory for the Sonarqube scanner.");
            suggestKey("sonar.", "projectKey=", "The project key to use for sending analysis data.");
            suggestKey("sonar.", "projectName=", "The project name to use for sending analysis data.");
            suggestKey("sonar.", "projectVersion=", "The project version to use for sending analysis data.");
            suggestKey("sonar.", "analysis.xxx=", "Custom key/value pair to insert in analysis.");
            suggestKey("sonar.", "language=", "The language used by the project to analyse (java, javascript,.....");

            suggestValues("jeka.java.version", "21", "17", "11", "8");
            suggestValues("jeka.java.distrib", "temurin", "openjdk", "graalvm", "corretto");
            suggestValues("jeka.java.version", "21", "17", "11", "8");
            suggestValues("jeka.ide.skip-sync", "true", "false");
            suggestValuesWithVersions("jeka.kotlin.version", "org.jetbrains.kotlin:kotlin-stdlib", 200);
            suggestValuesWithVersions("jeka.version", "dev.jeka:jeka-core", 60);

            valueSuggests.put("@intellij.jdkName", module1 -> JdksHelper.availableSdkNames());
            valueSuggests.put("jeka.repos.download", module1 -> List.of("mavenCentral"));
        }

        private void handlePropertyValueSuggest(@NotNull CompletionResultSet result, CompletionParameters parameters,
                                                PropertyContext propertyContext) {

            if (propertyContext.module == null) {
                return;
            }

            // Suggest predefined values
            for (String key : valueSuggests.keySet()) {
                if (propertyContext.fullKey().equals(key)) {
                    List<String> suggests = valueSuggests.get(key).apply(propertyContext.module);
                    // Keep the order of the suggestions, e.g. the newest versions first
                    CompletionResultSet ordered = CompletionHelper.keepingOrder(result);
                    for (int i = 0; i < suggests.size(); i++) {
                        CompletionHelper.addElement(ordered, suggests.size() - i, LookupElementBuilder.create(suggests.get(i)));
                    }
                }
            }

            Module module = ModuleUtil.findModuleForFile(parameters.getOriginalFile());
            ModuleLookups moduleLookups = ModuleLookups.of(module);

            // suggest for jeka.kbean.default
            if (!propertyContext.isCursorOnKey() && JkConstants.KBEAN_DEFAULT_PROP.equals(propertyContext.fullKey())) {
                for (PsiClass psiClass : PsiClassHelper.findAllKBeanClasses(module)) {
                    String className = psiClass.getQualifiedName();
                    String detail = PsiClassHelper.getFormattedJkDoc(psiClass);
                    CompletionHelper.addElement(result, 10, LookupElementBuilder.create(className)
                            .withPresentableText(JkExternalToolApi.getBeanName(className))
                            .withTailText(" " + Strings.nullToEmpty(detail))
                            .withIcon(BeanNode.ICON));
                }
                result.stopHere();
                return;
            }

            // suggest for jeka.classpath
            if (!propertyContext.isCursorOnKey() && JkConstants.CLASSPATH_PROP.equals(propertyContext.fullKey())) {
                String hint = propertyContext.prefix;
                List<LookupElementBuilder> lookups = CompletionHelper.findDependenciesVariants(propertyContext.module, hint);
                List<LookupElementBuilder> prioritized = CompletionHelper.prioritized(lookups, 100);
                ApplicationManager.getApplication().executeOnPooledThread(() -> {
                    result.withPrefixMatcher(hint).addAllElements(prioritized);
                    result.stopHere();
                });
                return;
            }

            // ----- suggests for other values


            // suggest values for jeka.cmd
            String lineText = propertyContext.trimmedLineText;
            if (lineText.trim().startsWith("jeka.cmd.")) {
                String valuePrefix = JkUtilsString.substringAfterFirst(propertyContext.lineText, "=");
                var cmdProvider = new JekaCmdCompletionProvider();
                cmdProvider.setModule(module);
                cmdProvider.addCompletionVariants(valuePrefix, result);

            // suggests for KBean field values
            } else if (isStartingWithKBeanField(lineText)) {
                String prefix = lineText.trim();
                if (prefix.contains(".")) {
                    String beanName = JkUtilsString.substringBeforeFirst(prefix, ".").substring(1);
                    String remaining = JkUtilsString.substringAfterFirst(prefix, ".");
                    String fieldName = JkUtilsString.substringBeforeFirst(remaining, "=");
                    PsiClass psiClass = moduleLookups.getKBeanPsiClass(beanName);
                    if (psiClass != null) {
                        String ongoingValue = propertyContext.prefix;
                        List<LookupElementBuilder> lookups = moduleLookups.getFieldValues(psiClass, fieldName,
                                ongoingValue);
                        List<LookupElementBuilder> prioritized = CompletionHelper.prioritized(lookups, 100);
                        result.withPrefixMatcher(ongoingValue).addAllElements(prioritized);
                        if (!lookups.isEmpty()) {
                            result.stopHere();
                        }
                    }

                }
            }
        }

        private void suggestKey(String prefix, String name, String desc) {
            keySuggests.putIfAbsent(prefix, new LinkedList<>());
            keySuggests.get(prefix).add(new Entry(prefix + name, desc));
        }

        private void suggestValues(String key, String... values) {
            valueSuggests.put(key, module1 -> Arrays.asList(values));
        }

        private void suggestValuesWithVersions(String key, String moduleId, int limit) {
            valueSuggests.put(key, module1 -> getSuggestVersionFor(module1, moduleId, limit));
        }

        // The newest versions first
        private List<String> getSuggestVersionFor(Module module, String moduleId, int limit) {
            Path rootDir = ModuleHelper.getModuleDirPath(module);
            JkRepoSet repoSet = JkExternalToolApi.getDownloadRepos(rootDir);
            List<String> versions = CompletionHelper.newestFirst(repoSet.findVersionsOf(moduleId));
            return versions.subList(0, Math.min(limit, versions.size()));
        }

        @Value
        static class Entry {
            String name;
            String desc;
        }


        private static boolean isStartingWithKBeanField(String line) {
            return line.startsWith("@");
        }

        private static class PropertyContext {

            final CompletionParameters parameters;

            private final PsiElement originalCursorPsiElement;

            final Module module;

            final String prefix;

            final String trimmedLineText;

            final String lineText;

            public PropertyContext(CompletionParameters parameters) {
                this.parameters = parameters;
                final int pos = parameters.getOffset() - 1;
                originalCursorPsiElement = parameters.getOriginalPosition();
                PsiFile psiFile = parameters.getOriginalFile();
                String fullText = psiFile.getText();
                lineText = CompletionHelper.trimmedFullLine(fullText, pos);
                trimmedLineText = lineText.trim();
                module = ModuleUtil.findModuleForFile(psiFile);
                String rawPrefix = CompletionHelper.trimmedPrefix(fullText, pos);
                String lastCharOfPreviousLine = CompletionHelper.lastCharOfPreviousLine(fullText, pos);
                boolean breakingLine = "\\".equals(lastCharOfPreviousLine);
                prefix = breakingLine ? rawPrefix : CompletionHelper.cleanedPrefix(trimmedLineText, rawPrefix);
            }

            boolean isCursorOnKey() {
                if (originalCursorPsiElement == null && this.lineText.isBlank()) {
                    return true;
                }
                if (originalCursorPsiElement == null) {
                    return false;
                }
                if (PsiHelper.isPropertyValue(originalCursorPsiElement)) {
                    return false;
                }
                return PsiHelper.isPropertyKey(originalCursorPsiElement)  || trimmedLineText.isEmpty();
            }

            String getItemFullText() {
                if (originalCursorPsiElement == null) {
                    return "";
                }
                return originalCursorPsiElement.getText();
            }

            // return the full key. If the cursor is in a value, it returns the matching key
            String fullKey() {
                if (isCursorOnKey()) {
                    return getItemFullText();
                }
                if (originalCursorPsiElement != null && PsiHelper.isPropertyValue(originalCursorPsiElement)) {
                    return originalCursorPsiElement.getParent().getFirstChild().getText();
                }
                if (trimmedLineText.trim().startsWith("#")) {
                    return "";
                }
                if (trimmedLineText.contains("=")) {
                    return JkUtilsString.substringBeforeFirst(trimmedLineText, "=");
                }
                return trimmedLineText;
            }
        }

    }

}
