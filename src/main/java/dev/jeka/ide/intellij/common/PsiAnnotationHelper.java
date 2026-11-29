package dev.jeka.ide.intellij.common;

import com.intellij.psi.*;

import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

public class PsiAnnotationHelper {

    public static List<String> findValues(PsiAnnotation annotation, String annotationMemberName) {
        PsiAnnotationMemberValue memberValue = annotation.findAttributeValue(annotationMemberName);
        if (memberValue == null) {
            return Collections.emptyList();
        }
        List<String> values = new LinkedList<>();

        // Handle array initializer
        if (memberValue instanceof PsiArrayInitializerMemberValue) {
            PsiAnnotationMemberValue[] initializers = ((PsiArrayInitializerMemberValue) memberValue).getInitializers();
            for (PsiAnnotationMemberValue initializer : initializers) {
                String value = getStringValue(initializer);
                if (value != null) {
                    values.add(value);
                }
            }
        } else {
            // Handle single value
            String value = getStringValue(memberValue);
            if (value != null) {
                values.add(value);
            }
        }
        return values;
    }

    private static String getStringValue(PsiAnnotationMemberValue memberValue) {
        if (memberValue instanceof PsiLiteralExpression) {
            Object value = ((PsiLiteralExpression) memberValue).getValue();
            return value != null ? value.toString() : null;
        }
        // For handling constant references
        if (memberValue instanceof PsiReferenceExpression) {
            PsiElement resolve = ((PsiReferenceExpression) memberValue).resolve();
            if (resolve instanceof PsiField) {
                PsiField field = (PsiField) resolve;
                Object value = field.computeConstantValue();
                return value != null ? value.toString() : null;
            }
        }
        return null;
    }

}
