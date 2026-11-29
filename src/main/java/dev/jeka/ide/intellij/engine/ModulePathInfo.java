package dev.jeka.ide.intellij.engine;

import com.intellij.openapi.actionSystem.DataKey;
import dev.jeka.core.api.utils.JkUtilsAssert;
import lombok.Getter;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * If the module is not part of a parent-child structure then childAbsPath is null and its path is provided
 * by <code>parentAbsPath</code>.
 * If parentAbsPath = childAbsPath, then this is the parent module having child bases.
 *
 */

public class ModulePathInfo {

    public static final DataKey<ModulePathInfo> KEY = DataKey.create(ModulePathInfo.class.getName());

    @Getter
    private final Path parentAbsPath;

    private final Path childAbsPath;

    private ModulePathInfo(Path parentAbsPath, Path childAbsPath) {
        JkUtilsAssert.state(parentAbsPath.isAbsolute(), "parentAbsPath %s should be absolute", parentAbsPath);
        JkUtilsAssert.state(childAbsPath == null || childAbsPath.isAbsolute(), "childAbsPath %s should be absolute", childAbsPath);
        this.parentAbsPath = parentAbsPath;
        this.childAbsPath = childAbsPath;
    }

    public static ModulePathInfo ofStandalone(Path path) {
        return new ModulePathInfo(path, null);
    }

    public static ModulePathInfo ofParent(Path path) {
        return new ModulePathInfo(path, path);
    }

    /**
     * @param childRelativePath relativePath from the parent
     */
    public static ModulePathInfo of(Path childAbsPath, String childRelativePath) {
        if (childRelativePath == null) {
            return ofStandalone(childAbsPath);
        }
        if (".".equals(childRelativePath)) {
            return ofParent(childAbsPath);
        }
        Path relPath = Paths.get(childRelativePath);
        int levelCount = relPath.getNameCount();
        Path parentPath = childAbsPath;
        for (int i = 0; i < levelCount; i++) {
            parentPath = parentPath.getParent();
        }
        return new ModulePathInfo(parentPath, childAbsPath);
    }

    public String getChildRelativePath() {
        if (childAbsPath == null) {
            return null;
        }
        if (parentAbsPath.equals(childAbsPath)) {
            return ".";
        }
        return parentAbsPath.relativize(childAbsPath).toString();
    }

    public Path getActualPath() {
        if (childAbsPath == null) {
            return parentAbsPath;
        }
        return childAbsPath;
    }

    public boolean isStandAlone() {
        return childAbsPath == null;
    }



}
