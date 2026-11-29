package dev.jeka.ide.intellij.common;

import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.actionSystem.DataContext;
import com.intellij.openapi.module.Module;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.module.ModuleUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.projectRoots.Sdk;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileManager;
import dev.jeka.core.api.marshalling.xml.JkDomDocument;
import dev.jeka.core.api.marshalling.xml.JkDomElement;
import dev.jeka.core.tool.JkExternalToolApi;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.stream.Collectors;

public class ModuleHelper {


    public static Module getModule(Project project, DataContext dataContext) {
        VirtualFile virtualFile = dataContext.getData(CommonDataKeys.VIRTUAL_FILE);
        if (virtualFile == null) {
            return null;
        }
        return ModuleUtil.findModuleForFile(virtualFile, project);
    }

    public static VirtualFile getModuleDir(Module module) {
        Path path = getModuleDirPath(module);
        return VirtualFileManager.getInstance().findFileByNioPath(path);
    }

    // Sometime, when modules are newly created, module#getModuleFile returns null
    // while module#getModuleFilePath not.
    public static Path getModuleDirPath(Module module) {
        Path candidate = Paths.get(ModuleUtil.getModuleDirPath(module));
        if (candidate.getFileName().toString().equals(".idea")) {
            return candidate.getParent();
        }
        return candidate;
    }

    public static boolean addModuleInModulesXml(Path projectDir, Path modulesXmlPath, Path moduleImlFile) {
        final JkDomDocument doc;
        if (Files.exists(modulesXmlPath)) {
            doc = JkDomDocument.parse(modulesXmlPath);
        } else {
            doc = JkDomDocument.of("project");
            doc.root().attr("version", "4")
                    .add("component").attr("name", "ProjectModuleManager")
                        .add("modules");
        }
        boolean changed = addModuleInModulesXml(projectDir, doc, moduleImlFile);
        if (changed) {
            doc.save(modulesXmlPath);
        }
        return changed;
    }

    private static boolean addModuleInModulesXml(Path projectDir, JkDomDocument doc, Path moduleImlFile) {
        String modulesQuery = "/project/component[@name='ProjectModuleManager']/modules";
        List<JkDomElement> modulesEl = doc.root().xPath(modulesQuery);
        if (modulesEl.isEmpty()) {
            return false;
        }
        JkDomElement modules = modulesEl.get(0);
        String relativePath = projectDir.relativize(moduleImlFile).toString().replace('\\', '/');
        String filepath = "$PROJECT_DIR$/" + relativePath;
        String fileurl = "file://" + filepath;
        boolean alreadyExist = modules.children("module").stream()
                .anyMatch(el -> filepath.equals(el.attr("filepath")));
        if (alreadyExist) {
            return false;
        }
        modules.add("module")
                .attr("fileurl", fileurl)
                .attr("filepath", filepath);
        return true;
    }

    // has .iml file at its direct child so "is" or "can become" a module
    public static boolean isPotentialModule(VirtualFile directory) {
        String name = directory.getName();
        if (directory.findChild(name + ".iml") != null) {
            return true;
        }
        VirtualFile ideaDir = directory.findChild(".idea");
        if (ideaDir == null) {
            return false;
        }
        return ideaDir.findChild(name + ".iml") != null;
    }

    public static Module getModuleHavingRootDir(Project project, VirtualFile directory) {
        Module module = ModuleUtil.findModuleForFile(directory, project);
        if (module == null) {
            return null;
        }
        VirtualFile[] roots = ModuleRootManager.getInstance(module).getContentRoots();
        if (roots.length == 0) {
            return null;
        }
        for (VirtualFile root : roots) {
            if (root.equals(directory) && directory.getName().equals(module.getName())) {
                return module;
            }
        }
        return null;
    }

    public static Module getModuleHavingRootDir(Project project, Path directory) {
        VirtualFile virtualFile = VirtualFileManager.getInstance().findFileByNioPath(directory);
        return getModuleHavingRootDir(project, virtualFile);
    }

    public static boolean isJekaModule(Module module) {
        Path moduleRoot = getModuleDirPath(module);
        if (!Files.exists(moduleRoot)) {
            return false;
        }
        return JkExternalToolApi.isJekaProject(moduleRoot)
                || module.getName().endsWith("-jeka-src");
    }

    public static VirtualFile getSdkRoot(Project project, Module module) {
        if (module != null) {
            ModuleRootManager moduleRootManager = ModuleRootManager.getInstance(module);
            Sdk sdk = moduleRootManager.getSdk();
            if (sdk != null) {
                return sdk.getHomeDirectory();
            }
        }
        ProjectRootManager projectRootManager = ProjectRootManager.getInstance(project);
        Sdk sdk = projectRootManager.getProjectSdk();
        if (sdk == null) {
            return null;
        }
        return sdk.getHomeDirectory();
    }

    public static List<Module> getModuleDependencies(ModuleManager moduleManager, Module module) {
        List<Module> deps = Arrays.stream(moduleManager.getModules())
                .filter(mod -> moduleManager.isModuleDependent(module, mod))
                .filter(mod -> !mod.equals(module))  // BUGFIX : deps should not contain module itself
                .collect(Collectors.toList());
        LinkedHashSet<Module> result = new LinkedHashSet<>();
        result.addAll(deps);
        deps.forEach(dep -> result.addAll(getModuleDependencies(moduleManager, dep)));
        return new LinkedList<>(result);
    }

}
