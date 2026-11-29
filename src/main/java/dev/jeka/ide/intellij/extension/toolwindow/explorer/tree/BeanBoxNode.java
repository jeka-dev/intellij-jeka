package dev.jeka.ide.intellij.extension.toolwindow.explorer.tree;

import com.intellij.openapi.project.Project;
import com.intellij.ui.ColoredTreeCellRenderer;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.core.tool.builtins.app.AppKBean;
import dev.jeka.core.tool.builtins.setup.SetupKBean;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import icons.JekaIcons;

import javax.swing.*;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

public class BeanBoxNode extends AbstractNode {

    private final Path moduleRootPath;

    public BeanBoxNode(Project project, Path moduleRootPath, Set<String> localKBeans,
                       JkExternalToolApi.InitKBeans initKBeans, List<String> jekaPropsKBeanNames) {
        super(project);
        this.moduleRootPath = moduleRootPath;
        createChildren(localKBeans, initKBeans, jekaPropsKBeanNames).forEach(this::add);
    }

    @Override
    public String toString() {
        return "Other KBeans";
    }

    @Override
    public void customizeCellRenderer(ColoredTreeCellRenderer coloredTreeCellRenderer) {
        coloredTreeCellRenderer.setToolTipText("KBeans present in classpath");
    }

    @Override
    public Icon getIcon() {
        return JekaIcons.BEAN_BOX;
    }

    private List<BeanNode> createChildren(Set<String> localKbeans,
                                          JkExternalToolApi.InitKBeans initKBeans,
                                          List<String> jekaPropsKBeanNames) {
        return JkExternalToolApi.getCachedBeanClassNames(moduleRootPath).stream()
                .filter(className -> !localKbeans.contains(className))

                // Filter KBean not relevant for IDE
                .filter(className -> !AppKBean.class.getName().equals(className))
                .filter(className -> !SetupKBean.class.getName().equals(className))

                // Remove KBeans declared in jeka.properties
                .filter(className -> !ModuleNode.anyKbeanNameMatch(className, jekaPropsKBeanNames))

                .map(className -> PsiClassHelper.getPsiClass(project, className))
                .filter(Objects::nonNull)
                .map(psiClass -> new BeanNode(project, psiClass, false, initKBeans))
                .sorted(new BeanComparator())
                .collect(Collectors.toList());
    }

    List<BeanNode> kbeans() {
        if (children == null) {
            return new LinkedList<>();
        }
        return this.children.stream()
                .filter(BeanNode.class::isInstance)
                .map(BeanNode.class::cast)
                .collect(Collectors.toList());
    }

    private static class BeanComparator implements Comparator<BeanNode> {

        @Override
        public int compare(BeanNode bean1, BeanNode bean2) {
           if (BeanNode.UNPRIORIZEDS.contains(bean1.getName())) {
                return 1;
            }
            if (BeanNode.UNPRIORIZEDS.contains(bean2.getName())) {
                return -1;
            }
            return 0;
        }
    }

}
