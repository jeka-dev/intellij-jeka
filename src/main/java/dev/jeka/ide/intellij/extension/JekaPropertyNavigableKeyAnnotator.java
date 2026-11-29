package dev.jeka.ide.intellij.extension;

import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.Annotator;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.editor.markup.EffectType;
import com.intellij.openapi.editor.markup.TextAttributes;
import com.intellij.pom.Navigatable;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiReference;
import com.intellij.ui.JBColor;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.ide.intellij.common.PsiHelper;
import org.jetbrains.annotations.NotNull;

import java.awt.*;
import java.util.Arrays;

public class JekaPropertyNavigableKeyAnnotator implements Annotator {

    private static final String MESSAGE = "Cannot resolve Jeka property key to a navigable element";

    private static final TextAttributes UNRESOLVED_KEY_RED_WAVE = new TextAttributes(
                    null,
                    null,
                    new JBColor(new Color(0xD32F2F), new Color(0xFF6B68)),
                    EffectType.WAVE_UNDERSCORE,
                    Font.PLAIN
    );

    @Override
    public void annotate(@NotNull PsiElement element, @NotNull AnnotationHolder holder) {
        if (!PsiHelper.isPropertyKey(element)) {
            return;
        }
        if (!JkConstants.PROPERTIES_FILE.equals(element.getContainingFile().getName())) {
            return;
        }

        String key = element.getText();
        if (!key.startsWith("@") && !key.startsWith("_@")) {
            return;
        }

        PsiReference[] references = element.getReferences();
        boolean hasNavigableTarget = Arrays.stream(references)
                .map(PsiReference::resolve)
                .filter(resolved -> resolved != null && resolved.isValid())
                .anyMatch(resolved -> {
                    if (resolved instanceof Navigatable navigatable) {
                        return navigatable.canNavigate() || navigatable.canNavigateToSource();
                    }
                    PsiElement navigationElement = resolved.getNavigationElement();
                    return navigationElement != null && navigationElement.isValid();
                });

        if (!hasNavigableTarget) {
            holder.newAnnotation(HighlightSeverity.WARNING, MESSAGE)
                    .range(element)
                    .enforcedTextAttributes(UNRESOLVED_KEY_RED_WAVE)
                    .create();
        }
    }
}
