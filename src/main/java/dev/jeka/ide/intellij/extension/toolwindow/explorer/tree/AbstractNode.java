package dev.jeka.ide.intellij.extension.toolwindow.explorer.tree;

import com.intellij.openapi.actionSystem.DataContext;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.project.Project;
import com.intellij.ui.ColoredTreeCellRenderer;
import com.intellij.ui.treeStructure.Tree;

import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreeNode;
import javax.swing.tree.TreePath;
import java.util.LinkedList;
import java.util.List;

public abstract class AbstractNode extends DefaultMutableTreeNode {

    protected final Project project;

    public AbstractNode(Project project) {
        this.project = project;
        this.setUserObject(this);
    }

    @Override
    public String toString() {
        return "Please implement toString method in " + this.getClass().getName();
    }

    public abstract void customizeCellRenderer(ColoredTreeCellRenderer coloredTreeCellRenderer);

    public abstract Icon getIcon();

    public void fillPopupMenu(DefaultActionGroup group) {
    }

    public void onDoubleClick(DataContext dataContext) {
    }

    /**
     * Returns the text copied to the clipboard when this node is selected and copied (Ctrl+C).
     */
    public String getCopyText() {
        return toString();
    }

    public Object getActionData(String dataId) {
        return null;
    }

    public final <T> T getCloserParentOfType(Class<T> clazz) {
        return getCloserParentOfType(clazz, this);
    }

    private static final <T> T getCloserParentOfType(Class<T> clazz, TreeNode treeNode) {
        if (treeNode.getParent() == null) {
            return null;
        }
        if (clazz.isAssignableFrom(treeNode.getParent().getClass())) {
            return (T) treeNode.getParent();
        }
        return getCloserParentOfType(clazz, treeNode.getParent());
    }

    protected void refresh() {
        RootNode rootNode = (RootNode) getRoot();
        DefaultTreeModel treeModel = rootNode.getDefaultTreeModel();
        treeModel.nodeStructureChanged(this);
    }

    TreePath getTreePath() {
        return new TreePath(this.getPath());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;

        AbstractNode that = (AbstractNode) o;

        return toString().equals(that.toString());
    }

    @Override
    public int hashCode() {
        return toString().hashCode();
    }

    // Returns the paths of all expanded nodes under this one, at any depth.
    // As nodes are equal by name, these paths can be re-expanded on a reloaded tree.
    // This node itself is not checked, as the root node is not displayed.
    protected List<TreePath> getExpandedTreePath(Tree tree) {
        List<TreePath> result = new LinkedList<>();
        if (children != null) {
            for (Object child : children) {
                if (child instanceof AbstractNode childNode) {
                    childNode.collectExpandedPaths(tree, result);
                }
            }
        }
        return result;
    }

    private void collectExpandedPaths(Tree tree, List<TreePath> result) {
        TreePath treePath = getTreePath();
        if (!tree.isExpanded(treePath)) {
            return;
        }
        result.add(treePath);
        if (children == null) {
            return;
        }
        for (Object child : children) {
            if (child instanceof AbstractNode childNode) {
                childNode.collectExpandedPaths(tree, result);
            }
        }
    }
}
