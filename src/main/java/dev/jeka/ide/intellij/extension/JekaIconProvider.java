package dev.jeka.ide.intellij.extension;

import com.intellij.ide.IconProvider;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiDirectory;
import com.intellij.psi.PsiElement;
import dev.jeka.core.api.project.JkProject;
import dev.jeka.core.tool.JkConstants;
import dev.jeka.ide.intellij.common.PsiClassHelper;
import icons.JekaIcons;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.kotlin.psi.KtClass;
import org.jetbrains.kotlin.psi.KtSuperTypeListEntry;

import javax.swing.*;
import java.util.List;

public class JekaIconProvider extends IconProvider {

    @Nullable
    @Override
    public Icon getIcon(@NotNull PsiElement element, int flags) {
        VirtualFile virtualFile = element.getContainingFile() == null ? null :
            element.getContainingFile().getVirtualFile();  // avoid NPE
        if (virtualFile != null && virtualFile.getName().equals(JkConstants.PROPERTIES_FILE)) {
            return JekaIcons.JEKA_PROPERTIES;
        }
        if (virtualFile != null && (virtualFile.getName().equals("dependencies.txt")
                || virtualFile.getName().equals("jeka.project.deps")
                || virtualFile.getName().equals(JkProject.PROJECT_DEPENDENCIES_FILE))) {
            return JekaIcons.DEPENDENCIES_TXT;
        }
        if (element instanceof KtClass) {
            KtClass ktClass = (KtClass) element;
            List<KtSuperTypeListEntry> superTypeListEntries = ktClass.getSuperTypeListEntries();
            for(KtSuperTypeListEntry ktSuperTypeListEntry : superTypeListEntries) {
                if (ktSuperTypeListEntry.getTypeReference().getText().equals("KBean")) {
                    return JekaIcons.KBEAN;
                }
            }

        }
        if (element instanceof PsiClass) {
            PsiClass psiClass = (PsiClass) element;
            if (PsiClassHelper.isExtendingKBean(psiClass)) {
                return JekaIcons.KBEAN;
            }
        }
        if (element instanceof PsiDirectory psiDirectory) {
            String dirName = psiDirectory.getName();
            if (dirName.equals("jeka-src")) {
                String parentName = psiDirectory.getParent().getName();
                String jekaSrcModuleName = parentName + "-jeka";
                Module module = ModuleManager.getInstance(element.getProject()).findModuleByName(jekaSrcModuleName);
                if (module != null) {
                    return JekaIcons.JEKA_SRC_MODULE;
                }
                return JekaIcons.JEKA_SRC_FOLDER;

            }
        }
        return null;
    }
}
