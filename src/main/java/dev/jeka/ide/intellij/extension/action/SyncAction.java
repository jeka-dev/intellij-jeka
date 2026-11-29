package dev.jeka.ide.intellij.extension.action;

import com.intellij.openapi.actionSystem.*;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiJavaFile;
import dev.jeka.core.api.project.JkProject;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.ide.intellij.common.*;
import dev.jeka.ide.intellij.engine.JekaCommandRunner;
import dev.jeka.ide.intellij.engine.ModulePathInfo;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.ExplorerTreeService;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.ModuleNode;
import dev.jeka.ide.intellij.extension.toolwindow.explorer.tree.RootNode;
import lombok.Value;
import org.jetbrains.annotations.NotNull;

import java.nio.file.Path;
import java.util.List;

/**
 * @author Jerome Angibaud
 */
public class SyncAction extends AnAction {

    public static final String ID = "JEKA_SYNC_IML";

    public static AnAction get() {
        return ActionManager.getInstance().getAction(ID);
    }

    private static final List<String> RESYNC_FILES = List.of(
            JkConstants.PROPERTIES_FILE,
            JkProject.DEPENDENCIES_TXT_FILE,
            JkProject.PROJECT_DEPENDENCIES_FILE);

    @Override
    public void actionPerformed(AnActionEvent event) {
        CallContext callContext = extractCallContext(event);
        if (callContext == null) {
            return; // In some circumstances, callContextt is null (when no selected file can be found)
        }
        Project project = event.getProject();

        JekaCommandRunner jekaCommandRunner = JekaCommandRunner.getInstance(project);
        ApplicationManager.getApplication().invokeAndWait(() -> {
            Path moduleDir = callContext.moduleDir.toNioPath();
            JekaDistribution jekaDistribution = JekaDistribution.ofBaseDir(moduleDir);
            FileDocumentManager.getInstance().saveAllDocuments();

            ExplorerTreeService explorerTreeService = project.getService(ExplorerTreeService.class);
            RootNode rootNode = explorerTreeService.getRootNode();
            ModuleNode moduleNode = rootNode.getModuleNode(moduleDir);
            String childPath = moduleNode == null ? null : rootNode.getRelativePathFromParent(moduleNode);
            ModulePathInfo modulePathInfo = ModulePathInfo.of(moduleDir, childPath);

            jekaCommandRunner.syncModule(
                    modulePathInfo,
                    jekaDistribution,
                    callContext.className,
                    true,
                    callContext.existingModule,
                    null);
        });
    }

    @Override
    public void update(AnActionEvent event) {

        VirtualFile selectedFile = event.getData(CommonDataKeys.VIRTUAL_FILE);
        if (selectedFile == null) {
            return;
        }
        if ("EditorPopup".equals(event.getPlace())) {
            event.getPresentation().setVisible(isFileCandidateToImlSync(event.getProject(), selectedFile));
            return;
        }

        if (selectedFile.getName().equals(JkConstants.JEKA_SRC_DIR)) {
            selectedFile = selectedFile.getParent();
        } else if (isResyncFile(selectedFile)) {
            selectedFile = selectedFile.getParent().getParent();
        } else if (selectedFile.findChild(JkConstants.JEKA_SRC_DIR) != null
                && selectedFile.findChild(JkConstants.JEKA_SRC_DIR).isDirectory()) {
            // This is the module root dir => ok
        } else if ("ProjectViewPopup".equals(event.getPlace())) {
            event.getPresentation().setVisible(false);
            return;
        }
        PsiClass commandClass = getPsiJkBeanClass(event);
        if (commandClass != null) {
            Module module = ModuleUtil.findModuleForFile(selectedFile, event.getProject());
            if (module == null) {
                event.getPresentation().setVisible(false);
                return;
            }
            final String text = "Jeka Sync Module";
            event.getPresentation().setText(text);
            return;
        }
        VirtualFile dir = selectedFile;
        if (!isJekaModuleDir(dir)) {
            event.getPresentation().setVisible(true);
            return;
        }
        if (ModuleHelper.isPotentialModule(dir)) {
            event.getPresentation().setText(getText());
        } else {
            event.getPresentation().setText("Jeka Sync Module '" + dir.getName() + "'");
        }
    }

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    protected String getText() {
        return "Jeka Sync Module";
    }

