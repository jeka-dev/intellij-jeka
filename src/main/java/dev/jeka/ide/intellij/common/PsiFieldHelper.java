package dev.jeka.ide.intellij.common;

import com.intellij.psi.*;
import dev.jeka.core.tool.JkDoc;

public class PsiFieldHelper {


    /**
     * Determines if the given PsiField is of type of class containing nested KBean fields.
     *
     */
    public static boolean isNestingKBeanFields(PsiField field) {
        if (field.hasAnnotation(Deprecated.class.getName())) {
            return false;
        }
        if (PsiTypeHelper.isTerminal(field.getType())) {
            return false;
        }
        if (field.hasModifierProperty(PsiModifier.STATIC)) {
            return false;
        }
        PsiAnnotation psiJkDocAnnotation = field.getAnnotation(JkDoc.class.getName());
        boolean hasJkDocAnnotation = psiJkDocAnnotation != null;
        if (hasJkDocAnnotation) {
            PsiAnnotationMemberValue hideMemberValue = psiJkDocAnnotation.findAttributeValue("hide");
            boolean isHidden = hideMemberValue != null && hideMemberValue.textMatches("true");
            if (isHidden) {
                return false;
            }
        }
        return field.hasModifierProperty(PsiModifier.PUBLIC) || hasJkDocAnnotation;
    }

    /**
     * Determines if the given PsiField is a terminal KBean field.
     *
     * @param field the PsiField to be checked
     * @return true if the field is a KBean field, false otherwise
     */
    public static boolean isKBeanField(final PsiField field) {
        if (field.hasAnnotation(Deprecated.class.getName())) {
            return false;
        }
        if (!PsiTypeHelper.isTerminal(field.getType())) {
            return false;
        }
        if (hasJkDoc(field, false)) {
            return true;
        }
        if (!field.hasModifierProperty(PsiModifier.PUBLIC)) {
            return false;
        }
        if (field.getContainingClass().getQualifiedName().equals(Object.class.getName())) {
            return false;
        }
        if (field.hasModifierProperty(PsiModifier.STATIC)) {
            return false;
        }
        return true;
    }

    public record PrefixedField(String prefixedPath, String fieldName, PsiType fieldType, PsiField psiField,
                                boolean multiValue) {

        static PrefixedField of(String prefixedPath, PsiField psiField) {
            return new PrefixedField(prefixedPath, psiField.getName(), psiField.getType(), psiField, false);
        }

        public PrefixedField withPrefix(String prefix) {
            return new PrefixedField(prefix, this.fieldName, this.fieldType, this.psiField, this.multiValue);
        }

        public String getCompleteName() {
            return prefixedPath + "." + fieldName;
        }


    }

    public static boolean hasJkDoc(PsiField psiField, boolean includeIfHidden) {
        PsiAnnotation psiJkDocAnnotation = psiField.getAnnotation(JkDoc.class.getName());
        boolean hasJkDocAnnotation = psiJkDocAnnotation != null;
        if (!hasJkDocAnnotation) {
            return false;
        }
        if (includeIfHidden) {
            return true;
        }
        PsiAnnotationMemberValue hideMemberValue = psiJkDocAnnotation.findAttributeValue("hide");
        return hideMemberValue == null || !hideMemberValue.textMatches("true");
    }

}
