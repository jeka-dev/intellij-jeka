package dev.jeka.ide.intellij.common;

import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiClassType;
import com.intellij.psi.PsiPrimitiveType;
import com.intellij.psi.PsiType;
import com.intellij.psi.PsiTypes;
import dev.jeka.core.tool.JkMultiValue;

public final class PsiTypeHelper {


    public static boolean isMultivalue(PsiType psiType) {
        if (psiType instanceof PsiClassType psiClassType) {
            if (psiClassType.rawType().getCanonicalText().equals(JkMultiValue.class.getName())) {
                return true;
            }
        }
        return false;
    }

    public static boolean isTerminal(PsiType psiType) {
        String typeName = psiType.getCanonicalText();
        if (typeName.startsWith("java.")) {
            return true;
        }
        if (psiType instanceof PsiClassType psiClassType) {
            PsiClass psiClass = psiClassType.resolve();
            if (psiClass != null && psiClass.isEnum()) {
                return true;
            }
        }
        String firstLetter = typeName.substring(0, 1);
        return firstLetter.equals(firstLetter.toLowerCase())
                && !typeName.contains(".");
    }

    public static boolean isBoolean(PsiType psiType) {
        if (psiType.getCanonicalText().equals(Boolean.class.getName())) {
            return true;
        }
        if (psiType instanceof PsiPrimitiveType psiPrimitiveType) {
            return PsiTypes.booleanType().equals(psiPrimitiveType);
        }
        return false;
    }
}