    static boolean isJekaModuleDir(VirtualFile virtualFile) {
        return virtualFile.isDirectory() && FileHelper.containsJekaSrcDir(virtualFile);
    }

    private static PsiClass getPsiJkBeanClass(AnActionEvent event) {
        PsiFile psiFile = event.getData(CommonDataKeys.PSI_FILE);
        if (psiFile == null) {
            return null;
        }
        if (psiFile instanceof PsiJavaFile) {
            PsiJavaFile psiJavaFile = (PsiJavaFile) psiFile;
            if (psiJavaFile.getClasses().length == 0) {
                return null;
            }
            PsiClass psiClass = psiJavaFile.getClasses()[0];
            boolean isCommandsClass = PsiClassHelper.isExtendingKBean(psiClass);
            if (isCommandsClass) {
                return psiClass;
            }
        }
        return null;
    }

    private static boolean isResyncFile(VirtualFile file) {
        if (file == null || file.getParent() == null) {
            return false;
        }
        if (file.getParent().getName().equals(JkConstants.JEKA_SRC_DIR)) {
            return false;
        }
        return RESYNC_FILES.contains(file.getName());
    }

    static CallContext extractCallContext(AnActionEvent event) {
        VirtualFile selectedFile = event.getData(CommonDataKeys.VIRTUAL_FILE);
        if (selectedFile == null) {
            return null;
        }
        if (selectedFile.getName().equals(JkConstants.JEKA_SRC_DIR)) {
            selectedFile = selectedFile.getParent();
        }
        if (isResyncFile(selectedFile)) {
            selectedFile = selectedFile.getParent();
        }
        PsiClass beanClass = getPsiJkBeanClass(event);
        String className = beanClass == null ? null : beanClass.getQualifiedName();
        if (className != null) {
            VirtualFile virtualFile = event.getData(CommonDataKeys.VIRTUAL_FILE);
            Document document = FileDocumentManager.getInstance().getDocument(virtualFile);
            FileDocumentManager.getInstance().saveDocument(document);
        }
        final Module existingModule;
        final VirtualFile moduleDir;
        if (beanClass != null) {
            existingModule = ModuleUtil.findModuleForFile(selectedFile, event.getProject());
            moduleDir = ModuleHelper.getModuleDir(existingModule);
        } else if ("EditorPopup".equals(event.getPlace())) {
            existingModule = ModuleUtil.findModuleForFile(selectedFile, event.getProject());
            moduleDir = ModuleHelper.getModuleDir(existingModule);
        } else {
            moduleDir = selectedFile;
            existingModule = ModuleHelper.getModuleHavingRootDir(event.getProject(), moduleDir);
        }
        return new CallContext(moduleDir, existingModule, className, event.getData(ModulePathInfo.KEY));
    }

    @Value
    static class CallContext {

        VirtualFile moduleDir;

        Module existingModule;

        String className;

        ModulePathInfo childBaseInfo;

    }

    private static boolean isFileCandidateToImlSync(Project project, VirtualFile selectedFile) {
        Module module = ModuleUtil.findModuleForFile(selectedFile, project);
        if (module == null) {
            return false;
        }
        return FileHelper.isInJekaSrcFile(module, selectedFile)
                || selectedFile.getName().equals(JkConstants.PROPERTIES_FILE)
                || selectedFile.getName().equals(JkProject.DEPENDENCIES_TXT_FILE)
                || selectedFile.getName().equals(JkProject.PROJECT_DEPENDENCIES_FILE);
    }

}
