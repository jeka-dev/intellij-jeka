package dev.jeka.ide.intellij.extension.autocompletion;

import com.intellij.codeInsight.lookup.LookupElementBuilder;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.module.Module;
import com.intellij.psi.*;
import dev.jeka.core.api.depmanagement.JkDepSuggest;
import dev.jeka.core.api.utils.JkUtilsString;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.core.tool.JkMultiValue;
import dev.jeka.core.tool.JkSuggest;
import dev.jeka.ide.intellij.common.*;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.BeanNode;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.FieldNode;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.MethodNode;
import icons.JekaIcons;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.stream.Collectors;

@RequiredArgsConstructor
class ModuleLookups {

    final Module module;

    static ModuleLookups of(Module module) {
        return new ModuleLookups(module);
    }

    // Each returned element represents a KBean
    List<LookupElementBuilder> getKBeanLookups(boolean forCmd) {
        return getKBeanPsiClasses().stream()
                .map(psiClass -> toKBeanLookup(psiClass, forCmd))
                .toList();
    }

    PsiClass getKBeanPsiClass(String kbeanName) {
        return getKBeanPsiClasses().stream()
                .filter(psiClass -> JkExternalToolApi.kbeanNameMatches(psiClass.getQualifiedName(), kbeanName))
                .findFirst().orElse(null);
    }

    // Each returned element represents a KBean+Field
    List<LookupElementBuilder> getAllFieldsLookup() {
        return getKBeanPsiClasses().stream()
                .flatMap(psiClass -> getFieldsLookup(psiClass, false).stream())
                .toList();
    }

    List<LookupElementBuilder> getFieldsLookup(PsiClass psiClass, boolean forCmd) {
        List<LookupElementBuilder> result = new LinkedList<>();
        String beanName = JkExternalToolApi.getBeanName(psiClass.getQualifiedName());
        if (!forCmd) {
            LookupElementBuilder nakedKBean = LookupElementBuilder.create("@" + beanName + "=on")
                    .withIcon(BeanNode.ICON);
            result.add(nakedKBean);
        }
        List<LookupElementBuilder> fieldLookups = PsiClassHelper.findKBeanFieldsIn(psiClass, beanName, false).stream()
                .map(prefixedField -> toFieldLookup(prefixedField, forCmd))
                .toList();
        result.addAll(fieldLookups);
        result.addAll(findMultivalue(beanName, psiClass));
        return result;
    }

    List<LookupElementBuilder> getMethodsLookup(PsiClass psiClass) {
        return PsiMethodHelper.findKBeanMethods(psiClass).stream()
                .map(ModuleLookups::toMethodLookup)
                .toList();
    }

    List<LookupElementBuilder> getFieldValues(PsiClass beanPsiClass, String fieldName,
                                              String ongoingValue) {
        PsiField psiField = PsiClassHelper.getKBeanPsiField(beanPsiClass, fieldName);

        // Handle Multivalue
        if (psiField == null) {
            List<PsiFieldHelper.PrefixedField> prefixedFields;
            try {
                prefixedFields =  PsiClassHelper.findKBeanFieldsIn(beanPsiClass, fieldName, true);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }

            if (!prefixedFields.isEmpty()) {
                String[] nameParts = fieldName.split("\\.");
                if (nameParts.length > 2) {
                    String first = nameParts[0];
                    String remaining = JkUtilsString.substringAfterFirst(fieldName, ".");
                    PsiField containerField = PsiClassHelper.getPsiField(beanPsiClass, first);
                    PsiType containerType = containerField.getType();
                    PsiClassType psiClassType = (PsiClassType) containerType;
                    PsiClass containerPsiClass = psiClassType.resolve();
                    if (JkMultiValue.class.getName().equals(containerPsiClass.getQualifiedName())) {
                        PsiType valueType = psiClassType.getParameters()[0];
                        String realRemaining = JkUtilsString.substringAfterFirst(remaining, ".");
                        PsiClass realContainerPsiClass = ((PsiClassType) valueType).resolve();
                        return getFieldValues(realContainerPsiClass, realRemaining, ongoingValue);
                    }
                    return getFieldValues(containerPsiClass, remaining, ongoingValue);
                }
                String multiValueName = nameParts[nameParts.length - 2];
                PsiFieldHelper.PrefixedField prefixedField = prefixedFields.stream()
                        .filter(pf -> pf.fieldName().equals(multiValueName))
                        .findFirst().orElse(null);
                if (prefixedField != null && prefixedField.multiValue()) {

                    // Handle suggests
                    PsiAnnotation psiAnnotation = prefixedField.psiField().getAnnotation(JkSuggest.class.getName());
                    if (psiAnnotation != null) {
                        List<String> values = PsiAnnotationHelper.findValues(psiAnnotation, "multiValues");
                        if (!values.isEmpty()) {
                            return values.stream()
                                    .map(ModuleLookups::toStringValueLookup)
                                    .collect(Collectors.toList());
                        }
                    }

                    PsiClassType classType = (PsiClassType) prefixedField.psiField().getType();
                    PsiType parameterType = classType.getParameters()[0];
                    return toTypeLookup(parameterType);
                }
            }
            return Collections.emptyList();
        }

        // handle @JkSuggest and @JkDepSuggest suggest
        List<LookupElementBuilder> result = new LinkedList<>(findValueSuggestsLookUp(psiField, ongoingValue));
        if (!result.isEmpty()) {
            return result;
        }

        // Handle based on type
        PsiType psiType = psiField.getType();
        result.addAll(toTypeLookup(psiType));
        return result;
    }

