package dev.jeka.ide.intellij.extension;

import com.intellij.execution.lineMarker.RunLineMarkerContributor;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.psi.*;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import dev.jeka.ide.intellij.extension.action.JekaRunMethodAction;
import dev.jeka.ide.intellij.extension.action.JekaRunMethodParamAction;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

public class JekaRunLineMarkerContributor extends RunLineMarkerContributor {

    @Nullable
    @Override
    public Info getInfo(@NotNull PsiElement psiEl) {
        if (!isIdentifier(psiEl)) {
            return null;
        }
        PsiElement psiParentEl = psiEl.getParent();
        if (! (psiParentEl instanceof PsiMethod psiMethod)) {
            return null;
        }
        PsiClass psiClass = psiMethod.getContainingClass();
        if (!PsiClassHelper.isExtendingKBean(psiClass)) {
            return null;
        }
        if (!PsiClassHelper.hasSourceCodeInProject(psiClass)) {  // if part of a library or jar, skip
            return null;
        }
        if (psiMethod.hasParameters() || psiMethod.isConstructor()
                || psiMethod.getModifierList().hasExplicitModifier(PsiModifier.STATIC)
                || !psiMethod.getModifierList().hasExplicitModifier(PsiModifier.PUBLIC)
                || !PsiTypes.voidType().equals(psiMethod.getReturnType())) {
            return null;
        }
        final AnAction[] actions = new AnAction[] {
                JekaRunMethodAction.of(false, false),
                JekaRunMethodAction.of(true, false),
                JekaRunMethodParamAction.of(false, false),
                JekaRunMethodParamAction.of(true, false)
        };
        Function<PsiElement, String> tooltipProvider = el -> "Run '" + el.getText() + "' as Jeka command";
        return new Info(AllIcons.RunConfigurations.TestState.Run, actions, tooltipProvider);
    }

    protected boolean isIdentifier(PsiElement e) {
        return e instanceof PsiIdentifier;
    }

}
