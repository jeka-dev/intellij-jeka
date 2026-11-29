package dev.jeka.ide.intellij.extension.action;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SyncAllActionTest {

    @Test
    void modulePathInfo_onlyDeclaredChildBasesGetAChildPath(@TempDir Path tempDir) throws Exception {
        Path root = tempDir.toRealPath();
        Files.writeString(root.resolve("jeka.properties"), "_jeka.child-bases=plugins/*\n");
        Path child = createBase(root.resolve("plugins/p1"));
        Path notChild = createBase(root.resolve("samples/s1"));

        assertEquals(Path.of("plugins", "p1").toString(), SyncAllAction.modulePathInfo(root, child).getChildRelativePath());
        assertNull(SyncAllAction.modulePathInfo(root, notChild).getChildRelativePath());
        assertEquals(notChild, SyncAllAction.modulePathInfo(root, notChild).getParentAbsPath());
        assertNull(SyncAllAction.modulePathInfo(root, root).getChildRelativePath());
        assertNull(SyncAllAction.modulePathInfo(null, child).getChildRelativePath());
    }

    private static Path createBase(Path dir) throws Exception {
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("jeka.properties"), "");
        return dir;
    }

}