    private record KBeanFieldPath(PsiClass kbeanPsiClass, String fieldPath) {
    }

    /*
     * Parses a property prefix as '@kbean.field.path.' into the KBean class and the field path, without
     * its last character. Returns null if the KBean is not found.
     */
    private KBeanFieldPath parseKBeanFieldPath(String prefix) {
        String kbeanName = JkUtilsString.substringBeforeFirst(prefix, ".");
        kbeanName = JkUtilsString.substringAfterFirst(kbeanName, "@");
        PsiClass kbeanPsiClass = getKBeanPsiClass(kbeanName);
        if (kbeanPsiClass == null) {
            return null;
        }
        String fieldPath = JkUtilsString.substringAfterFirst(prefix, ".");
        if (!fieldPath.isEmpty()) {
            fieldPath = fieldPath.substring(0, fieldPath.length() - 1);
        }
        return new KBeanFieldPath(kbeanPsiClass, fieldPath);
    }

    List<LookupElementBuilder> getMultivalueKeySuggests(String prefix) {
        KBeanFieldPath kbeanFieldPath = parseKBeanFieldPath(prefix);
        if (kbeanFieldPath == null) {
            return List.of();
        }
        PsiClass kbeanPsiClass = kbeanFieldPath.kbeanPsiClass();
        String fieldPath = kbeanFieldPath.fieldPath();
        PsiField psiField = PsiClassHelper.getKBeanPsiField(kbeanPsiClass, fieldPath);
        if (psiField == null || !PsiTypeHelper.isMultivalue(psiField.getType())) {
            return List.of();
        }

        PsiAnnotation suggestAnnotation = psiField.getAnnotation(JkSuggest.class.getName());
        if (suggestAnnotation == null) {
            return List.of();
        }
        PsiClassType multiValueClass = (PsiClassType) psiField.getType();
        PsiClassType multiValueType = (PsiClassType) multiValueClass.getParameters()[0];
        boolean isTerminal = PsiTypeHelper.isTerminal(multiValueType);
        String suffix = isTerminal ? "=" : ".";
        PsiHelper.AnnotationSuggest annotationSuggest = PsiHelper.AnnotationSuggest.of(suggestAnnotation);
        String effectivePrefix = prefix.endsWith(".") ? prefix : JkUtilsString.substringBeforeLast(prefix, ".");

        List<LookupElementBuilder> result = new LinkedList<>();
        if (isTerminal) {
            result.add(LookupElementBuilder.create(""));
        }
        result.add(LookupElementBuilder.create(effectivePrefix)
                .withTailText("[key]")
                .withIcon(AllIcons.Nodes.Field));
        annotationSuggest.suggests().stream()
                .map(suggest -> {
                            return LookupElementBuilder.create(effectivePrefix + suggest + suffix)
                                    .withTailText(isTerminal ? "" : "[key]")
                                    .withIcon(JekaIcons.STRING_KEY);
                        }
                )
                .forEach(result::add);
        return result;
    }

