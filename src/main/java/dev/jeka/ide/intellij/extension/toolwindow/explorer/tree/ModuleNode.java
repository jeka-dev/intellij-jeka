package dev.jeka.ide.intellij.extension.toolwindow.explorer.tree;

import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.actionSystem.DefaultActionGroup;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import com.intellij.ui.ColoredTreeCellRenderer;
import dev.jeka.core.api.utils.JkUtilsIterable;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.core.tool.JkExternalToolApi;
import dev.jeka.core.tool.builtins.base.BaseKBean;
import dev.jeka.core.tool.builtins.project.ProjectKBean;
import dev.jeka.ide.intellij.engine.DependencyTreeService;
import dev.jeka.ide.intellij.common.ModuleHelper;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import dev.jeka.ide.intellij.engine.ModulePathInfo;
import dev.jeka.ide.intellij.extension.action.ScaffoldAction;
import dev.jeka.ide.intellij.extension.action.SyncAction;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.action.ShowRuntimeInformationAction;
import lombok.AccessLevel;
import lombok.Getter;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

public class ModuleNode extends AbstractNode {

    @Getter
    private final Module module;

    @Getter(AccessLevel.PACKAGE)
    private final Path moduleRootPath;

    @Getter(AccessLevel.PACKAGE)  // absolute paths
    private final List<Path> childBases;

    public ModuleNode(Module module, Path modulePath) {
        super(module.getProject());
        this.module = module;
        this.moduleRootPath = modulePath;
        this.childBases = JkExternalToolApi.getChildPaths(modulePath);
        load();
    }

    void load() {
        JkExternalToolApi.InitKBeans initKBeans =
                JkExternalToolApi.getDefaultAndInitKBeans(moduleRootPath);
        this.removeAllChildren();
        createCmdChildren().forEach(this::add);
        List<String> jekaPropsKBeanNames = JkExternalToolApi.getKbeansDeclaredInJekaProperties(moduleRootPath);
        List<BeanNode> beanNodes = createBeanNodes(initKBeans, jekaPropsKBeanNames);
        beanNodes.forEach(this::add);
        Set<String> names = beanNodes.stream()
                .map(BeanNode::getClassName)
                .collect(Collectors.toSet());
        this.add(new BeanBoxNode(project, moduleRootPath, names, initKBeans, jekaPropsKBeanNames));
        DependencyTreeService.ModuleKind moduleKind = moduleKind(initKBeans);
        if (moduleKind != null) {
            this.add(new DependenciesNode(module, moduleRootPath, moduleKind));
        }
    }

    // Dependency trees are available for modules using the 'project' KBean, or else the 'base' one
    private static DependencyTreeService.ModuleKind moduleKind(JkExternalToolApi.InitKBeans initKBeans) {
        if (uses(initKBeans, ProjectKBean.class)) {
            return DependencyTreeService.ModuleKind.PROJECT;
        }
        if (uses(initKBeans, BaseKBean.class)) {
            return DependencyTreeService.ModuleKind.BASE;
        }
        return null;
    }

    private static boolean uses(JkExternalToolApi.InitKBeans initKBeans, Class<?> kbeanClass) {
        String className = kbeanClass.getName();
        return className.equals(initKBeans.defaultClassName)
                || (initKBeans.involvedClassNames != null && initKBeans.involvedClassNames.contains(className));
    }

    @Override
    public String toString() {
        return module.getName() + (!childBases.isEmpty() ? " (parent)" : "");
    }

    @Override
    public void customizeCellRenderer(ColoredTreeCellRenderer cellRenderer) {

    }

    @Override
    public Icon getIcon() {
        return AllIcons.Nodes.ConfigFolder;
    }

    @Override
    public void fillPopupMenu(DefaultActionGroup group) {
        group.add(SyncAction.get());
        group.add(ShowRuntimeInformationAction.INSTANCE);
        group.add(ScaffoldAction.get());
    }

    @Override
    public Object getActionData(String dataId) {
        if (module.isDisposed()) {
            return null;
        }
        if (ShowRuntimeInformationAction.DATA_KEY.is(dataId)) {
            return module;
        }
        if (CommonDataKeys.VIRTUAL_FILE.is(dataId)) {
            return VirtualFileManager.getInstance().findFileByNioPath(moduleRootPath);
        }
        return null;
    }

