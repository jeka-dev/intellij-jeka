package dev.jeka.ide.intellij.extension.autocompletion;

import com.intellij.codeInsight.completion.*;
import com.intellij.codeInsight.lookup.LookupElement;
import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.icons.AllIcons;
import com.intellij.lang.java.JavaLanguage;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleUtil;
import com.intellij.patterns.ElementPattern;
import com.intellij.patterns.PatternCondition;
import com.intellij.patterns.PlatformPatterns;
import com.intellij.psi.*;
import com.intellij.util.ProcessingContext;
import dev.jeka.core.api.depmanagement.JkDepSuggest;
import dev.jeka.core.tool.JkDep;
import dev.jeka.ide.intellij.common.PsiHelper;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedList;
import java.util.List;

import static com.intellij.patterns.PlatformPatterns.psiElement;

public class JavaCodeDependenciesCompletionContributor extends CompletionContributor {

    public JavaCodeDependenciesCompletionContributor() {

        // Add completion in Java code
        // see https://www.plugin-dev.com/intellij/custom-language/code-completion/

        final PatternCondition<PsiLiteralExpression> javaEditCondition = new PatternCondition<>("") {

            @Override
            public boolean accepts(@NotNull PsiLiteralExpression literalExpression, ProcessingContext context) {
                Object parent = literalExpression.getParent();
                if (!parentIsCandidate(parent)) {   // try to return early
                    return false;
                }
                if (parent instanceof PsiExpressionList) {  // method parameter
                    PsiParameter psiParameter = PsiHelper.getMethodParameter(literalExpression);
                    if (psiParameter == null) {
                        return false;
                    }
                    return psiParameter.getAnnotation(JkDepSuggest.class.getName()) != null;
                } else if (parent instanceof PsiAssignmentExpression assignmentExpression) {
                    PsiField psifield = PsiHelper.getFieldFromAssignment(assignmentExpression);
                    return psifield.getAnnotation(JkDepSuggest.class.getName()) != null;
                } else if (parent instanceof PsiField psiField) {
                    return psiField.getAnnotation(JkDepSuggest.class.getName()) != null;
                } else if (parent instanceof PsiNameValuePair parentPsi) {
                    PsiReference psiReference = parentPsi.findReferenceAt(0); // method
                    if (psiReference == null) {
                        return false;
                    }
                    PsiElement psiElement = psiReference.resolve();
                    if (psiElement instanceof PsiMethod psiMethod) {
                        PsiElement psiMethodParent = psiMethod.getParent();
                        if (psiMethodParent instanceof PsiClass psiClass) {
                            return psiClass.isAnnotationType() &&
                                    JkDep.class.getName().equals(psiClass.getQualifiedName());
                        }
                    }
                    return false;
                } else {
                    return false;
                }
            }
        };
        ElementPattern<PsiElement> javaSourcePlace = psiElement(JavaTokenType.STRING_LITERAL).withParent(
                psiElement(PsiLiteralExpression.class).with(javaEditCondition)
        );
        extend(CompletionType.BASIC, javaSourcePlace, new AnnotationCompletionProvider());

        // Add completion for comments
        extend(CompletionType.BASIC,
                PlatformPatterns.psiElement(PsiComment.class).withLanguage(JavaLanguage.INSTANCE),
                new CommentCompletionProvider());

    }


    private static class AnnotationCompletionProvider extends CompletionProvider {