    List<LookupElementBuilder> getSuggestPropAfterMultivalueKey(String prefix) {
        KBeanFieldPath kbeanFieldPath = parseKBeanFieldPath(prefix);
        if (kbeanFieldPath == null) {
            return List.of();
        }
        PsiClass kbeanPsiClass = kbeanFieldPath.kbeanPsiClass();
        String fieldPath = kbeanFieldPath.fieldPath();
        PsiType psiType = PsiClassHelper.getKBeanPsiType(kbeanPsiClass, fieldPath);
        if (psiType == null || PsiTypeHelper.isTerminal(psiType)) {
            return List.of();
        }

        if (prefix.trim().endsWith(".") &&
                PsiClassHelper.isMultivalue(kbeanPsiClass, fieldPath)) {
            return List.of();
        }
        PsiClassType multiValueClass = (PsiClassType) psiType;
        boolean isTerminal = PsiTypeHelper.isTerminal(multiValueClass);
        if (isTerminal) {
            return List.of();
        }
        PsiClass valuePsiClass = multiValueClass.resolve();
        String sanitizedPrefix = prefix.startsWith("@") ? prefix.substring(1) : prefix;
        String effectivePrefix = sanitizedPrefix.endsWith(".") ? sanitizedPrefix.substring(0, sanitizedPrefix.length() - 1) : sanitizedPrefix;
        return PsiClassHelper.findKBeanFieldsIn(valuePsiClass, "", true).stream()
                .map(prefixedField -> toFieldLookup(prefixedField.withPrefix(effectivePrefix), false))
                .toList();
    }


    private static LookupElementBuilder toKBeanLookup(PsiClass psiClass, boolean forCmd) {
        String name = JkExternalToolApi.getBeanName(psiClass.getQualifiedName());
        String label = forCmd ? name + ": " : "@" + name;
        String detail = PsiClassHelper.getFormattedJkDoc(psiClass);
        return LookupElementBuilder.create(label)
                .withTailText(detail)
                .withIcon(BeanNode.ICON);
    }

    private static LookupElementBuilder toFieldLookup(PsiFieldHelper.PrefixedField field, boolean forCmd) {
        String label = "@" + field.getCompleteName() + "=";
        if (forCmd) {
            label = JkUtilsString.substringAfterFirst(label, ".");
        }
        String doc = field.psiField() == null ? "" : PsiClassHelper.getFormattedJkDoc(field.psiField());
        doc = JkUtilsString.nullToEmpty(doc);
        String type = friendlyType(field.fieldType());
        String detail = String.format("[%s] %s", type, doc);
        if (!field.multiValue()) {
            return LookupElementBuilder.create(label)
                    .withTailText(detail)
                    .withIcon(FieldNode.ICON);
        } else {
            label = label.substring(0, label.length() - 1) + ".";
            return LookupElementBuilder.create(label)
                    .withTailText(String.format("[key] %s", doc))
                    .withIcon(FieldNode.ICON);
        }

    }

    private static LookupElementBuilder toMultivalueFieldLookup(PsiField field, String fullName) {
        String label = "@" + fullName + ".";
        String doc = PsiClassHelper.getFormattedJkDoc(field);
        String detail = String.format("[key] %s", doc);
        return LookupElementBuilder.create(label)
                .withTailText(detail)
                .withIcon(FieldNode.ICON);
    }

    private static LookupElementBuilder toMethodLookup(PsiMethod psiMethod) {
        String label = psiMethod.getName() + " ";
        String detail = PsiClassHelper.getFormattedJkDoc(psiMethod);
        return LookupElementBuilder.create(label)
                .withTailText(detail)
                .withIcon(MethodNode.ICON);
    }

    private static LookupElementBuilder toEnumLookup(PsiEnumConstant psiEnumConstant) {
        String detail = PsiClassHelper.getFormattedJkDoc(psiEnumConstant);
        return LookupElementBuilder.create(psiEnumConstant.getName())
                .withTailText(" " + JkUtilsString.nullToEmpty(detail))
                .withIcon(AllIcons.Nodes.Enum);
    }

    private static LookupElementBuilder toStringValueLookup(String value) {
        return LookupElementBuilder.create(value)
                .withIcon(AllIcons.FileTypes.Text);
    }