    @Nullable
    VirtualFile getProjectPropFile() {
        VirtualFile moduleDir = VirtualFileManager.getInstance().findFileByNioPath(moduleRootPath);
        if (moduleDir == null) {
            return null;
        }
        return moduleDir.findChild(JkConstants.PROPERTIES_FILE);
    }

    List<CmdNode> createCmdChildren() {
        Map<String, String> commands = JkExternalToolApi.getCmdShorthandsProperties(moduleRootPath);
        return commands.entrySet().stream()
                .map(entry -> new CmdNode(project, entry.getKey(), entry.getValue()))
                .collect(Collectors.toCollection(LinkedList::new));
    }

    ModulePathInfo getModulePathInfo() {
        RootNode rootNode = getCloserParentOfType(RootNode.class);
        String childPath = rootNode.getRelativePathFromParent(this);
        return ModulePathInfo.of(moduleRootPath, childPath);
    }

    private List<BeanNode> createBeanNodes(JkExternalToolApi.InitKBeans initKBeans, List<String> jekaPropsKBeanNames) {

        final List<BeanNode> result = new LinkedList<>();

        // Compute local KBeans
        List<BeanNode> localBeans  = PsiClassHelper.findLocalKBeanClasses(project,
                        VirtualFileManager.getInstance().findFileByNioPath(moduleRootPath)).stream()
                .map(beanClass -> new BeanNode(project, beanClass, true, initKBeans))
                .toList();

        // Compute all KBean class names
        Path moduleDir = ModuleHelper.getModuleDirPath(module);
        List<String> cachedBeanClassNames = JkExternalToolApi.getCachedBeanClassNames(moduleDir);

        // Add default
        Optional<BeanNode> defaultBeanNode = Optional.empty();
        if (initKBeans.defaultClassName != null) {
            List<String> localBeanNames = localBeans.stream().map(BeanNode::getName).toList();
            defaultBeanNode = cachedBeanClassNames.stream()
                    .filter(className -> JkExternalToolApi.kbeanNameMatches(className,
                            initKBeans.defaultClassName))
                    .filter(className -> !localBeanNames.contains(className))
                    .map(className -> PsiClassHelper.getPsiClass(project, className))
                    .filter(Objects::nonNull)
                    .map(psiClass -> new BeanNode(project, psiClass, false, initKBeans))
                    .findFirst();
            defaultBeanNode.ifPresent(result::add);
        }

        // Add local kbeans
        List<BeanNode> filteredLocalKbeans = new ArrayList<>(localBeans);
        defaultBeanNode.ifPresent(filteredLocalKbeans::remove);
        result.addAll(filteredLocalKbeans);

        // Add Kbeans declared in jeka.properties
        cachedBeanClassNames.stream()
                .filter(kbeanClassName -> anyKbeanNameMatch(kbeanClassName, jekaPropsKBeanNames))
                .map(className -> PsiClassHelper.getPsiClass(project, className))
                .filter(Objects::nonNull)
                .map(psiClass -> new BeanNode(project, psiClass, false, initKBeans))
                .forEach(result::add);

        return result.stream().distinct().toList();
    }

    static boolean anyKbeanNameMatch(String KbeanClassName, List<String> kBeanNames) {
        return kBeanNames.stream()
                .anyMatch(kBeanName -> JkExternalToolApi.kbeanNameMatches(KbeanClassName, kBeanName));
    }

    public List<BeanNode> kbeans() {
        if (children == null) {
            return new LinkedList<>();
        }
        List<BeanNode> defBeans = this.children.stream()
                .filter(BeanNode.class::isInstance)
                .map(BeanNode.class::cast)
                .collect(Collectors.toList());
        List<BeanNode> classpathBeans = this.children.stream()
                .filter(BeanBoxNode.class::isInstance)
                .map(BeanBoxNode.class::cast)
                .flatMap(beanBoxNode -> beanBoxNode.kbeans().stream())
                .collect(Collectors.toList());
        return JkUtilsIterable.concatLists(defBeans, classpathBeans);
    }

    List<ModuleNode> getDescendantModuleNodes() {
        List<ModuleNode> result = new LinkedList<>();
        if (children == null) {
            return result;
        }
        for (Object treeNode : children) {
            if (treeNode instanceof ModuleNode moduleNode) {
                result.add(moduleNode);
                result.addAll(moduleNode.getDescendantModuleNodes());
            }
        }
        return result;
    }

}
