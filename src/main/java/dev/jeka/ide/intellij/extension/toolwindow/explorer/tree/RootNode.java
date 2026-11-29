package dev.jeka.ide.intellij.extension.toolwindow.explorer.tree;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.project.Project;
import com.intellij.ui.ColoredTreeCellRenderer;
import com.intellij.ui.treeStructure.Tree;
import com.intellij.util.ui.tree.TreeUtil;
import dev.jeka.ide.intellij.common.ModuleHelper;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import javax.swing.*;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

public class RootNode extends AbstractNode {

    @Setter(AccessLevel.PACKAGE)
    @Getter(AccessLevel.PACKAGE)
    private DefaultTreeModel defaultTreeModel;

    // Module nodes are expanded the first time the tree is populated; afterward, the user's expansion is kept
    private boolean initiallyExpanded;

    // Reloads may run concurrently: only the nodes of the latest one are displayed
    private final AtomicLong reloadCount = new AtomicLong();

    public RootNode(Project project) {
        super(project);
        this.removeAllChildren();
    }

    @Override
    public String toString() {
        return "";
    }

    @Override
    public void customizeCellRenderer(ColoredTreeCellRenderer coloredTreeCellRenderer) {
        // do nothing special as it is not displayed
    }

    @Override
    public Icon getIcon() {
        return null;
    }

    /*
     * Builds module nodes, nested by path, detached from the tree. Requires a read action.
     * Returns the top-level ones.
     */
    private List<ModuleNode> createModuleNodes() {
        List<ModuleNode> topLevelNodes = new LinkedList<>();
        for (Map.Entry<Path, Module> entry : modulePaths().entrySet()) {
            Path modulePath = entry.getKey();
            ModuleNode moduleNode = new ModuleNode(entry.getValue(), modulePath);
            ModuleNode parent = null;
            for (ModuleNode candidate : topLevelNodes.reversed()) {
                if (modulePath.startsWith(candidate.getModuleRootPath())) {
                    parent = candidate;
                    break;
                }
            }
            if (parent != null) {
                parent.add(moduleNode);
            } else {
                topLevelNodes.add(moduleNode);
            }
        }
        return topLevelNodes;
    }

    /**
     * Rebuilds module nodes. Nodes are built in the calling thread, which must hold a read action,
     * then they replace the current ones from the EDT, as the tree is displayed and modified from there.
     */
    void reloadModules(Tree tree) {
        long reload = reloadCount.incrementAndGet();
        List<ModuleNode> moduleNodes = createModuleNodes();
        ApplicationManager.getApplication().invokeLater(() -> {
            if (reload == reloadCount.get()) {
                replaceModuleNodes(tree, moduleNodes);
            }
        }, project.getDisposed());
    }

    private void replaceModuleNodes(Tree tree, List<ModuleNode> moduleNodes) {
        List<TreePath> pathsToExpand = getExpandedTreePath(tree);
        removeAllChildren();
        moduleNodes.forEach(this::add);
        if (!initiallyExpanded) {

            // Only module nodes having children can be expanded (e.g. not yet the ones of a project being scaffolded)
            List<TreePath> moduleNodePaths = allModuleNodes().stream()
                    .filter(moduleNode -> moduleNode.getChildCount() > 0)
                    .map(AbstractNode::getTreePath)
                    .toList();
            if (!moduleNodePaths.isEmpty()) {
                initiallyExpanded = true;
                pathsToExpand = moduleNodePaths;
            }
        }
        refresh();
        pathsToExpand.forEach(treePath -> TreeUtil.promiseExpand(tree, treePath));
    }

    // find all Jeka modules sorted by paths
    private TreeMap<Path, Module> modulePaths() {
        ModuleManager moduleManager = ModuleManager.getInstance(project);
        TreeMap<Path, Module> sortedModulesMap = new TreeMap<>();
        for (Module module : moduleManager.getModules()) {
            if (ModuleHelper.isJekaModule(module)) {
                Path modulePath = ModuleHelper.getModuleDirPath(module);

                // Maven modules have a root = project root
                // We must go to lower 'jeka-src' module to have the correct path
                if (module.getName().endsWith("-jeka-src")) {
                    Module jekasrcModule =
                            ModuleManager.getInstance(project).findModuleByName(module.getName() + "-jeka-src");
                    if (jekasrcModule != null) {
                        Path jekaMmodulePath = ModuleHelper.getModuleDirPath(jekasrcModule);
                        Path realModulePath = jekaMmodulePath.getParent();
                        sortedModulesMap.put(realModulePath, module);
                    }
                } else {
                    sortedModulesMap.put(modulePath, module);
                }

            }
        }
        return sortedModulesMap;
    }

    public ModuleNode getModuleNode(Module module) {
        if (children == null) {
            return null;
        }
        return allModuleNodes().stream()
                .filter(moduleNode -> moduleNode.getModule().equals(module))
                .findFirst().orElse(null);
    }

    public ModuleNode getModuleNode(Path modulePath) {
        if (children == null) {
            return null;
        }
        return allModuleNodes().stream()
                .filter(moduleNode -> modulePath.equals(moduleNode.getModuleRootPath()))
                .findFirst().orElse(null);
    }

    /**
     * Computes the relative path from the parent module's root to the given child module's root.
     * The method identifies the parent module of the specified module node and calculates
     * the relative path between the parent's root and the specified module's root path.
     *
     * @param moduleNode the module node for which the relative path to its parent module's root is calculated.
     * @return the relative path from the parent module root to the given module's root as a {@link Path},
     *         or {@code null} if the parent module is not found.
     */
    public String getRelativePathFromParent(ModuleNode moduleNode) {
        if (!moduleNode.getChildBases().isEmpty()) {
            return ".";
        }
        Path moduleAbsPath = moduleNode.getModuleRootPath();
        ModuleNode parent = getModuleNodes().stream()
                .filter(parentCandidate ->
                    parentCandidate.getChildBases().contains(moduleAbsPath)
                )
                .findFirst().orElse(null);
        if (parent == null) {
            return null;
        }
        return parent.getModuleRootPath().relativize(moduleAbsPath).toString();
    }

    // Top-level module nodes, followed by their descendant module nodes
    private List<ModuleNode> allModuleNodes() {
        List<ModuleNode> result = new LinkedList<>();
        for (ModuleNode moduleNode : getModuleNodes()) {
            result.add(moduleNode);
            result.addAll(moduleNode.getDescendantModuleNodes());
        }
        return result;
    }

    private List<ModuleNode> getModuleNodes() {
        if (children == null) {  // no child added yet, e.g. a project without JeKa modules
            return List.of();
        }
        return children.stream()
                .filter(ModuleNode.class::isInstance)
                .map(ModuleNode.class::cast)
                .toList();
    }

}
