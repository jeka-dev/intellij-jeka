package dev.jeka.ide.intellij.extension.toolwindow.explorer.tree;

import com.intellij.ide.DataManager;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.DumbService;
import com.intellij.openapi.project.IndexNotReadyException;
import com.intellij.openapi.project.ModuleListener;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.ColoredTreeCellRenderer;
import com.intellij.ui.PopupHandler;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiManager;
import com.intellij.psi.PsiTreeChangeAdapter;
import com.intellij.psi.PsiTreeChangeEvent;
import com.intellij.ui.treeStructure.Tree;
import com.intellij.util.Alarm;
import com.intellij.util.EditSourceOnDoubleClickHandler;
import dev.jeka.core.api.project.JkProject;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.ide.intellij.engine.DependencyTreeService;
import com.intellij.util.Function;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Set;

@RequiredArgsConstructor
@Service(Service.Level.PROJECT)
public final class ExplorerTreeService implements Disposable {

    private static final Logger LOGGER = Logger.getInstance(ExplorerTreeService.class);

    // Delay after the last relevant code change before reloading the tree, so typing does not reload it each time
    private static final int CODE_CHANGE_RELOAD_DELAY_MS = 1000;

    // Files declaring dependencies, besides code in jeka-src
    private static final Set<String> DEPENDENCY_FILES = Set.of(JkConstants.PROPERTIES_FILE,
            JkProject.PROJECT_DEPENDENCIES_FILE, JkProject.DEPENDENCIES_TXT_FILE);

    private final Project project;

    private final Alarm codeChangeReloadAlarm = new Alarm(Alarm.ThreadToUse.SWING_THREAD, this);

    private Tree tree;

    @Setter
    private boolean listen = true;

    public Tree getTree() {
        if (tree == null) {
            tree = createTree();
        }
        return tree;
    }

    public RootNode getRootNode() {
        return (RootNode) getTree().getModel().getRoot();
    }

    private Tree createTree() {
        RootNode rootNode = new RootNode(project);
        DefaultTreeModel treeModel = new DefaultTreeModel(rootNode);
        rootNode.setDefaultTreeModel(treeModel);
        Tree tree = new Tree(treeModel);
        tree.setRootVisible(false);
        tree.setCellRenderer(new CellRenderer());

        // handle mouse right-click
        tree.addMouseListener(new PopupHandler() {
            @Override
            public void invokePopup(final Component comp, final int x, final int y) {
                popupInvoked(tree, comp, x, y);
            }
        });

        // handle double-click
        new EditSourceOnDoubleClickHandler.TreeMouseListener(tree, null) {
            @Override
            protected void processDoubleClick(@NotNull MouseEvent e, @NotNull DataContext dataContext, @NotNull TreePath treePath) {
                doubleClick(tree);
            }
        }.installOn(tree);

        // resolve dependencies lazily, when the 'Dependencies' node of a module is expanded
        tree.addTreeWillExpandListener(new TreeWillExpandListener() {

            @Override
            public void treeWillExpand(TreeExpansionEvent event) {
                if (event.getPath().getLastPathComponent() instanceof DependenciesNode dependenciesNode) {
                    dependenciesNode.resolveIfNeeded();
                }
            }

            @Override
            public void treeWillCollapse(TreeExpansionEvent event) {
            }
        });

        // handle KBean code changes (e.g. a new KBean class in jeka-src) and dependency declaration changes,
        // from the editor content (PSI), as edits are written to disk only later.
        PsiManager.getInstance(project).addPsiTreeChangeListener(new PsiTreeChangeAdapter() {

            @Override
            public void childAdded(@NotNull PsiTreeChangeEvent event) {
                onCodeChange(event);
            }

            @Override
            public void childRemoved(@NotNull PsiTreeChangeEvent event) {
                onCodeChange(event);
            }

            @Override
            public void childReplaced(@NotNull PsiTreeChangeEvent event) {
                onCodeChange(event);
            }

            @Override
            public void childMoved(@NotNull PsiTreeChangeEvent event) {
                onCodeChange(event);
            }

            @Override
            public void childrenChanged(@NotNull PsiTreeChangeEvent event) {
                onCodeChange(event);
            }
        }, this);

        // handle Module change
        project.getMessageBus().connect().subscribe(ModuleListener.TOPIC, new ModuleListener() {

            @Override
            public void modulesAdded(@NotNull Project project, List<? extends Module> modules) {
                if (!listen) {
                    return;
                }
                reloadAndRefresh();
            }

            @Override
            public void moduleRemoved(@NotNull Project project, @NotNull Module module) {
                if (!listen) {
                    return;
                }
                reloadAndRefresh();
            }

            @Override
            public void modulesRenamed(@NotNull Project project, @NotNull List<? extends Module> modules, @NotNull Function<? super Module, String> oldNameProvider) {
                if (!listen) {
                    return;
                }
                reloadAndRefresh();
            }
        });
        return tree;
    }

