package dev.jeka.ide.intellij.extension.toolwindow.explorer.tree;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.DumbAwareAction;
import com.intellij.openapi.project.Project;
import com.intellij.ui.ColoredTreeCellRenderer;
import com.intellij.ui.SimpleTextAttributes;
import dev.jeka.ide.intellij.engine.DependencyTreeService;
import dev.jeka.ide.intellij.engine.DependencyTreeService.DependencyTrees;
import dev.jeka.ide.intellij.engine.DependencyTreeService.ResolvedDependency;

import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 'Dependencies' node of a module, showing its resolved dependency trees by purpose
 * (compile, runtime, test, jeka-src for project modules, or runtime, full for base ones).
 * Dependencies are resolved by JeKa, which takes time, so it happens the first time the node is expanded.
 */
class DependenciesNode extends AbstractNode {

    private enum State {
        NOT_RESOLVED, RESOLVING, RESOLVED
    }

    private final Module module;

    private final Path moduleRootPath;

    private final DependencyTreeService.ModuleKind moduleKind;

    private State state;

    DependenciesNode(Module module, Path moduleRootPath, DependencyTreeService.ModuleKind moduleKind) {
        super(module.getProject());
        this.module = module;
        this.moduleRootPath = moduleRootPath;
        this.moduleKind = moduleKind;
        DependencyTrees cached = service().getCached(moduleRootPath);
        if (cached != null) {
            showTrees(cached);
        } else {
            state = State.NOT_RESOLVED;
            add(new MessageNode(project, "Expand to resolve dependencies"));  // makes the node expandable
        }
    }

    @Override
    public String toString() {
        return "Dependencies";
    }

    @Override
    public void customizeCellRenderer(ColoredTreeCellRenderer cellRenderer) {
        cellRenderer.setToolTipText("Dependencies resolved by JeKa: " + moduleKind.description);
    }

    @Override
    public Icon getIcon() {
        return AllIcons.Nodes.PpLibFolder;
    }

    @Override
    public void fillPopupMenu(DefaultActionGroup group) {
        group.add(DumbAwareAction.create("Reload Dependencies", AllIcons.Actions.Refresh, event -> {
            service().invalidate(moduleRootPath);
            state = State.NOT_RESOLVED;
            resolveIfNeeded();
        }));
    }

    /**
     * Resolves dependencies in background, unless already done or in progress.
     */
    void resolveIfNeeded() {
        if (state != State.NOT_RESOLVED) {
            return;
        }
        state = State.RESOLVING;
        setMessage("Resolving dependencies...");
        // May be called while the tree is expanding this node: refresh it afterward
        ApplicationManager.getApplication().invokeLater(this::refreshExpanded);
        service().resolve(module, moduleRootPath, moduleKind,
                trees -> {
                    showTrees(trees);
                    refreshExpanded();
                },
                errorMessage -> {
                    state = State.NOT_RESOLVED;  // can be retried with 'Reload Dependencies'
                    setMessage(errorMessage);
                    refreshExpanded();
                });
    }

    private void showTrees(DependencyTrees trees) {
        state = State.RESOLVED;
        removeAllChildren();
        for (Map.Entry<String, List<ResolvedDependency>> entry : trees.byPurpose().entrySet()) {
            add(new DependencyScopeNode(project, entry.getKey(), entry.getValue(), trees.errorOf(entry.getKey())));
        }
    }

    // One node per line, as tree cells display a single line
    private void setMessage(String message) {
        removeAllChildren();
        message.lines().filter(line -> !line.isBlank()).forEach(line -> add(new MessageNode(project, line)));
    }

    // The tree may have been rebuilt meanwhile, in which case this node is detached and ignored
    private void refreshExpanded() {
        if (!(getRoot() instanceof RootNode)) {
            return;
        }
        refresh();
        project.getService(ExplorerTreeService.class).getTree().expandPath(getTreePath());
    }

    private DependencyTreeService service() {
        return project.getService(DependencyTreeService.class);
    }

