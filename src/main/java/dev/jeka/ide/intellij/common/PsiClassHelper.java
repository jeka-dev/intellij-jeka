package dev.jeka.ide.intellij.common;

import org.jetbrains.annotations.Nullable;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectFileIndex;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.*;
import com.intellij.psi.search.GlobalSearchScope;
import dev.jeka.core.api.utils.JkUtilsString;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.core.tool.JkDoc;
import dev.jeka.core.tool.JkExternalToolApi;

import java.nio.file.Path;
import java.util.*;

public class PsiClassHelper {

    private static final String KBEAN_CLASS_NAME = "dev.jeka.core.tool.KBean";

    public static boolean isExtendingKBean(PsiClass psiClass) {
        if (psiClass == null) {
            return false;
        }
        if (KBEAN_CLASS_NAME.equals(psiClass.getQualifiedName())) {
            return true;
        }
        PsiClassType[] psiClassTypes = psiClass.getExtendsListTypes();
        for (PsiClassType psiClassType : psiClassTypes) {
            if (psiClassType == null) {
                return false;
            }
            PsiClass currentPsiClass = psiClassType.resolve();
            if (isExtendingKBean(currentPsiClass)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasSourceCodeInProject(PsiClass psiClass) {
        VirtualFile file = psiClass.getContainingFile().getVirtualFile();
        if (file != null) {
            ProjectFileIndex index = ProjectRootManager.getInstance(psiClass.getProject()).getFileIndex();
            boolean isInSource = index.isInSourceContent(file);
            boolean isInLibrary = index.isInLibraryClasses(file);
            return isInSource && !isInLibrary;
        }
        return false;
    }

    public static PsiClass getPsiClass(Project project, String className) {
        return JavaPsiFacade.getInstance(project).findClass(className, GlobalSearchScope.allScope(project));
    }

    public static String getToolTip(PsiClass psiClass) {
        String tooltipContent = "<b>" + psiClass.getQualifiedName() + "</b>";
        String doc = PsiClassHelper.getFormattedJkDoc(psiClass);
        if (!JkUtilsString.isBlank(doc)) {
            tooltipContent = tooltipContent + "<br/>" + doc;
        }
        return tooltipContent;
    }

    public static List<PsiClass> findAllKBeanClasses(Module module) {
        List<PsiClass> result = new LinkedList<>(findLocalKBeanClasses(module));
        result.addAll(findClasspathKBeanPsiClasses(module));
        return result;
    }

    public static List<PsiClass> findLocalKBeanClasses(Module module) {
        return findLocalKBeanClasses(module.getProject(), ModuleHelper.getModuleDir(module));
    }

    /**
     * Returns the KBean classes declared in the 'jeka-src' dir of the specified module dir.
     */
    public static List<PsiClass> findLocalKBeanClasses(Project project, @Nullable VirtualFile moduleDir) {
        if (moduleDir == null) {
            return Collections.emptyList();
        }
        VirtualFile jekaSrcFolder = moduleDir.findFileByRelativePath(JkConstants.JEKA_SRC_DIR);
        if (jekaSrcFolder == null) {
            return Collections.emptyList();
        }
        PsiDirectory jekaSrcDir = PsiManager.getInstance(project).findDirectory(jekaSrcFolder);
        return jekaSrcDir == null ? Collections.emptyList() : findKBeanClasses(jekaSrcDir);
    }

    public static List<PsiClass> findKBeanClasses(PsiDirectory dir) {
        List<PsiClass> result = new LinkedList<>();
        for (PsiFile psiFile : dir.getFiles()) {
            if (psiFile instanceof PsiClassOwner psiJavaFile) {
                for (PsiClass psiClass : psiJavaFile.getClasses()) {
                    if (PsiClassHelper.isExtendingKBean(psiClass)) {
                        result.add(psiClass);
                    }
                }
            }
        }
        for (PsiDirectory subDir : dir.getSubdirectories()) {
            result.addAll(findKBeanClasses(subDir));
        }
        return result;
    }

    public static String getFormattedJkDoc(PsiJvmModifiersOwner psiElement) {
        String doc = getJkDoc(psiElement);
        if (doc == null) {
            return null;
        }
        return doc.replace("\\n", "<br/>").replace("\n", "<br/>");
    }

    public static String getJkDoc(PsiJvmModifiersOwner psiClass) {
        PsiAnnotation annotation = psiClass.getAnnotation(JkDoc.class.getName());
        if (annotation == null) {
            return null;
        }
        PsiAnnotationMemberValue value = annotation.findAttributeValue("value");
        if (value == null || value.getText() == null) {
            return null;
        }
        StringBuilder stringBuilder = new StringBuilder();
        if (value.getChildren().length > 0) {
            for (PsiElement psiElement : value.getChildren()) {
                stringBuilder.append(sanitizeDocString(psiElement.getText())).append("\n");
            }
        } else {
            stringBuilder.append(sanitizeDocString(value.getText()));
        }
        return stringBuilder.isEmpty() ? "" : stringBuilder.substring(0, stringBuilder.length() -1);
    }

    /**
     * Finds KBean fields in the given PsiClass.
     * The returned result is a {@link PsiFieldHelper.PrefixedField} which mention the path
     * from where the field is declared.
     *
     * @param prefix can be the bean name or oan intermediate expression as beanName.fieldContainer.subFieldConatainer
     *               in case of nested fields
     */
    public static List<PsiFieldHelper.PrefixedField> findKBeanFieldsIn(PsiClass psiClass, String prefix, boolean followMultiValues) {
        if (psiClass == null) {
            return List.of();
        }
        List<PsiFieldHelper.PrefixedField> result = new LinkedList<>();
        for (PsiField psiField : psiClass.getAllFields()) {
            if (PsiFieldHelper.isKBeanField(psiField)) {
                result.add(PsiFieldHelper.PrefixedField.of(prefix, psiField));

            } else if (followMultiValues && PsiTypeHelper.isMultivalue(psiField.getType())) {
                String newPrefix = prefix + "." + psiField.getName() + ".[key]";
                PsiClassType multiValueClass = (PsiClassType) psiField.getType();
                PsiClassType multiValueType = (PsiClassType) multiValueClass.getParameters()[0];
                if (PsiTypeHelper.isTerminal(multiValueType)) {
                    newPrefix = prefix + "." + psiField.getName();
                    result.add(new PsiFieldHelper.PrefixedField(newPrefix, psiField.getName(), multiValueType,
                            psiField, true));
                } else {
                    result.addAll(findKBeanFieldsIn(multiValueType.resolve(), newPrefix, followMultiValues));
                }

            } else if (PsiFieldHelper.isNestingKBeanFields(psiField)) {
                String newPrefix = prefix + "." + psiField.getName();
                PsiClassType fieldClassType = (PsiClassType) psiField.getType();

                result.addAll(findKBeanFieldsIn(fieldClassType.resolve(), newPrefix, followMultiValues));
            }
        }
        return result;
    }

    public static PsiField getKBeanPsiField(PsiClass psiClass, String fieldPath) {
        List<String> fieldSegments = Arrays.asList(fieldPath.split("\\."));
        String head = fieldSegments.get(0);
        PsiField psiField = psiClass.findFieldByName(head, false);
        if (psiField == null) {
            return null;
        }
        if (PsiFieldHelper.isKBeanField(psiField)) {
            return psiField;

        } else if (PsiTypeHelper.isMultivalue(psiField.getType())) {
            String remainingFieldPath = JkUtilsString.substringAfterFirst(fieldPath, ".");
            if (remainingFieldPath.isEmpty()) {
                return psiField;
            }

            PsiClassType multiValueClass = (PsiClassType) psiField.getType();
            PsiClassType multiValueType = (PsiClassType) multiValueClass.getParameters()[0];
            PsiClass subPsiClass = multiValueType.resolve();
            String afterKeyFieldPath = JkUtilsString.substringAfterFirst(remainingFieldPath, ".");
            return getKBeanPsiField(subPsiClass, afterKeyFieldPath);

        } else if (PsiFieldHelper.isNestingKBeanFields(psiField)) {
            String remainingFieldPath = JkUtilsString.substringAfterFirst(fieldPath, ".");
            PsiClassType fieldClassType = (PsiClassType) psiField.getType();
            PsiClass subPsiClass = fieldClassType.resolve();
            return getKBeanPsiField(subPsiClass, remainingFieldPath);
        }
        return null;
    }

    /**
     * Returns the field set by a property key of a KBean, as 'field', 'field.subField' or, for multi-value fields,
     * 'field.<key>' and 'field.<key>.subField'. Unlike {@link #getKBeanPsiField(PsiClass, String)}, 'field.<key>'
     * resolves to the multi-value field itself.
     */
    public static PsiField getKBeanPsiFieldSetBy(PsiClass psiClass, String fieldPath) {
        PsiField psiField = getKBeanPsiField(psiClass, fieldPath);
        if (psiField != null) {
            return psiField;
        }
        String[] segments = fieldPath.split("\\.");
        if (segments.length == 2) {
            PsiField multiValueField = psiClass.findFieldByName(segments[0], false);
            if (multiValueField != null && PsiTypeHelper.isMultivalue(multiValueField.getType())) {
                return multiValueField;
            }
        }
        return null;
    }

    public static PsiField getPsiField(PsiClass psiClass, String fieldName) {
        return Arrays.stream(psiClass.getAllFields())
                .filter(psiField -> psiField.getName().equals(fieldName)).findFirst().orElse(null);
    }

    public static PsiType getKBeanPsiType(PsiClass psiClass, String fieldPath) {
        List<String> fieldSegments = Arrays.asList(fieldPath.split("\\."));
        String head = fieldSegments.get(0);
        PsiField psiField = psiClass.findFieldByName(head, false);
        if (psiField == null) {
            return null;
        }
        PsiType fieldType = psiField.getType();
        if (PsiFieldHelper.isKBeanField(psiField)) {
            return fieldType;

        } else if (PsiTypeHelper.isMultivalue(fieldType)) {
            String remainingFieldPath = JkUtilsString.substringAfterFirst(fieldPath, ".");
            remainingFieldPath = JkUtilsString.substringAfterFirst(remainingFieldPath, ".");
            if (remainingFieldPath.isEmpty()) {
                if (PsiTypeHelper.isMultivalue(fieldType)) {
                    return JkMultivalueHelper.getValueType(fieldType);
                }
                return fieldType;
            }

            PsiClassType multiValueClass = (PsiClassType) fieldType;
            PsiType valueType = multiValueClass.getParameters()[0];
            PsiClass valueClass = ((PsiClassType) valueType).resolve();
            return getKBeanPsiType(valueClass, remainingFieldPath);

        } else if (PsiFieldHelper.isNestingKBeanFields(psiField)) {
            String remainingFieldPath = JkUtilsString.substringAfterFirst(fieldPath, ".");
            PsiClassType fieldClassType = (PsiClassType) fieldType;
            PsiClass subPsiClass = fieldClassType.resolve();
            return getKBeanPsiType(subPsiClass, remainingFieldPath);
        }
        return null;
    }

    public static boolean isMultivalue(PsiClass psiClass, String fieldPath) {
        List<String> fieldSegments = Arrays.asList(fieldPath.split("\\."));
        String head = fieldSegments.get(0);
        PsiField psiField = psiClass.findFieldByName(head, false);
        if (psiField == null) {
            return false;
        }
        PsiType fieldType = psiField.getType();
        if (PsiFieldHelper.isKBeanField(psiField)) {
            return false;

        } else if (PsiTypeHelper.isMultivalue(fieldType)) {
            String remainingFieldPath = JkUtilsString.substringAfterFirst(fieldPath, ".");
            if (remainingFieldPath.isEmpty()) {
                return true;
            }

            PsiClassType multiValueClass = (PsiClassType) fieldType;
            PsiType valueType = multiValueClass.getParameters()[0];
            PsiClass valueClass = ((PsiClassType) valueType).resolve();
            return isMultivalue(valueClass, remainingFieldPath);

        } else if (PsiFieldHelper.isNestingKBeanFields(psiField)) {
            String remainingFieldPath = JkUtilsString.substringAfterFirst(fieldPath, ".");
            PsiClassType fieldClassType = (PsiClassType) fieldType;
            PsiClass subPsiClass = fieldClassType.resolve();
            return isMultivalue(subPsiClass, remainingFieldPath);
        }
        return false;
    }

    public static List<PsiField> getBeanField(PsiClass containingClass) {
        List<PsiField> result = new LinkedList<>();
        if (containingClass == null || !containingClass.isValid()) {
            return Collections.emptyList();
        }
        for (PsiField psiField : containingClass.getAllFields()) {
            if (PsiFieldHelper.isKBeanField(psiField)) {
                result.add(psiField);
            } else if (PsiFieldHelper.isNestingKBeanFields(psiField)) {
                PsiType psiType = psiField.getType();
                if (PsiTypeHelper.isMultivalue(psiType)) {
                    result.add(psiField);  // set by key, as 'myField.<key>=...'
                } else if (psiType instanceof PsiClassType psiClassType) {
                    if (!getBeanField(psiClassType.resolve()).isEmpty()) {
                        result.add(psiField);
                    }
                }
            }
        }
        return result;
    }

    public static PsiClass getKBeanPsiClass(Module module, String kbeanName) {
        return findAllKBeanClasses(module).stream()
                .filter(psiClass -> JkExternalToolApi.kbeanNameMatches(psiClass.getQualifiedName(), kbeanName))
                .findFirst().orElse(null);
    }

    private static String sanitizeDocString(String doc) {
        String result = doc.trim();
        if (result.startsWith("\"")) {
            result = result.substring(1);
        }
        if (result.endsWith("\"")) {
            result = result.substring(0, result.length() - 1).trim();
        }
        return result;
    }



    private static List<PsiClass> findClasspathKBeanPsiClasses(Module module) {
        Path moduleRootPath = ModuleHelper.getModuleDirPath(module);
        return JkExternalToolApi.getCachedBeanClassNames(moduleRootPath).stream()
                .map(className -> PsiClassHelper.getPsiClass(module.getProject(), className))
                .filter(Objects::nonNull)
                .toList();
    }




}
