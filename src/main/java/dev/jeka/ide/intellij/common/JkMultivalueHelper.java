package dev.jeka.ide.intellij.common;

import com.intellij.psi.PsiClassType;
import com.intellij.psi.PsiType;

public final class JkMultivalueHelper {

    public static PsiClassType getValueType(PsiType multivalueType) {
        PsiClassType multiValueClass = (PsiClassType) multivalueType;
        return (PsiClassType) multiValueClass.getParameters()[0];
    }
}
