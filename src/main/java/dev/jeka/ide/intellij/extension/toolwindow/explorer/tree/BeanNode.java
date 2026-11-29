package dev.jeka.ide.intellij.extension.toolwindow.explorer.tree;

import com.intellij.openapi.actionSystem.ActionManager;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.actionSystem.IdeActions;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiClass;
import com.intellij.psi.SmartPointerManager;
import com.intellij.psi.SmartPsiElementPointer;
import com.intellij.ui.ColoredTreeCellRenderer;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import dev.jeka.ide.intellij.common.PsiMethodHelper;
import dev.jeka.ide.intellij.common.model.NavigableSupplier;
import icons.JekaIcons;
import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Getter
public class BeanNode extends AbstractNode implements Comparable<BeanNode> {

    public static final List<String> UNPRIORIZEDS = List.of("nexus", "maven", "intellij",
            "eclipse", "git", "scaffold");

    public static final Icon ICON = JekaIcons.KBEAN;

    private final String name;

    private final String className;

    private final String tooltipText;

    private final String definition;

    private final boolean local;

    private final SmartPsiElementPointer<PsiClass> psiClassPointer;

    private final JkExternalToolApi.InitKBeans initKBeans;

    public BeanNode(Project project, PsiClass psiClass, boolean local, JkExternalToolApi.InitKBeans initKBeans) {
        super(project);
        createMethodNodes2(psiClass).forEach(this::add);
        createFieldNodes(psiClass).forEach(this::add);
        this.className = psiClass.getQualifiedName();
        this.definition = PsiClassHelper.getFormattedJkDoc(psiClass);
        this.local = local;
        this.initKBeans = initKBeans;
        this.psiClassPointer = SmartPointerManager.createPointer(psiClass);

        this.tooltipText = PsiClassHelper.getToolTip(psiClass);
        this.name = computeName();
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public void customizeCellRenderer(ColoredTreeCellRenderer coloredTreeCellRenderer) {
        coloredTreeCellRenderer.setToolTipText(tooltipText);
    }

    @Override
    public Icon getIcon() {
        if (isInvolved()) {
            return JekaIcons.KBEAN_INIT;
        }
        return ICON;
    }

    @Override
    public void fillPopupMenu(DefaultActionGroup group) {
        group.add(ActionManager.getInstance().getAction(IdeActions.ACTION_EDIT_SOURCE));
    }

    @Override
    public Object getActionData(String dataId) {
        if (CommonDataKeys.NAVIGATABLE.is(dataId)) {
            return new NavigableSupplier(psiClassPointer::getElement);
        }
        return super.getActionData(dataId);
    }

    private String computeName() {
        String result = JkExternalToolApi.getBeanName(className);
        if (isDefault()) {
            result += " (default)";
        }
        return result;
    }

    private boolean isDefault() {
        return className.equals(initKBeans.defaultClassName);
    }

    private boolean isInvolved() {
        return initKBeans.involvedClassNames.contains(className);
    }

    private List<MethodNode> createMethodNodes2(PsiClass psiClass) {
        return Arrays.stream(psiClass.getAllMethods())
                .filter(PsiMethodHelper::isKBeanMethod)
                .sorted( (m1,m2) -> m1.getContainingClass().isInheritor(m2.getContainingClass(), true)
                        ? 1
                        : 0)
                .map(psiMethod -> new MethodNode(project, psiMethod))
                .distinct()
                .collect(Collectors.toList());
    }

    private List<FieldNode> createFieldNodes(PsiClass psiClass) {
        return FieldNode.createFieldNodes(project, psiClass);
    }

    @Override
    public int compareTo(@NotNull BeanNode o) {
        return this.name.compareTo(o.name);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        BeanNode beanNode = (BeanNode) o;
        return className.equals(beanNode.className);
    }

    @Override
    public int hashCode() {
        return className.hashCode();
    }
}