        @Override
        protected void addCompletions(@NotNull CompletionParameters parameters,
                                      @NotNull ProcessingContext context,
                                      @NotNull CompletionResultSet resultSet) {

            PsiHelper.DependencySuggest depSuggest = new PsiHelper.DependencySuggest(false, "");
            PsiElement psiElement = parameters.getOriginalPosition();
            if (psiElement.getParent() instanceof PsiLiteralExpression psiLiteralExpression) {
                PsiParameter psiParameter = PsiHelper.getMethodParameter(psiLiteralExpression);
                if (psiParameter != null) {
                    PsiAnnotation psiAnnotation = psiParameter.getAnnotation(JkDepSuggest.class.getName());
                    depSuggest = PsiHelper.toDepSuggest(psiAnnotation);
                } else if (psiLiteralExpression.getParent() instanceof PsiAssignmentExpression assignment) {
                    PsiField psiField = PsiHelper.getFieldFromAssignment(assignment);
                    if (psiField != null) {
                        PsiAnnotation psiAnnotation = psiField.getAnnotation(JkDepSuggest.class.getName());
                        depSuggest = PsiHelper.toDepSuggest(psiAnnotation);
                    }

                    // necessary for static final declaration
                } else if (psiElement.getParent() != null && psiElement.getParent().getParent() instanceof PsiField psiField) {
                    PsiAnnotation psiAnnotation = psiField.getAnnotation(JkDepSuggest.class.getName());
                    depSuggest = PsiHelper.toDepSuggest(psiAnnotation);
                }
            }
            // Only the text before the caret is the typed prefix: the text after it is replaced on insertion.
            String textBeforeCaret = textBeforeCaret(psiElement, parameters.getOffset());
            String typed = textBeforeCaret.startsWith("\"") ? textBeforeCaret.substring(1) : textBeforeCaret;
            String content = typed;
            if (content.equals("") || depSuggest.versionOnly()) {
                content = depSuggest.hint();
            }
            Module module = ModuleUtil.findModuleForFile(parameters.getOriginalFile());
            final List<LookupElementBuilder> result;
            if (depSuggest.isEnumerated()) {
                result = depSuggest.enumeration().stream().map(version -> LookupElementBuilder
                                .create(version)
                                .withIcon(AllIcons.Nodes.PpLibFolder))
                        .toList();
            } else if (depSuggest.versionOnly()) {
                result = CompletionHelper.findVersions(module, content);
            } else {
                result = CompletionHelper.findDependenciesVariantsWithAtPom(module, content);
            }
            List<? extends LookupElement> items = new LinkedList<>();
            CompletionHelper.addElements(items, CompletionHelper.replacingCoordinateTail(result), 1000);
            CompletionHelper.keepingOrder(resultSet, typed).addAllElements(items);
            resultSet.stopHere();
        }
    }

    private static boolean parentIsCandidate(Object parent) {
        if (parent == null) {
            return false;
        }
        if (parent instanceof PsiExpressionList) {
            return true;
        }
        if ((parent instanceof PsiField psiField)) {
            return psiField.getAnnotation(JkDepSuggest.class.getName()) != null;
        }
        if ((parent instanceof PsiAssignmentExpression assignmentExpression)) {
            PsiType psiType = assignmentExpression.getType();
            return psiType != null && "String".equals(psiType.getPresentableText());
        }
        if ((parent instanceof PsiNameValuePair)) {
            return true;
        }
        return false;
    }

    private static class CommentCompletionProvider extends CompletionProvider {

        @Override
        protected void addCompletions(@NotNull CompletionParameters parameters,
                                      @NotNull ProcessingContext context,
                                      @NotNull CompletionResultSet resultSet) {

            PsiElement psiElement = parameters.getPosition();
            String commentLine = textBeforeCaret(psiElement, parameters.getOffset());
            if (!commentLine.startsWith("//DEPS ")) {
                return;
            }
            String content = commentLine.substring(7).trim();
            Module module = ModuleUtil.findModuleForFile(parameters.getOriginalFile());
            List<LookupElementBuilder> suggestions = CompletionHelper.replacingCoordinateTail(
                    CompletionHelper.findDependenciesVariantsWithAtPom(module, content));
            CompletionHelper.keepingOrder(resultSet, content)
                    .addAllElements(CompletionHelper.prioritized(suggestions, 1000));
            resultSet.stopHere();
        }
    }

    private static String textBeforeCaret(PsiElement element, int caretOffset) {
        String text = element.getText();
        int end = Math.max(0, Math.min(text.length(), caretOffset - element.getTextRange().getStartOffset()));
        return text.substring(0, end);
    }


}
