package dev.jeka.ide.intellij.extension.toolwindow.explorer.tree;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.ActionManager;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.actionSystem.IdeActions;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.psi.*;
import com.intellij.psi.impl.source.PsiClassReferenceType;
import com.intellij.ui.ColoredTreeCellRenderer;
import com.intellij.ui.SimpleTextAttributes;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import dev.jeka.ide.intellij.common.PsiTypeHelper;
import dev.jeka.ide.intellij.common.model.NavigableSupplier;
import lombok.Getter;

import javax.swing.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class FieldNode extends AbstractNode {

    private static final Logger LOG = Logger.getInstance(FieldNode.class);

    public static final Icon ICON = AllIcons.Nodes.Field;

    @Getter
    private final SmartPsiElementPointer<PsiField> psiFieldPointer;

    private final String name;

    // JkMultiValue field, set by key
    private final boolean multiValue;

    @Getter
    private final String tooltipText;

    @Getter
    private final String declaration;

    @Getter
    private List<String> acceptedValues;

    public FieldNode(Project project, PsiField psiField) {
        super(project);
        this.psiFieldPointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(psiField);
        this.name = psiField.getName();
        this.multiValue = PsiTypeHelper.isMultivalue(psiField.getType());
        this.tooltipText = PsiClassHelper.getFormattedJkDoc(psiField);
        this.createChildren(valueType(psiField)).forEach(this::add);
        this.acceptedValues = acceptedValues(valueType(psiField));
        String fullDeclaration = "";
        try {
            fullDeclaration = psiField.getText();
        } catch (Exception e) {
            LOG.warn("Cannot get declaration for field " + psiField + ". Original error message: " + e.getMessage());
        }
        if (psiField.getFirstChild() != null) {
            String pre = psiField.getFirstChild().getText();
            if (pre.length() < fullDeclaration.length()) {
                this.declaration= fullDeclaration.substring(pre.length());
            } else {
                this.declaration = null;
            }
        } else {
            this.declaration = null;
        }
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public void customizeCellRenderer(ColoredTreeCellRenderer coloredTreeCellRenderer) {
        if (multiValue) {
            coloredTreeCellRenderer.append(".<key>", SimpleTextAttributes.GRAYED_ATTRIBUTES);
        }
        coloredTreeCellRenderer.setToolTipText(tooltipText);
    }

    @Override
    public Icon getIcon() {
        return ICON;
    }

    @Override
    public void fillPopupMenu(DefaultActionGroup group) {
        group.add(ActionManager.getInstance().getAction(IdeActions.ACTION_EDIT_SOURCE));
    }

    @Override
    public Object getActionData(String dataId) {
        if (CommonDataKeys.NAVIGATABLE.is(dataId)) {
            return new NavigableSupplier(psiFieldPointer::getElement);
        }
        return null;
    }

    // Type of the values: the one of the field, or of its values for a JkMultiValue field
    private static PsiType valueType(PsiField psiField) {
        PsiType fieldType = psiField.getType();
        if (PsiTypeHelper.isMultivalue(fieldType) && fieldType instanceof PsiClassType classType
                && classType.getParameters().length == 1) {
            return classType.getParameters()[0];
        }
        return fieldType;
    }

    private List<FieldNode> createChildren(PsiType fieldType) {
        if (isTerminal(fieldType)) {
            return Collections.emptyList();
        }
        if (fieldType instanceof PsiClassReferenceType) {
            PsiClassReferenceType psiClassReferenceType = (PsiClassReferenceType) fieldType;
            PsiClass psiClass = psiClassReferenceType.resolve();
            return createFieldNodes(project, psiClass);
        }
        return Collections.emptyList();
    }

    private static boolean isTerminal(PsiType psiType) {
        String typeName = psiType.getCanonicalText();
        if (typeName.startsWith("java.")) {
            return true;
        }
        String firstLetter = typeName.substring(0,1);
        if (firstLetter.equals(firstLetter.toLowerCase()) && !typeName.contains(".")) {
            return true;
        }
        return false;
    }

    static List<FieldNode> createFieldNodes(Project project, PsiClass containingClass) {
        return PsiClassHelper.getBeanField(containingClass).stream()
                .map(psiField1 -> new FieldNode(project, psiField1))
                .toList();
    }

    private static List<String> acceptedValues(PsiType type) {
        if (type.getPresentableText().equals("Boolean")
                || type.getPresentableText().equals("boolean")) {
            return List.of("true", "false");
        }
        if (type instanceof  PsiClassReferenceType) {
            PsiClassReferenceType psiClassReferenceType = (PsiClassReferenceType) type;
            PsiClass psiClass = psiClassReferenceType.resolve();
            if (psiClass != null && psiClass.isEnum()) {
                return Arrays.stream(psiClass.getAllFields())
                        .filter(PsiEnumConstant.class::isInstance)
                        .map(PsiEnumConstant.class::cast)
                        .map(psiEnumConstant -> psiEnumConstant.getText())
                        .collect(Collectors.toList());
            }
        }
        return Collections.emptyList();
    }
}