    @Override
    public void dispose() {
    }

    private void onCodeChange(PsiTreeChangeEvent event) {
        if (!listen) {
            return;
        }
        VirtualFile file = relevantFile(event);
        if (file == null) {
            return;
        }
        // Dependencies may have changed: expanded 'Dependencies' nodes resolve again once the tree is reloaded
        project.getService(DependencyTreeService.class).invalidateContaining(file.toNioPath());
        codeChangeReloadAlarm.cancelAllRequests();
        codeChangeReloadAlarm.addRequest(() -> DumbService.getInstance(project).runWhenSmart(() -> {
            if (!project.isDisposed()) {
                reloadAndRefresh();
            }
        }), CODE_CHANGE_RELOAD_DELAY_MS);
    }

    // Returns the changed file if it may declare KBeans or dependencies: Java or Kotlin files located
    // in a 'jeka-src' dir, jeka.properties, jeka.project.deps or dependencies.txt files. Returns null otherwise.
    private static VirtualFile relevantFile(PsiTreeChangeEvent event) {
        PsiFile psiFile = event.getFile();
        if (psiFile == null && event.getChild() instanceof PsiFile childFile) {
            psiFile = childFile;   // file added or removed
        }
        if (psiFile == null) {
            return null;
        }
        VirtualFile file = psiFile.getViewProvider().getVirtualFile();
        if (!file.isInLocalFileSystem()) {
            return null;
        }
        String name = file.getName();
        if (DEPENDENCY_FILES.contains(name)) {
            return file;
        }
        if (!name.endsWith(".java") && !name.endsWith(".kt")) {
            return null;
        }
        for (VirtualFile dir = file.getParent(); dir != null; dir = dir.getParent()) {
            if (JkConstants.JEKA_SRC_DIR.equals(dir.getName())) {
                return file;
            }
        }
        return null;
    }

    public void reloadAndRefresh() {
       RootNode rootNode = (RootNode) getTree().getModel().getRoot();
       Tree theTree = getTree();
       try {
           ApplicationManager.getApplication().executeOnPooledThread(() -> {
               try {
                   ReadAction.runBlocking(() -> rootNode.reloadModules(theTree));
               } catch (IndexNotReadyException e) {
                   LOGGER.debug("Cannot refresh Jeka tool window explorer cause index is not ready");
               }
           });
       } catch (IndexNotReadyException e) {
           LOGGER.debug("Cannot refresh Jeka tool window explorer cause index is not ready");
       }
    }

    public static class CellRenderer extends ColoredTreeCellRenderer {

        @Override
        public void customizeCellRenderer(@NotNull JTree tree, Object value, boolean selected,
                                          boolean expanded, boolean leaf, int row, boolean hasFocus) {
            AbstractNode node = (AbstractNode) value;
            this.append(value.toString());
            this.setIcon(node.getIcon());
            node.customizeCellRenderer(this);
        }
    }

    private static void popupInvoked(Tree tree, final Component comp, final int x, final int y) {
        final AbstractNode abstractNode = getSelectedAbstractNode(tree);
        if (abstractNode == null) {
            return;
        }
        final DefaultActionGroup group = new DefaultActionGroup();
        abstractNode.fillPopupMenu(group);
        final ActionPopupMenu popupMenu = ActionManager.getInstance()
                .createActionPopupMenu(ActionPlaces.ANT_EXPLORER_POPUP, group);
        popupMenu.getComponent().show(comp, x, y);
    }

    private static void doubleClick(Tree tree) {
        final AbstractNode abstractNode = getSelectedAbstractNode(tree);
        if (abstractNode == null) {
            return;
        }
        DataContext dataContext = DataManager.getInstance().getDataContext(tree);
        abstractNode.onDoubleClick(dataContext);
    }

    private static AbstractNode getSelectedAbstractNode(Tree tree) {
        final TreePath path = tree.getSelectionPath();
        if (path == null) {
            return null;
        }
        final DefaultMutableTreeNode node = (DefaultMutableTreeNode) path.getLastPathComponent();
        if (! (node instanceof AbstractNode)) {
            return null;
        }
        return (AbstractNode) node;
    }


}