    /**
     * Dependencies of one purpose: compile, runtime, test or jeka-src for project modules, runtime or full
     * for base ones.
     */
    static class DependencyScopeNode extends AbstractNode {

        private record Purpose(String label, String tooltip) {
        }

        // By purpose name, as written by JeKa
        private static final Map<String, Purpose> PURPOSES = Map.of(
                DependencyTreeService.JEKA_SRC_PURPOSE, new Purpose("jeka-src",
                        "Classpath of jeka-src: dependencies declared with @JkDep in jeka-src code, "
                        + "and in jeka.classpath property"),
                "compile", new Purpose("compile", "Dependencies needed to compile the main sources"),
                "runtime", new Purpose("runtime",
                        "Dependencies needed to run the application, and embedded in the packaged application"),
                "test", new Purpose("test", "Dependencies needed to compile and run the tests"),
                "exported", new Purpose("runtime",
                        "Dependencies needed to run the application hosted in jeka-src, and embedded when "
                        + "packing it. Private dependencies, declared in packages starting with '_', are excluded"),
                "full", new Purpose("full",
                        "Classpath of jeka-src: dependencies of the application plus private dependencies, "
                        + "declared in packages starting with '_', and in jeka.classpath property"));

        private final String label;

        private final String tooltip;

        // Resolution error of this purpose only, displayed instead of dependencies
        private final String error;

        DependencyScopeNode(Project project, String purpose, List<ResolvedDependency> dependencies,
                            @Nullable String error) {
            super(project);
            Purpose described = PURPOSES.getOrDefault(purpose, new Purpose(purpose, null));
            this.label = described.label();
            this.tooltip = described.tooltip();
            this.error = error;
            if (error != null) {
                error.lines().filter(line -> !line.isBlank()).forEach(line -> add(new MessageNode(project, line)));
            } else {
                dependencies.forEach(dependency -> add(new DependencyNode(project, dependency)));
            }
        }

        @Override
        public String toString() {
            return label;
        }

        @Override
        public void customizeCellRenderer(ColoredTreeCellRenderer cellRenderer) {
            cellRenderer.append(error != null ? " (failed)" : " (" + getChildCount() + ")",
                    error != null ? SimpleTextAttributes.ERROR_ATTRIBUTES : SimpleTextAttributes.GRAYED_ATTRIBUTES);
            cellRenderer.setToolTipText(tooltip);
        }

        @Override
        public Icon getIcon() {
            return AllIcons.Nodes.Folder;
        }
    }

    /**
     * A resolved dependency, with its transitive dependencies as children.
     */
    static class DependencyNode extends AbstractNode {

        private final ResolvedDependency dependency;

        DependencyNode(Project project, ResolvedDependency dependency) {
            super(project);
            this.dependency = dependency;
            dependency.children().forEach(child -> add(new DependencyNode(project, child)));
        }

        @Override
        public String toString() {
            return dependency.moduleId() + ":" + dependency.resolvedVersion();
        }

        @Override
        public void customizeCellRenderer(ColoredTreeCellRenderer cellRenderer) {
            if (dependency.evicted()) {
                cellRenderer.append("  (evicted)", SimpleTextAttributes.GRAYED_ATTRIBUTES);
            } else if (!dependency.declaredVersion().isEmpty()
                    && !dependency.declaredVersion().equals(dependency.resolvedVersion())) {
                cellRenderer.append("  (" + dependency.declaredVersion() + " requested)",
                        SimpleTextAttributes.GRAYED_ATTRIBUTES);
            }
        }

        @Override
        public Icon getIcon() {
            return AllIcons.Nodes.PpLib;
        }
    }

    /**
     * Informative leaf, such as a progress or an error message.
     */
    static class MessageNode extends AbstractNode {

        private final String message;

        MessageNode(Project project, String message) {
            super(project);
            this.message = message;
        }

        @Override
        public String toString() {
            return message;
        }

        @Override
        public void customizeCellRenderer(ColoredTreeCellRenderer cellRenderer) {
        }

        @Override
        public Icon getIcon() {
            return null;
        }
    }

}
