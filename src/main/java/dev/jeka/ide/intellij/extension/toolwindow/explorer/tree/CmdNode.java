package dev.jeka.ide.intellij.extension.toolwindow.explorer.tree;

import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiManager;
import com.intellij.ui.ColoredTreeCellRenderer;
import dev.jeka.ide.intellij.common.model.NavigableProxy;
import dev.jeka.ide.intellij.extension.action.JekaRunCmdAction;
import dev.jeka.ide.intellij.extension.action.JekaRunCmdParamAction;
import icons.JekaIcons;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;

public class CmdNode extends AbstractNode implements Comparable<CmdNode> {

    private final String name;

    private final String cmd;

    public CmdNode(Project project, String name, String cmd) {
        super(project);
        this.name = name;
        this.cmd = cmd;
        this.setAllowsChildren(false);
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public void customizeCellRenderer(ColoredTreeCellRenderer coloredTreeCellRenderer) {
        coloredTreeCellRenderer.setToolTipText(cmd);
    }

    @Override
    public Icon getIcon() {
        return JekaIcons.CMD;
    }

    @Override
    public void fillPopupMenu(DefaultActionGroup group) {
        group.add(JekaRunCmdAction.RUN_JEKA_INSTANCE);
        group.add(JekaRunCmdAction.DEBUG_JEKA_INSTANCE);
        group.add(JekaRunCmdParamAction.RUN_JEKA_INSTANCE);
        group.add(JekaRunCmdParamAction.DEBUG_JEKA_INSTANCE);
        group.add(ActionManager.getInstance().getAction(IdeActions.ACTION_EDIT_SOURCE));
    }

    @Override
    public Object getActionData(String dataId) {
        if (CommonDataKeys.NAVIGATABLE.is(dataId)) {
            ModuleNode parent = (ModuleNode) getParent();
            PsiFile psiFile = PsiManager.getInstance(project).findFile(parent.getProjectPropFile());
            return new NavigableProxy(psiFile);
        }
        if (JekaRunCmdAction.CmdInfo.KEY.is(dataId)) {
            ModuleNode parent = (ModuleNode) getParent();
            return new JekaRunCmdAction.CmdInfo(name, cmd, parent.getModule());
        }
        return null;
    }

    @Override
    public void onDoubleClick(DataContext dataContext) {
        JekaRunCmdAction.RUN_JEKA_INSTANCE.run(project, dataContext);
    }

    @Override
    public int compareTo(@NotNull CmdNode o) {
        return this.name.compareTo(o.name);
    }
}