    private static List<LookupElementBuilder> toTypeLookup(PsiType psiType) {
        List<LookupElementBuilder> result = new ArrayList<>();

        // Handle enum
        if (psiType instanceof PsiClassType clasType) {
            PsiClass psiFieldClass = clasType.resolve();
            if (psiFieldClass.isEnum()) {
                for (PsiElement child : psiFieldClass.getChildren()) {
                    if (child instanceof PsiEnumConstant psiEnumConstant) {
                        result.add(toEnumLookup(psiEnumConstant));
                    }
                }
                return result;
            }
        }

        // Handle booleans
        if (PsiTypeHelper.isBoolean(psiType)) {
            result.add(LookupElementBuilder.create("true"));
            result.add(LookupElementBuilder.create("false"));
            return result;
        }
        return result;
    }

    private List<PsiClass> getKBeanPsiClasses() {
        return PsiClassHelper.findAllKBeanClasses(module);
    }

    private List<LookupElementBuilder> findValueSuggestsLookUp(PsiField psiField, String ongoingValue) {
        PsiAnnotation psiAnnotation = psiField.getAnnotation(JkDepSuggest.class.getName());
        if (psiAnnotation != null) {
            PsiHelper.DependencySuggest depSuggest = PsiHelper.toDepSuggest(psiAnnotation);

            // Should be deprecated as now we are supposed to use JkSuggest for enumerated values
            if (depSuggest.isEnumerated()) {
                return depSuggest.enumeration().stream().map(version -> LookupElementBuilder
                                .create(version)
                                .withIcon(AllIcons.Nodes.PpLib))
                        .toList();
            }
            if (depSuggest.versionOnly()) {
                return CompletionHelper.findVersions(module, depSuggest.hint());
            }
            String hint = JkUtilsString.isBlank(ongoingValue) ? depSuggest.hint() : ongoingValue;
            return CompletionHelper.findDependenciesVariants(module, hint);
        }
        PsiAnnotation suggestAnnotation = psiField.getAnnotation(JkSuggest.class.getName());
        if (suggestAnnotation == null) {
            return List.of();
        }
        PsiHelper.AnnotationSuggest annotationSuggest = PsiHelper.AnnotationSuggest.of(suggestAnnotation);
        PsiClassType psiClassType = (PsiClassType) psiField.getType();
        final List<String> suggests;
        if (psiClassType.rawType().getCanonicalText().equals(JkMultiValue.class.getName())) {
            suggests = annotationSuggest.multiValues();
        } else {
            suggests = annotationSuggest.suggests();
        }
        return suggests.stream()
                .map(suggest -> LookupElementBuilder
                        .create(suggest)
                        .withIcon(AllIcons.FileTypes.Text))
                .toList();
    }

    private static String friendlyType(PsiType psiType) {
        if (psiType instanceof PsiClassType psiClassType) {
            PsiClass psiClass = psiClassType.resolve();
            if (psiClass == null) {
                return psiType.getPresentableText();
            }
            if (psiClass.isEnum()) {
                return "enum";
            }
            String fqName = psiClass.getName();
            if (fqName.contains(".")) {
                return JkUtilsString.substringAfterLast(fqName, ".");
            }
            return fqName;
        }
        return psiType.getPresentableText();
    }

    private List<LookupElementBuilder> findMultivalue(String prefix, PsiClass psiClass) {
        if (psiClass == null) {
            return List.of();
        }
        List<LookupElementBuilder> result = new LinkedList<>();
        for (PsiField psiField : psiClass.getAllFields()) {
            if (PsiTypeHelper.isMultivalue(psiField.getType())) {
                String newPrefix = prefix + "." + psiField.getName();
                LookupElementBuilder builder = toMultivalueFieldLookup(psiField, newPrefix);
                result.add(builder);

            } else if (!PsiTypeHelper.isTerminal(psiField.getType())
                    && PsiFieldHelper.isNestingKBeanFields(psiField)) {
                String newPrefix = prefix + "." + psiField.getName();
                PsiClassType fieldClassType = (PsiClassType) psiField.getType();
                result.addAll(findMultivalue(newPrefix, fieldClassType.resolve()));
            }
        }
        return result;
    }

}
