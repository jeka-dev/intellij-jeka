package dev.jeka.ide.intellij.common;

import com.intellij.openapi.module.Module;
import com.intellij.openapi.vfs.VirtualFile;
import dev.jeka.core.tool.JkConstants;

public class FileHelper {

    public static boolean containsJekaSrcDir(VirtualFile dir) {
        for (VirtualFile virtualFile : dir.getChildren()) {
            if (JkConstants.JEKA_SRC_DIR.equals(virtualFile.getName()) && virtualFile.isDirectory()) {
                return true;
            }
        }
        return false;
    }

    public static boolean isInJekaSrcFile(Module module, VirtualFile virtualFile) {
        VirtualFile moduleRoot = ModuleHelper.getModuleDir(module);
        VirtualFile jekaDir = moduleRoot.findChild(JkConstants.JEKA_SRC_DIR);
        if (jekaDir == null) {
            return false;
        }
        return virtualFile.getPath().startsWith(jekaDir.getPath());
    }

}
