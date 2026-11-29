package dev.jeka.ide.intellij.extension.autocompletion;

import com.intellij.codeInsight.completion.CompletionResultSet;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.openapi.module.Module;
import com.intellij.psi.PsiClass;
import com.intellij.util.TextFieldCompletionProvider;
import dev.jeka.core.api.utils.JkUtilsString;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

import static dev.jeka.ide.intellij.extension.autocompletion.CompletionHelper.prioritized;


public class JekaCmdCompletionProvider extends TextFieldCompletionProvider {

    @Setter
    private Module module;

    @Override
    protected void addCompletionVariants(@NotNull String text, int offset, @NotNull String prefix,
                                         @NotNull CompletionResultSet result) {
        addCompletionVariants(prefix, result);
    }

    /**
     * @param prefix the portion of the value until cursor position.
     */
    void addCompletionVariants(String prefix, CompletionResultSet result) {



        String currentWordPrefix = prefix.contains(" ") ?
                JkUtilsString.substringAfterLast(prefix, " ") : prefix;


        String[] wordArray = JkUtilsString.substringBeforeLast(prefix, " ").split(" ");
        List<String> words = new LinkedList<>(Arrays.asList(wordArray));
        Collections.reverse(words);
        String beanContext = words.stream()
                .filter(word -> word.endsWith(":"))
                .map(word -> word.substring(0, word.length()-1))
                .findFirst().orElse(null);
        beanContext = JkUtilsString.blankToNull(beanContext);

        ModuleLookups moduleLookups = ModuleLookups.of(module);

        var beans = moduleLookups.getKBeanLookups(true);
        result.withPrefixMatcher(currentWordPrefix).addAllElements(prioritized(beans, 100));

        var options = options();
        result.withPrefixMatcher(currentWordPrefix).addAllElements(prioritized(options, 0));

        if (beanContext != null) {
            PsiClass psiClass = PsiClassHelper.getKBeanPsiClass(module, beanContext);
            if (psiClass != null) {
                var methods = moduleLookups.getMethodsLookup(psiClass);
                var fields = moduleLookups.getFieldsLookup(psiClass, true);

                result.withPrefixMatcher(currentWordPrefix).addAllElements(prioritized(methods, 300));
                result.withPrefixMatcher(currentWordPrefix).addAllElements(prioritized(fields, 400));

                // value for fields
                if (currentWordPrefix.contains("=")) {
                    String fieldName = JkUtilsString.substringBeforeLast(currentWordPrefix, "=");
                    String valuePrefix = JkUtilsString.substringAfterFirst(currentWordPrefix, "=");
                    var values = moduleLookups.getFieldValues(psiClass, fieldName, prefix);
                    result.withPrefixMatcher(valuePrefix).addAllElements(prioritized(values, 800));

                }
            }
        }
        result.stopHere();
    }

    private static List<LookupElementBuilder> options() {
        return JkExternalToolApi.availableOptions().stream()
                .map(JekaCmdCompletionProvider::toLookup)
                .toList();
    }

    private static LookupElementBuilder toLookup(String[] option) {
        String name = option[0];
        String description = option[1];
        String typeName = option[2];
        final String label;
        final String desc;
        if ("boolean".equals(typeName) || "--remote".equals(name)) {
            label = name + " ";
            if ("--remote".equals(name)) {
                desc = String.format(" [%s] %s", typeName, description);
            } else {
                desc = description;
            }
        } else {
            label = "-D".equals(name) ? name : name + "=";
            desc = String.format("[%s] %s", typeName, description);
        }
        return LookupElementBuilder.create(label)
                .withTailText(desc);
    }

}
