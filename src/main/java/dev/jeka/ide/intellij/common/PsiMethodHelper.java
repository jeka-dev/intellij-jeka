package dev.jeka.ide.intellij.common;

import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiModifier;
import com.intellij.psi.PsiTypes;

import java.util.Arrays;
import java.util.List;

public class PsiMethodHelper {

    public static List<PsiMethod> findKBeanMethods(PsiClass psiClass) {
        return Arrays.stream(psiClass.getMethods())
                .filter(PsiMethodHelper::isKBeanMethod)
                .toList();
    }

    public static boolean isKBeanMethod(PsiMethod psiMethod) {
        if (psiMethod.hasAnnotation(Deprecated.class.getName())) {
            return false;
        }
        PsiClass psiClass = psiMethod.getContainingClass();
        if (Object.class.getName().equals(psiClass.getQualifiedName())) {
            return false;
        }
        if (psiMethod.isConstructor() || psiMethod.hasParameters()) {
            return false;
        }
        if (psiMethod.getModifierList().hasExplicitModifier(PsiModifier.STATIC)) {
            return false;
        }
        if (!PsiTypes.voidType().equals(psiMethod.getReturnType())) {
            return false;
        }
        if (psiMethod.getModifierList().hasExplicitModifier(PsiModifier.PUBLIC)) {
            return true;
        }
        return false;
    }

}
