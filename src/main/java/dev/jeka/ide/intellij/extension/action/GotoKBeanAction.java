package dev.jeka.ide.intellij.extension.action;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.PsiManager;
import com.intellij.util.PsiNavigateUtil;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.ide.intellij.common.ModuleHelper;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import icons.JekaIcons;
import org.jetbrains.annotations.NotNull;

// https://intellij-support.jetbrains.com/hc/en-us/community/posts/360004184479-How-to-open-editor-tab-with-code-
public class GotoKBeanAction extends AnAction {

    @Override
    public void actionPerformed(@NotNull AnActionEvent event) {
        Project project = event.getProject();
        VirtualFile selectedFile = event.getData(CommonDataKeys.VIRTUAL_FILE);
        if (selectedFile == null || !selectedFile.isDirectory()) {
            return;
        }
        assert project != null;
        PsiManager psiManager = PsiManager.getInstance(project);
        Module module = ModuleHelper.getModule(project, event.getDataContext());
        VirtualFile moduleDir = ModuleHelper.getModuleDir(module);
        VirtualFile kbeanClassClassFile = findKbeanClassFile(psiManager, moduleDir);
        if (kbeanClassClassFile == null) {
            return;
        }
        PsiFile psiFile = psiManager.findFile(kbeanClassClassFile);
        PsiNavigateUtil.navigate(psiFile, true);
    }

    @Override
    public void update(@NotNull AnActionEvent event) {
        event.getPresentation().setVisible(false);
        event.getPresentation().setIcon(JekaIcons.KBEAN);
        VirtualFile selectedFile = event.getData(CommonDataKeys.VIRTUAL_FILE);
        if (selectedFile == null) {
            return;
        }
        if (!selectedFile.isDirectory() && (!selectedFile.getName().equals("jeka-src")
                && !SyncAction.isJekaModuleDir(selectedFile))) {
            return;
        }
        Module module = ModuleHelper.getModule(event.getProject(), event.getDataContext());
        if (module == null) {
            return;
        }
        VirtualFile moduleDir = ModuleHelper.getModuleDir(module);
        if (moduleDir == null) {
            return;
        }
        VirtualFile defDir = moduleDir.findFileByRelativePath(JkConstants.JEKA_SRC_DIR);
        if (defDir == null || defDir.getChildren().length == 0) {
            return;
        }
        event.getPresentation().setVisible(true);
    }

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    private VirtualFile findKbeanClassFile(PsiManager psiManager, VirtualFile moduleRoot) {
        VirtualFile jekaSrcDir = moduleRoot.findChild(JkConstants.JEKA_SRC_DIR);
        if (jekaSrcDir == null) {
            return null;
        }
        return find(psiManager, jekaSrcDir);
    }

    private VirtualFile find(PsiManager psiManager, VirtualFile parent) {
        for (VirtualFile file : parent.getChildren()) {
            if (file.isDirectory()) {
                VirtualFile result = find(psiManager, file);
                if (result != null) {
                    return result;
                }
            } else {
                PsiFile psiFile = psiManager.findFile(file);
                if (psiFile != null) {
                    if (psiFile instanceof PsiJavaFile) {
                        PsiJavaFile psiJavaFile = (PsiJavaFile) psiFile;
                        PsiClass[] psiClasses = psiJavaFile.getClasses();
                        for (PsiClass psiClass: psiClasses) {
                            if (PsiClassHelper.isExtendingKBean(psiClass)) {
                                return file;
                            }
                        }
                    }
                }
            }
        }
        return null;
    }
}
