package dev.jeka.ide.intellij.extension.toolwindow.explorer.tree;

import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.SmartPointerManager;
import com.intellij.psi.SmartPsiElementPointer;
import com.intellij.ui.ColoredTreeCellRenderer;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import dev.jeka.ide.intellij.common.model.NavigableSupplier;
import dev.jeka.ide.intellij.extension.action.JekaRunMethodAction;
import dev.jeka.ide.intellij.extension.action.JekaRunMethodParamAction;
import icons.JekaIcons;
import lombok.EqualsAndHashCode;
import lombok.Getter;

import javax.swing.*;

@EqualsAndHashCode(of = "name", callSuper = false)
public class MethodNode extends AbstractNode {

    public static final Icon ICON = JekaIcons.KBEAN_METHOD;

    private final SmartPsiElementPointer<PsiMethod> psiMethodPointer;

    private final String name;

    @Getter
    private final String tooltipText;

    public MethodNode(Project project, PsiMethod psiMethod) {
        super(project);
        this.psiMethodPointer = SmartPointerManager.getInstance(project).createSmartPsiElementPointer(psiMethod);
        this.name = psiMethod.getName();
        this.tooltipText = PsiClassHelper.getFormattedJkDoc(psiMethod);
        this.setAllowsChildren(false);
    }

    @Override
    public void customizeCellRenderer(ColoredTreeCellRenderer coloredTreeCellRenderer) {
        coloredTreeCellRenderer.setToolTipText(tooltipText);
    }

    @Override
    public Icon getIcon() {
        return ICON;
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public void fillPopupMenu(DefaultActionGroup group) {
        group.add(JekaRunMethodParamAction.of(false, false));
        group.add(JekaRunMethodParamAction.of(true, false));
        ModuleNode moduleNode = this.getCloserParentOfType(ModuleNode.class);
        if (!moduleNode.getChildBases().isEmpty()) {
            group.add(JekaRunMethodParamAction.of(false, true));
            group.add(JekaRunMethodParamAction.of(true, true));
        }
        group.add(ActionManager.getInstance().getAction(IdeActions.ACTION_EDIT_SOURCE));
    }

    @Override
    public Object getActionData(String dataId) {
        if (CommonDataKeys.NAVIGATABLE.is(dataId)) {
            return new NavigableSupplier(psiMethodPointer::getElement);
        }
        if (JekaRunMethodAction.MethodInfo.KEY.is(dataId)) {
            BeanNode parent = (BeanNode) this.getParent();
            String beanName = parent.getName();
            ModuleNode moduleNode = getCloserParentOfType(ModuleNode.class);
            if (moduleNode == null) {
                throw new IllegalStateException("No ancestor of type ModuleNode found for " + this.getTreePath());
            }
            Module module = moduleNode.getModule();
            String moduleName = module.getName();
            String jekaSrcModuleName = moduleName + "-jeka-src";
            Module moduleJekaSrc = ModuleManager.getInstance(project).findModuleByName(jekaSrcModuleName);
            if (moduleJekaSrc != null) {
                module = moduleJekaSrc;
            }
            return new JekaRunMethodAction.MethodInfo(module,
                    parent.getClassName(), beanName, name, moduleNode.getModulePathInfo());
        }
        return null;
    }

    @Override
    public void onDoubleClick(DataContext dataContext) {
        ModuleNode moduleNode = this.getCloserParentOfType(ModuleNode.class);
        boolean runAll = !moduleNode.getChildBases().isEmpty();
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            JekaRunMethodAction.of(false, runAll).run(this.project, dataContext);
        });

    }

}
