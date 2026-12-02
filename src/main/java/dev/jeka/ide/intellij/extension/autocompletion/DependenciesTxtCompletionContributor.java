package dev.jeka.ide.intellij.extension.autocompletion;

import com.intellij.codeInsight.completion.*;
import com.intellij.codeInsight.lookup.LookupElement;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleUtil;
import com.intellij.patterns.ElementPattern;
import com.intellij.patterns.PatternCondition;
import com.intellij.patterns.PlatformPatterns;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiPlainText;
import com.intellij.util.ProcessingContext;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public class DependenciesTxtCompletionContributor extends CompletionContributor {

    public DependenciesTxtCompletionContributor() {

        ElementPattern<PsiPlainText> dependenciesTxtPlace = PlatformPatterns.psiElement(PsiPlainText.class)
                .with(new PatternCondition<>("") {
            @Override
            public boolean accepts(@NotNull PsiPlainText psiPlainText, ProcessingContext context) {
                PsiFile psiFile = psiPlainText.getContainingFile();
                if (psiFile == null) {
                    return false;
                }
                return "jeka.project.deps".equals(psiFile.getName());
            }
        });

        extend(CompletionType.BASIC, dependenciesTxtPlace, new TxtDependenciesCompletionProvider());
    }

    // By default the identifier end stops at '-', '.' or ':', so completing in the middle of a
    // coordinate leaves its tail in place. Extend it to the end of the whole coordinate.
    @Override
    public void beforeCompletion(@NotNull CompletionInitializationContext context) {
        if (!"jeka.project.deps".equals(context.getFile().getName())) {
            return;
        }
        context.setReplacementOffset(coordinateEnd(context.getEditor().getDocument().getCharsSequence(),
                context.getIdentifierEndOffset()));
    }

    private static int coordinateEnd(CharSequence text, int from) {
        int i = from;
        while (i < text.length() && !Character.isWhitespace(text.charAt(i))) {
            i++;
        }
        return i;
    }

    // Replaces the rest of the coordinate after the caret, whether the item is chosen with Enter or Tab.
    private static final InsertHandler<LookupElement> REPLACE_COORDINATE_TAIL = (context, item) -> {
        Document document = context.getDocument();
        int tail = context.getTailOffset();
        int end = coordinateEnd(document.getCharsSequence(), tail);
        if (end > tail) {
            document.deleteString(tail, end);
        }
    };



    private static class TxtDependenciesCompletionProvider extends CompletionProvider {

        private static long lastQueryTime = 0;

        private static final long MIN_DELAY = 7000; //7s

        @Override
        protected void addCompletions(@NotNull CompletionParameters parameters,
                                      @NotNull ProcessingContext context,
                                      @NotNull CompletionResultSet resultSet) {

            final int pos = parameters.getOffset() -1;
            PsiElement element = parameters.getOriginalPosition();
            if (element == null) {
                return;
            }
            String fullText = element.getText();
            String prefixCandidate = CompletionHelper.trimmedPrefix(fullText, pos);

            final String prefix;
            if (prefixCandidate.trim().startsWith("!!")) {
                prefix = prefixCandidate.substring(2).trim();
            } else if (prefixCandidate.trim().startsWith("!")) {
                prefix = prefixCandidate.substring(1).trim();
            } else {
                prefix = prefixCandidate;
            }
            Module module = ModuleUtil.findModuleForFile(parameters.getOriginalFile());

            // Need to block for 10 seconds otherwise maven repo may block to prevent abuse
            if (!CompletionHelper.isVersionSearch(prefix)) {
                long newQueryTime = System.currentTimeMillis();
                long currentDelayTime = System.currentTimeMillis() - lastQueryTime;
                if (currentDelayTime < MIN_DELAY) {
                    long timeToWait = MIN_DELAY - currentDelayTime;
                    resultSet.addElement(LookupElementBuilder.create("")
                            .withTailText("... Please wait " + timeToWait + " ms before querying again to avoid being blocked."));
                    resultSet.stopHere();
                    return;
                }
                lastQueryTime = newQueryTime;
            }
            List<LookupElementBuilder> lookupElements = CompletionHelper.findDependenciesVariants(module, prefix).stream()
                    .map(lookup -> lookup.withInsertHandler(REPLACE_COORDINATE_TAIL))
                    .toList();

            List<LookupElementBuilder> prioritized = CompletionHelper.prioritized(lookupElements, 100);
            ApplicationManager.getApplication().executeOnPooledThread(() -> {
                resultSet.withPrefixMatcher(prefix).addAllElements(prioritized);
                if (prefix.isBlank()) {
                    resultSet.addElement(LookupElementBuilder.create("  !")
                            .withTailText("  Add local exclusion from transitive dependencies of " +
                                    "the previous declared dependency"));
                    resultSet.addElement(LookupElementBuilder.create("!!")
                            .withTailText(" Add global exclusion from transitive dependencies of " +
                                    "the previous declared dependency"));
                    resultSet.addElement(LookupElementBuilder.create("[compile]"));
                    resultSet.addElement(LookupElementBuilder.create("[compile-only]"));
                    resultSet.addElement(LookupElementBuilder.create("[runtime]"));
                    resultSet.addElement(LookupElementBuilder.create("[test]"));
                    resultSet.addElement(LookupElementBuilder.create("[version]"));
                }
                resultSet.stopHere();
            });
            resultSet.runRemainingContributors(parameters, completionResult -> {});
        }
    }




}
