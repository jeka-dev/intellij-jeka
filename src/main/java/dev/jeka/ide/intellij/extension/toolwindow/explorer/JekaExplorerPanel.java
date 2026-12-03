// Copyright 2000-2020 JetBrains s.r.o. Use of this source code is governed by the Apache 2.0 license that can be found in the LICENSE file.
package dev.jeka.ide.intellij.extension.toolwindow.explorer;

import com.intellij.ide.CopyProvider;
import com.intellij.openapi.actionSystem.ActionManager;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.DataContext;
import com.intellij.openapi.actionSystem.ActionToolbar;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.actionSystem.DataKey;
import com.intellij.openapi.actionSystem.DataSink;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.actionSystem.PlatformDataKeys;
import com.intellij.openapi.ide.CopyPasteManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.SimpleToolWindowPanel;
import com.intellij.ui.ScrollPaneFactory;
import com.intellij.ui.TreeSpeedSearch;
import com.intellij.ui.treeStructure.Tree;
import com.intellij.util.ui.tree.TreeUtil;
import dev.jeka.ide.intellij.extension.action.JekaRunCmdAction;
import dev.jeka.ide.intellij.extension.action.JekaRunMethodAction;
import dev.jeka.ide.intellij.extension.action.SyncAllAction;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.AbstractNode;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.ExplorerTreeService;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class JekaExplorerPanel extends SimpleToolWindowPanel {

    private final Tree tree;

    public JekaExplorerPanel(Project project) {
        super(true, true);
        this.tree = project.getService(ExplorerTreeService.class).getTree();

        // https://intellij-support.jetbrains.com/hc/en-us/community/posts/360006504879-Add-an-action-buttons-to-my-custom-tool-window
        final ActionManager actionManager = ActionManager.getInstance();
        DefaultActionGroup actionGroup = new DefaultActionGroup("ACTION_GROUP", false);
        actionGroup.add(SyncAllAction.INSTANCE);
        ActionToolbar actionToolbar = actionManager.createActionToolbar("ACTION_TOOLBAR", actionGroup, true);
        actionToolbar.setTargetComponent(this);  // https://youtrack.jetbrains.com/issue/MPS-33808
        actionToolbar.setOrientation(SwingConstants.HORIZONTAL);
        this.setToolbar(actionToolbar.getComponent());

        setContent(ScrollPaneFactory.createScrollPane(tree));
        setupActionsOnTree();
    }

    private void setupActionsOnTree() {
        TreeUtil.installActions(tree);
        TreeSpeedSearch.installOn(tree);
        // Popup menu and double-click are handled by ExplorerTreeService, which creates the tree
    }

    // Data keys that tree nodes may provide through AbstractNode#getActionData
    private static final List<DataKey<?>> NODE_DATA_KEYS = List.of(
            CommonDataKeys.NAVIGATABLE,
            JekaRunCmdAction.CmdInfo.KEY,
            JekaRunMethodAction.MethodInfo.KEY);

    @Override
    public void uiDataSnapshot(@NotNull DataSink sink) {
        super.uiDataSnapshot(sink);
        sink.set(PlatformDataKeys.COPY_PROVIDER, new NodeCopyProvider());
        TreePath treePath = tree.getSelectionModel().getLeadSelectionPath();
        if (treePath == null) {
            return;
        }
        DefaultMutableTreeNode node = (DefaultMutableTreeNode) treePath.getLastPathComponent();
        if (!(node instanceof AbstractNode abstractNode)) {
            return;
        }
        for (DataKey<?> key : NODE_DATA_KEYS) {
            provideLazily(sink, key, abstractNode);
        }
    }

    // Copies the selected nodes, e.g. the whole message of a dependency resolution error (Ctrl+C).
    private class NodeCopyProvider implements CopyProvider {

        @Override
        public void performCopy(@NotNull DataContext dataContext) {
            String text = selectedNodes().stream()
                    .map(AbstractNode::getCopyText)
                    .distinct()  // the lines of an error all copy the whole error
                    .collect(Collectors.joining("\n"));
            CopyPasteManager.getInstance().setContents(new StringSelection(text));
        }

        @Override
        public boolean isCopyEnabled(@NotNull DataContext dataContext) {
            return !selectedNodes().isEmpty();
        }

        @Override
        public boolean isCopyVisible(@NotNull DataContext dataContext) {
            return true;
        }

        @Override
        public @NotNull ActionUpdateThread getActionUpdateThread() {
            return ActionUpdateThread.EDT;
        }

        private List<AbstractNode> selectedNodes() {
            TreePath[] paths = tree.getSelectionPaths();
            if (paths == null) {
                return List.of();
            }
            return Arrays.stream(paths)
                    .map(TreePath::getLastPathComponent)
                    .filter(AbstractNode.class::isInstance)
                    .map(AbstractNode.class::cast)
                    .toList();
        }
    }

    // Computed lazily, in a background read action, as nodes may access PSI.
    @SuppressWarnings("unchecked")
    private static <T> void provideLazily(DataSink sink, DataKey<T> key, AbstractNode node) {
        sink.lazy(key, () -> (T) node.getActionData(key.getName()));
    }

}
